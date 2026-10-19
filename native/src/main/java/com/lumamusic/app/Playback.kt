package com.lumamusic.app

import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/** Media3 drives system notification, lock screen and Bluetooth transport controls. */
class LumaPlaybackService:MediaSessionService(){
    private var session:MediaSession?=null
    override fun onCreate(){
        super.onCreate()
        val player=ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),true
            ).setHandleAudioBecomingNoisy(true).build()
        session=MediaSession.Builder(this,player).build()
    }
    override fun onGetSession(controllerInfo:MediaSession.ControllerInfo):MediaSession?=session
    override fun onTaskRemoved(rootIntent:android.content.Intent?){
        val player=session?.player
        if(player?.playWhenReady!=true){
            stopSelf()
        }
    }
    override fun onDestroy(){
        session?.run{
            player.release()
            release()
        }
        session=null
        super.onDestroy()
    }
}
