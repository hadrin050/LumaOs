package com.lumamusic.app

import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import org.json.JSONObject
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Url
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class RankedTrack(val rank:Int, val track:SavedTrack, val list:String)

private interface JsonApi {
    @GET suspend fun fetch(@Url url:String):ResponseBody
}
class CatalogRepository {
    private val service:JsonApi=Retrofit.Builder()
        .baseUrl("https://itunes.apple.com/")
        .client(OkHttpClient.Builder()
            .callTimeout(18,TimeUnit.SECONDS)
            .addInterceptor { chain ->
                chain.proceed(chain.request().newBuilder().header(
                    "User-Agent","LumaMusic/4.0 (Android; open licensed catalog client)"
                ).build())
            }.build())
        .build().create(JsonApi::class.java)
    private fun enc(v:String)=URLEncoder.encode(v,"UTF-8")
    private suspend fun request(url:String):JSONObject=withContext(Dispatchers.IO) {
        JSONObject(service.fetch(url).use { it.string() })
    }
    suspend fun search(term:String):List<SavedTrack> = coroutineScope {
        if(term.trim().length<2)return@coroutineScope emptyList()
        val regions=listOf("az","ru","tr","es","us","gb","fr","sa","jp","kr")
        val calls=regions.map { country ->
            async(Dispatchers.IO) {
                runCatching {
                    val url="https://itunes.apple.com/search?media=music&entity=song&limit=35&country=$country&term="+enc(term.trim())
                    val arr=request(url).optJSONArray("results")
                    buildList {
                        if(arr!=null)for(i in 0 until arr.length()){
                            val s=arr.optJSONObject(i)?:continue
                            if(s.optString("kind")!="song")continue
                            val trackId=s.optString("trackId")
                            if(trackId.isEmpty())continue
                            add(SavedTrack(
                                id="apple:$trackId",title=s.optString("trackName"),
                                artist=s.optString("artistName"),
                                artwork=s.optString("artworkUrl100").replace("100x100bb","600x600bb"),
                                externalUrl=s.optString("trackViewUrl"),
                                source="Apple Music catalog",
                                album=s.optString("collectionName"),
                                releaseDate=s.optString("releaseDate"),
                                genre=s.optString("primaryGenreName")
                            ))
                        }
                    }
                }.getOrDefault(emptyList())
            }
        }
        calls.awaitAll().flatten().filter {it.title.isNotBlank()}
            .distinctBy {it.id}.take(250)
    }
    suspend fun charts(country:String):List<RankedTrack> {
        val code=country.lowercase().take(2)
        return runCatching {
            val feed=request("https://rss.applemarketingtools.com/api/v2/$code/music/most-played/50/songs.json")
                .getJSONObject("feed")
            val arr=feed.getJSONArray("results")
            buildList{
                for(i in 0 until arr.length()){
                    val a=arr.optJSONObject(i)?:continue
                    add(RankedTrack(i+1,SavedTrack(
                        id="apple-rss:"+a.optString("id"),
                        title=a.optString("name"),
                        artist=a.optString("artistName"),
                        artwork=a.optString("artworkUrl100").replace("100x100bb","600x600bb"),
                        externalUrl=a.optString("url"),
                        source="Apple Music chart",
                        releaseDate=a.optString("releaseDate"),
                        genre=a.optJSONArray("genres")?.optJSONObject(0)?.optString("name")?:""
                    ),"Apple Music • "+code.uppercase()))
                }
            }
        }.getOrDefault(emptyList())
    }
    private fun safeLicense(value:String):Boolean{
        val l=value.lowercase()
        return l.contains("creativecommons.org/publicdomain/zero/") ||
          l.contains("creativecommons.org/licenses/by/") ||
          l.contains("creativecommons.org/licenses/by-sa/")
    }
    private fun creator(data:JSONObject):String {
        val raw=data.opt("creator")
        return if(raw is org.json.JSONArray) raw.optString(0,"Автор не указан")
               else if(raw is String) raw else "Автор не указан"
    }
    // Openverse indexes Creative Commons music and provides original audio URLs.
    // This is an audio search, not an Apple/Spotify metadata lookup.
    suspend fun openMusic(term:String=""):List<SavedTrack> = withContext(Dispatchers.IO){
        val query=term.trim().ifBlank {"music"}
        val url="https://api.openverse.org/v1/audio/?q="+enc(query)+
            "&category=music&license=by,by-sa,cc0&page_size=50"
        val permitted=setOf("by","by-sa","cc0")
        val tracks=try{
            val results=request(url).optJSONArray("results")
            buildList {
                if(results!=null)for(i in 0 until results.length()){
                    val item=results.optJSONObject(i)?:continue
                    val license=item.optString("license").lowercase()
                    val kind=item.optString("category").lowercase()
                    val original=item.optString("url")
                    val source=item.optString("source")
                    val licenseUrl=item.optString("license_url")
                    val title=item.optString("title").trim()
                    val artist=item.optString("creator").trim()
                    val direct=original.startsWith("https://")
                    // Filter sound effects/previews; prefer genuine musical works.
                    if(license !in permitted || kind!="music" || !direct)continue
                    if(!safeLicense(licenseUrl) || title.isBlank())continue
                    if(source=="freesound")continue
                    val id=item.optString("id")
                    if(id.isEmpty())continue
                    val originalPage=item.optString("foreign_landing_url")
                    val landing=originalPage.takeIf{it.startsWith("https://")} ?: item.optString("detail_url")
                    val filetype=item.optString("filetype")
                    add(SavedTrack(
                        id="openverse:"+id,
                        title=title,
                        artist=artist.ifBlank{"Неизвестный исполнитель"},
                        artwork=item.optString("thumbnail").takeIf{it.startsWith("https://")} ?: "",
                        audioUrl=original,
                        externalUrl=landing,
                        source="Openverse",
                        license=licenseUrl,
                        genre="Music · "+filetype
                    ))
                }
            }.distinctBy {it.id}
        }catch(_:Exception){emptyList()}
        if(tracks.isNotEmpty())tracks else archiveMusic(term).take(15)
    }

