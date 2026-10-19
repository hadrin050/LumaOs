package com.lumamusic.app;

import android.app.*;
import android.content.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import org.json.JSONObject;

public class MusicService extends Service {
  public static final String TOGGLE="com.lumamusic.app.TOGGLE";
  public static final String STOP="com.lumamusic.app.STOP";
  private static final String CHANNEL="luma_music";
  private final IBinder binder=new LocalBinder();
  private MediaPlayer player;
  private boolean prepared=false,live=false;
  private String state="idle",title="Luma Music";
  private int duration=0;

  public final class LocalBinder extends Binder {
    public MusicService getService(){return MusicService.this;}
  }
  @Override public void onCreate(){
    super.onCreate();
    if(Build.VERSION.SDK_INT>=26){
      NotificationChannel c=new NotificationChannel(CHANNEL,"Воспроизведение музыки",NotificationManager.IMPORTANCE_LOW);
      getSystemService(NotificationManager.class).createNotificationChannel(c);
    }
  }
  @Override public IBinder onBind(Intent i){return binder;}
  private PendingIntent button(String action,int id) {
    Intent i=new Intent(this,MusicService.class).setAction(action);
    return PendingIntent.getService(this,id,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  }
  private void notification(){
    Intent open=new Intent(this,MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
    PendingIntent activity=PendingIntent.getActivity(this,0,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
    b.setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(title)
      .setContentText("playing".equals(state)?"Играет":"loading".equals(state)?"Загрузка":("paused".equals(state)?"Пауза":"Luma Music"))
      .setContentIntent(activity)
      .setOngoing("playing".equals(state)||"loading".equals(state))
      .addAction("playing".equals(state)?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,
        "playing".equals(state)?"Пауза":"Играть",button(TOGGLE,1))
      .addAction(android.R.drawable.ic_menu_close_clear_cancel,"Стоп",button(STOP,2));
    startForeground(88,b.build());
  }
  @Override public int onStartCommand(Intent i,int flags,int startId){
    if(i!=null&&STOP.equals(i.getAction())) {stopPlayback();return START_NOT_STICKY;}
    if(i!=null&&TOGGLE.equals(i.getAction())) {toggle();return START_NOT_STICKY;}
    notification();
    return START_NOT_STICKY;
  }
  public void play(String url,String name,boolean isLive){
    release();
    title=name==null||name.isEmpty()?"Музыка":name;
    live=isLive; duration=0;prepared=false;state="loading";
    notification();
    try{
      MediaPlayer p=new MediaPlayer();player=p;
      p.setAudioAttributes(new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
      p.setWakeMode(getApplicationContext(),PowerManager.PARTIAL_WAKE_LOCK);
      Uri u=Uri.parse(url);
      if("content".equalsIgnoreCase(u.getScheme())) p.setDataSource(this,u);
      else if("https".equalsIgnoreCase(u.getScheme())||"http".equalsIgnoreCase(u.getScheme()))p.setDataSource(url);
      else throw new IllegalArgumentException("Invalid URL");
      p.setOnPreparedListener(mp->{
        if(player!=mp)return;
        prepared=true;duration=Math.max(0,mp.getDuration());
        mp.start();state="playing";notification();
      });
      p.setOnCompletionListener(mp->{if(player==mp){state="ended";notification();}});
      p.setOnErrorListener((mp,what,extra)->{
        if(player==mp){prepared=false;state="error";notification();}
        return true;
      });
      p.prepareAsync();
    }catch(Exception e){release();state="error";notification();}
  }
  public void toggle(){
    if(player==null||!prepared)return;
    try{
      if(player.isPlaying()){player.pause();state="paused";}
      else{player.start();state="playing";}
      notification();
    }catch(Exception ignored){state="error";}
  }
  public void seek(int time){
    if(player!=null&&prepared&&!live&&duration>0){
      try{player.seekTo(Math.max(0,Math.min(time,duration)));}catch(Exception ignored){}
    }
  }
  public String getState(){
    int pos=0;
    if(player!=null&&prepared){
      try{pos=Math.max(0,player.getCurrentPosition());}catch(Exception ignored){}
    }
    JSONObject j=new JSONObject();
    try{
      j.put("state",state);j.put("position",pos);j.put("duration",duration);
      j.put("live",live);j.put("title",title);
    }catch(Exception ignored){}
    return j.toString();
  }
  public void stopPlayback(){
    release();state="idle";title="Luma Music";stopForeground(true);stopSelf();
  }
  private void release(){
    prepared=false;
    if(player!=null){try{player.reset();player.release();}catch(Exception ignored){} player=null;}
  }
  @Override public void onDestroy(){release();super.onDestroy();}
}
