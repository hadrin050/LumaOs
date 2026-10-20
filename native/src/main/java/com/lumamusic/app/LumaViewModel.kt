package com.lumamusic.app

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.media.MediaMetadataRetriever
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class LumaViewModel(application:Application):AndroidViewModel(application){
    private val context=application.applicationContext
    private val dao=LumaDatabase.get(context).library()
    private val catalog=CatalogRepository()
    private val settingStore=SettingsStore(context)
    val library=dao.allTracks().stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),emptyList())
    val favorites=dao.favorites().stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),emptyList())
    val recent=dao.recent().stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),emptyList())
    val playlists=dao.playlists().stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),emptyList())
    val local=dao.localTracks().stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),emptyList())
    val settings=settingStore.values.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),LumaSettings())
    val selectedPlaylistId=MutableStateFlow("")
    val selectedTracks=selectedPlaylistId.flatMapLatest { id ->
        if(id.isBlank())flowOf(emptyList()) else dao.playlistTracks(id)
    }.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000),emptyList())

    val results=MutableStateFlow<List<SavedTrack>>(emptyList())
    val openTracks=MutableStateFlow<List<SavedTrack>>(emptyList())
    val charts=MutableStateFlow<List<RankedTrack>>(emptyList())
    val busy=MutableStateFlow(false)
    val error=MutableStateFlow("")
    val chartRegion=MutableStateFlow("az")
    private var searchJob:Job?=null
    private var chartJob:Job?=null
    fun search(query:String){
        searchJob?.cancel()
        searchJob=viewModelScope.launch {
            if(query.trim().length<2){results.value=emptyList();return@launch}
            busy.value=true;error.value=""
            try{
                results.value=catalog.search(query)
                if(results.value.isEmpty())error.value="Ничего не найдено в доступных каталогах"
            }catch(e:Exception){error.value="Поиск недоступен: "+(e.message?:"сеть")}
            finally{busy.value=false}
        }
    }
    fun charts(region:String){
        chartJob?.cancel()
        chartRegion.value=region
        chartJob=viewModelScope.launch {
            busy.value=true;error.value=""
            try{
                charts.value=catalog.charts(region)
                if(charts.value.isEmpty())error.value="Официальный чарт недоступен в этом регионе"
            }catch(e:Exception){charts.value=emptyList();error.value=e.message?:"Ошибка"}
            finally{busy.value=false}
        }
    }
    private var initiallyLoadedOpenMusic=false
    fun ensureOpenMusic(){
        if(!initiallyLoadedOpenMusic){
            initiallyLoadedOpenMusic=true
            findOpenMusic("")
        }
    }
    fun findOpenMusic(term:String=""){
        viewModelScope.launch {
            busy.value=true;error.value=""
            try{
                openTracks.value=catalog.openMusic(term)
                if(openTracks.value.isEmpty())error.value="Музыка с проверенной лицензией не найдена. Попробуй другой запрос."
            }catch(e:Exception){error.value="Не удалось загрузить свободную музыку"}
            finally{busy.value=false}
        }
    }
    fun saveTrack(track:SavedTrack){
        viewModelScope.launch(Dispatchers.IO){
            val prev=dao.byId(track.id)
            dao.putTrack(
                if(prev!=null)track.copy(favorite=prev.favorite,plays=prev.plays,
                    skips=prev.skips,lastPlayed=prev.lastPlayed,addedAt=prev.addedAt)
                else track
            )
        }
    }
    fun toggleFavorite(track:SavedTrack){
        viewModelScope.launch(Dispatchers.IO){
            val old=dao.byId(track.id)
            if(old==null)dao.putTrack(track.copy(favorite=true))
            else dao.setFavorite(track.id,!old.favorite)
        }
    }
    fun playStarted(track:SavedTrack){
        viewModelScope.launch(Dispatchers.IO) {
            val previous=dao.byId(track.id)
            if(previous==null)dao.putTrack(track)
            dao.countPlay(track.id,System.currentTimeMillis())
        }
    }
    fun skipped(track:SavedTrack){
        viewModelScope.launch(Dispatchers.IO) { dao.countSkip(track.id) }
    }
    fun createPlaylist(name:String){
        if(name.isBlank())return
        viewModelScope.launch(Dispatchers.IO){
            dao.putPlaylist(Playlist(UUID.randomUUID().toString(),name.trim()))
        }
    }
    fun renamePlaylist(p:Playlist,name:String){
        if(name.isBlank())return
        viewModelScope.launch(Dispatchers.IO){dao.putPlaylist(p.copy(name=name.trim()))}
    }
    fun setPlaylistCover(p:Playlist,uri:Uri){
        try{context.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)}catch(_:Exception){}
        viewModelScope.launch(Dispatchers.IO){dao.setPlaylistCover(p.id,uri.toString())}
    }
    fun deletePlaylist(p:Playlist){
        viewModelScope.launch(Dispatchers.IO){dao.clearPlaylist(p.id);dao.deletePlaylist(p.id)}
    }
    fun addToPlaylist(p:Playlist,track:SavedTrack){
        viewModelScope.launch(Dispatchers.IO){
            val previous=dao.byId(track.id)
            if(previous==null)dao.putTrack(track)
            dao.addToPlaylist(PlaylistEntry(p.id,track.id,dao.nextPosition(p.id)))
        }
    }
    fun moveInPlaylist(p:Playlist,track:SavedTrack,shift:Int){
        viewModelScope.launch(Dispatchers.IO){
            val entries=dao.orderedPlaylistEntries(p.id)
            val from=entries.indexOfFirst{it.trackId==track.id}
            val to=from+shift
            if(from !in entries.indices || to !in entries.indices)return@launch
            val a=entries[from];val b=entries[to]
            dao.setEntryPosition(p.id,a.trackId,b.position)
            dao.setEntryPosition(p.id,b.trackId,a.position)
        }
    }
    fun removeFromPlaylist(p:Playlist,track:SavedTrack){
        viewModelScope.launch(Dispatchers.IO){dao.removeFromPlaylist(p.id,track.id)}
    }
    fun setLanguage(x:String){viewModelScope.launch{settingStore.language(x)}}
    fun setLight(x:Boolean){viewModelScope.launch{settingStore.light(x)}}
    fun setShuffle(x:Boolean){viewModelScope.launch{settingStore.shuffle(x)}}
    fun setRepeat(x:String){viewModelScope.launch{settingStore.repeat(x)}}

    fun importAudio(uris:List<Uri>){
        viewModelScope.launch(Dispatchers.IO){
            for(uri in uris){
                try{
                    context.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }catch(_:Exception){}
                var title=uri.lastPathSegment?:"Audio"
                var artist="Local file"
                try{
                    context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
                        if(it.moveToFirst())title=it.getString(0)
                    }
                }catch(_:Exception){}
                val retriever=MediaMetadataRetriever()
                try{
                    retriever.setDataSource(context,uri)
                    title=retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?:title
                    artist=retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?:artist
                }catch(_:Exception){}
                finally{runCatching{retriever.release()}}
                val track=SavedTrack("local:"+uri.toString(),title,artist,audioUrl=uri.toString(),source="Device")
                dao.putTrack(dao.byId(track.id)?.let{track.copy(favorite=it.favorite,plays=it.plays,lastPlayed=it.lastPlayed,addedAt=it.addedAt)}?:track)
            }
        }
    }

    fun importList(uri:Uri,provider:String){
        viewModelScope.launch(Dispatchers.IO){
            try{
                val str=context.contentResolver.openInputStream(uri)?.bufferedReader()?.use{
                    it.readText().take(2_000_000)
                }?:throw IllegalArgumentException("Empty file")
                val songs=parseImport(str,provider).take(500)
                if(songs.isEmpty()){error.value="Файл не содержит подходящих песен";return@launch}
                val p=Playlist(UUID.randomUUID().toString(),"$provider • импорт")
                dao.putPlaylist(p)
                songs.forEachIndexed { index,s ->
                    if(dao.byId(s.id)==null)dao.putTrack(s)
                    dao.addToPlaylist(PlaylistEntry(p.id,s.id,index))
                }
                selectedPlaylistId.value=p.id
                error.value="Добавлено названий песен: "+songs.size+". Аудиофайлы не переносились."
            }catch(_:Exception){error.value="Не удалось прочитать CSV, TXT или JSON"}
        }
    }
    private fun parseImport(text:String,provider:String):List<SavedTrack>{
        val list=mutableListOf<SavedTrack>()
        fun add(title:String,artist:String){
            val t=title.trim().take(200);val a=artist.trim().take(160)
            if(t.isEmpty())return
            val id="import:"+provider+":"+t.lowercase()+":"+a.lowercase()
            list.add(SavedTrack(id,t,a.ifBlank{"Unknown"},source=provider+" import"))
        }
        val raw=text.trim().removePrefix("\uFEFF")
        if(raw.startsWith("{")||raw.startsWith("[")){
            try{
                fun process(v:Any?){
                    when(v){
                        is JSONArray -> (0 until v.length()).forEach{process(v.opt(it))}
                        is JSONObject ->{
                            val nested=v.opt("tracks")?:v.opt("items")?:v.opt("track")
                            if(nested is JSONArray || nested is JSONObject)process(nested)
                            else {
                                val title=listOf("name","title","Track Name","trackName").firstNotNullOfOrNull{
                                    v.optString(it).takeIf{it.isNotEmpty()}
                                }?:""
                                val artist=listOf("artist","artistName","Artist Name(s)").firstNotNullOfOrNull{
                                    v.optString(it).takeIf{it.isNotEmpty()}
                                }?:""
                                add(title,artist)
                            }
                        }
                    }
                }
                process(if(raw.startsWith("["))JSONArray(raw) else JSONObject(raw))
                return list.distinctBy{it.id}
            }catch(_:Exception){}
        }
        val lines=raw.lines().filter{it.isNotBlank()}
        val header=lines.firstOrNull()?.lowercase()?:""
        if(header.contains("track name")||header.contains("artist")){
            // CSV export, supports comma-separated and quoted fields in standard exports.
            fun csv(line:String):List<String>{
                val out=mutableListOf<String>();val sb=StringBuilder();var quoted=false;var i=0
                while(i<line.length){
                    val ch=line[i]
                    when {
                        ch=='"' -> if(quoted&&i+1<line.length&&line[i+1]=='"'){sb.append('"');i++}else quoted=!quoted
                        ch==','&&!quoted->{out.add(sb.toString());sb.clear()}
                        else->sb.append(ch)
                    }
                    i++
                }
                out.add(sb.toString());return out
            }
            val columns=csv(lines[0]).map{it.lowercase().replace(Regex("[^a-z]"),"")}
            val ti=columns.indexOfFirst{it in listOf("trackname","name","title","song")}
            val ai=columns.indexOfFirst{it in listOf("artist","artistname","artistnames","artists")}
            for(line in lines.drop(1)){
                val fields=csv(line)
                if(ti in fields.indices)add(fields[ti],fields.getOrElse(ai){""})
            }
        }else{
            for(line in lines){
                if(line.startsWith("#")||line.startsWith("http"))continue
                val sep=if(line.contains(" - "))" - " else if(line.contains(" — "))" — " else null
                if(sep!=null){
                    val split=line.split(sep,limit=2);add(split.getOrElse(1){""},split[0])
                }else add(line,"")
            }
        }
        return list.distinctBy{it.id}
    }
    fun recommendations(available:List<SavedTrack>,recent:List<SavedTrack>):List<SavedTrack>{
        val tags=(recent+available.filter{it.favorite}).flatMap{listOf(it.artist,it.genre)}
            .filter{it.isNotBlank()}.groupingBy{it.lowercase()}.eachCount()
        return available.filter{it.playable()}
            .sortedByDescending {
                (tags[it.artist.lowercase()]?:0)*5 + (tags[it.genre.lowercase()]?:0)*2 +
                    it.plays*3+(if(it.favorite)12 else 0)-it.skips*4
            }
    }
}