    // Backup provider. Some Archive items have unclear rights and are excluded.
    private suspend fun archiveMusic(term:String=""):List<SavedTrack> = withContext(Dispatchers.IO) {

        try {
            val query=if(term.isBlank())
                "mediatype:audio AND collection:opensource_audio"
                else "mediatype:audio AND (title:$term OR creator:$term)"
            val url="https://archive.org/advancedsearch.php?q="+enc(query)+
                "&fl%5B%5D=identifier&rows=24&output=json&sort%5B%5D=downloads+desc"
            val docs=request(url).getJSONObject("response").getJSONArray("docs")
            val found=mutableListOf<SavedTrack>()
            for(i in 0 until minOf(docs.length(),6)){
                if(found.size>=15)break
                val identifier=docs.optJSONObject(i)?.optString("identifier")?:continue
                if(!identifier.matches(Regex("[a-zA-Z0-9_.-]{2,160}")))continue
                val meta=runCatching{request("https://archive.org/metadata/$identifier")}.getOrNull()?:continue
                val data=meta.optJSONObject("metadata")?:continue
                val license=data.optString("licenseurl","")
                if(!safeLicense(license))continue
                val files=meta.optJSONArray("files")?:continue
                val file=(0 until files.length()).mapNotNull {files.optJSONObject(it)}
                    .firstOrNull {
                        val n=it.optString("name").lowercase()
                        (n.endsWith(".mp3") || n.endsWith(".ogg")) &&
                          it.optString("source","").lowercase()!="derivative" &&
                          !n.contains("spectrogram")
                    } ?: continue
                val name=file.optString("name")
                val cleanPath=name.split('/').joinToString("/") {enc(it).replace("+","%20")}
                val title=data.optString("title",name)
                found.add(SavedTrack(
                    id="ia:$identifier:$name",title=title,artist=creator(data),
                    audioUrl="https://archive.org/download/$identifier/$cleanPath",
                    externalUrl="https://archive.org/details/$identifier",
                    source="Internet Archive",license=license,genre="Creative Commons"
                ))
            }
            found.distinctBy {it.id}
        }catch(_:Exception){emptyList()}
    }
}
