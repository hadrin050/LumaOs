package com.lumamusic.app

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.core.content.ContextCompat
import androidx.compose.ui.graphics.Color

class MainActivity:ComponentActivity(){
    val vm:LumaViewModel by viewModels()
    private var player:MediaController?=null
    private val handler=Handler(Looper.getMainLooper())
    private val currentItems=mutableMapOf<String,SavedTrack>()
    var currentTrack by mutableStateOf<SavedTrack?>(null)
        private set
    var playing by mutableStateOf(false)
        private set
    var position by mutableLongStateOf(0)
        private set
    var duration by mutableLongStateOf(0)
        private set
    var playerOpen by mutableStateOf(false)
    var requestPlaylist:SavedTrack? by mutableStateOf(null)
    var requestedImport="Spotify"
    var requestedCover:Playlist?=null

    private val audioPicker=registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()){ uris ->
        if(uris.isNotEmpty()){vm.importAudio(uris);toast("Добавление файлов…")}
    }
    private val listPicker=registerForActivityResult(ActivityResultContracts.OpenDocument()){ uri ->
        if(uri!=null){vm.importList(uri,requestedImport);toast("Импорт списка…")}
    }
    private val coverPicker=registerForActivityResult(ActivityResultContracts.OpenDocument()){ uri ->
        val p=requestedCover
        if(uri!=null&&p!=null)vm.setPlaylistCover(p,uri)
    }
    private val tick=object:Runnable{
        override fun run(){
            player?.let {
                position=it.currentPosition.coerceAtLeast(0)
                duration=it.duration.coerceAtLeast(0)
            }
            handler.postDelayed(this,750)
        }
    }
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        window.statusBarColor=android.graphics.Color.rgb(12,9,21)
        window.navigationBarColor=android.graphics.Color.rgb(12,9,21)
        connectPlayer()
        handler.post(tick)
        setContent { LumaApp(this) }
    }
    private fun connectPlayer(){
        val token=SessionToken(this,ComponentName(this,LumaPlaybackService::class.java))
        val future=MediaController.Builder(this,token).buildAsync()
        future.addListener({
            try{
                player=future.get().also { controller ->
                    controller.addListener(object:Player.Listener{
                        override fun onEvents(p:Player,e:Player.Events){refreshPlayer(p)}
                        override fun onPlayerError(error:PlaybackException){
                            toast("Не удалось загрузить аудио. Попробуй другую песню.")
                        }
                        override fun onMediaItemTransition(item:MediaItem?,reason:Int){
                            currentTrack=item?.mediaId?.let{currentItems[it]}
                            currentTrack?.let{vm.playStarted(it)}
                        }
                    })
                    refreshPlayer(controller)
                }
            }catch(_:Exception){toast("Сервис воспроизведения недоступен")}
        },ContextCompat.getMainExecutor(this))
    }
    private fun refreshPlayer(p:Player){
        playing=p.isPlaying
        position=p.currentPosition.coerceAtLeast(0)
        duration=p.duration.coerceAtLeast(0)
        currentTrack=p.currentMediaItem?.mediaId?.let{currentItems[it]}?:currentTrack
    }
    fun playFrom(t:SavedTrack,tracks:List<SavedTrack>){
        if(!t.playable()){
            openOfficial(t)
            return
        }
        val c=player?:run{toast("Плеер ещё запускается");return}
        val q=tracks.filter{it.playable()}.distinctBy{it.id}.ifEmpty{listOf(t)}
        currentItems.clear()
        val media=q.map { item ->
            currentItems[item.id]=item
            MediaItem.Builder().setMediaId(item.id)
                .setUri(Uri.parse(item.audioUrl))
                .setMediaMetadata(MediaMetadata.Builder()
                    .setTitle(item.title).setArtist(item.artist)
                    .apply {
                        if(item.artwork.isNotBlank())setArtworkUri(Uri.parse(item.artwork))
                    }.build()).build()
        }
        val index=q.indexOfFirst{it.id==t.id}.coerceAtLeast(0)
        c.setMediaItems(media,index,0L);c.prepare();c.play()
        currentTrack=t
    }
    fun pauseOrPlay(){player?.let{if(it.isPlaying)it.pause()else it.play()}}
    fun next(){
        currentTrack?.let{vm.skipped(it)}
        player?.seekToNextMediaItem()
    }
    fun previous(){player?.seekToPreviousMediaItem()}
    fun seekTo(millis:Long){player?.seekTo(millis.coerceAtLeast(0))}
    fun volume(value:Float){
        val audio=getSystemService(AUDIO_SERVICE) as android.media.AudioManager
        val max=audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
        audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC,(value*max).toInt(),0)
    }
    fun syncModes(shuffle:Boolean,repeat:String){
        player?.shuffleModeEnabled=shuffle
        player?.repeatMode=when(repeat){
            "one"->Player.REPEAT_MODE_ONE
            "all"->Player.REPEAT_MODE_ALL
            else->Player.REPEAT_MODE_OFF
        }
    }
    fun sleepTimer(minutes:Int){
        handler.removeCallbacks(sleepAction)
        if(minutes>0){
            sleepAction=Runnable {player?.pause();toast("Таймер сна завершён")}
            handler.postDelayed(sleepAction,minutes*60_000L)
        }
        toast(if(minutes>0)"Таймер: $minutes мин." else "Таймер выключен")
    }
    private var sleepAction=Runnable{}
    fun pickAudio(){audioPicker.launch(arrayOf("audio/*"))}
    fun pickPlaylistExport(provider:String){
        requestedImport=provider
        listPicker.launch(arrayOf("text/plain","text/csv","application/json","application/octet-stream"))
    }
    fun pickCover(p:Playlist){requestedCover=p;coverPicker.launch(arrayOf("image/*"))}
    fun share(p:Playlist,items:List<SavedTrack>){
        val text=buildString {
            appendLine(p.name)
            items.forEach {appendLine(it.artist+" — "+it.title)}
        }
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply{
            type="text/plain";putExtra(Intent.EXTRA_TEXT,text)
        },"Поделиться плейлистом"))
    }
    fun openOfficial(track:SavedTrack){
        val url=track.externalUrl.ifBlank{return}
        openUrl(url)
    }
    fun openUrl(url:String){
        val uri=Uri.parse(url)
        if(uri.scheme!="https"){toast("Небезопасный адрес");return}
        try{startActivity(Intent(Intent.ACTION_VIEW,uri))}
        catch(_:Exception){toast("Не удалось открыть ссылку")}
    }
    fun toast(text:String){Toast.makeText(this,text,Toast.LENGTH_SHORT).show()}
    override fun onDestroy(){
        handler.removeCallbacks(tick)
        handler.removeCallbacks(sleepAction)
        player?.let{MediaController.releaseFuture(com.google.common.util.concurrent.Futures.immediateFuture(it))}
        player=null
        super.onDestroy()
    }
}
