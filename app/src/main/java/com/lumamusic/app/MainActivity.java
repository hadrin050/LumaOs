package com.lumamusic.app;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.webkit.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
  private static final int AUDIO_PICK=21, PLAYLIST_PICK=22;
  private WebView web;
  private MusicService music;
  private boolean bound;
  private String pending, importSource="Spotify";
  private final Handler ui=new Handler(Looper.getMainLooper());
  private final ExecutorService queue=Executors.newSingleThreadExecutor();
  private volatile String cached="{\"state\":\"idle\",\"position\":0,\"duration\":0,\"live\":false}";

  private final ServiceConnection connection=new ServiceConnection(){
    public void onServiceConnected(ComponentName name,IBinder b){
      music=((MusicService.LocalBinder)b).getService();
      if(pending!=null){String p=pending;pending=null;play(p);}
    }
    public void onServiceDisconnected(ComponentName n){music=null;}
  };
  private final Runnable refresh=new Runnable(){
    public void run(){
      if(music!=null)cached=music.getState();
      ui.postDelayed(this,650);
    }
  };
  @Override public void onCreate(Bundle b){
    super.onCreate(b);
    getWindow().setStatusBarColor(Color.rgb(11,9,19));
    getWindow().setNavigationBarColor(Color.rgb(11,9,19));
    web=new WebView(this);
    web.setBackgroundColor(Color.rgb(11,9,19));
    web.getSettings().setJavaScriptEnabled(true);
    web.getSettings().setDomStorageEnabled(true);
    web.setWebChromeClient(new WebChromeClient());
    web.setWebViewClient(new WebViewClient(){
      @Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){
        return !"file".equals(r.getUrl().getScheme());
      }
    });
    web.addJavascriptInterface(new Bridge(),"Android");
    setContentView(web);
    web.loadUrl("file:///android_asset/index.html");
    bound=bindService(new Intent(this,MusicService.class),connection,BIND_AUTO_CREATE);
    ui.post(refresh);
  }
  private void callback(String fn,String json) {
    ui.post(()->{
      if(web!=null)web.evaluateJavascript("window["+JSONObject.quote(fn)+"]("+json+")",null);
    });
  }
  private void fail(String message){callback("onError",JSONObject.quote(message));}

  private void play(String data){
    try {
      JSONObject t=new JSONObject(data);
      String url=t.optString("url","");
      Uri uri=Uri.parse(url);
      String scheme=uri.getScheme();
      if(!"content".equalsIgnoreCase(scheme)&&!"https".equalsIgnoreCase(scheme)){
        fail("Этот трек недоступен для воспроизведения.");return;
      }
      if(music==null){pending=data;return;}
      Intent i=new Intent(this,MusicService.class);
      if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);
      if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},24);
      music.play(url,t.optString("name","Музыка"),false);
    }catch(Exception e){fail("Ошибка воспроизведения");}
  }
  // Metadata-only multi-region search. No unlicensed audio files are downloaded.
  private JSONObject readJson(String address) throws Exception {
    HttpURLConnection c=null;
    try{
      c=(HttpURLConnection)new URL(address).openConnection();
      c.setConnectTimeout(11000);c.setReadTimeout(13000);
      c.setRequestProperty("Accept","application/json");
      c.setRequestProperty("User-Agent","LumaMusic/3.0 (Android; music catalog)");
      if(c.getResponseCode()!=200)throw new IOException("HTTP "+c.getResponseCode());
      StringBuilder s=new StringBuilder();
      try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream(),StandardCharsets.UTF_8))){
        char[] buf=new char[4096];int n;
        while((n=r.read(buf))!=-1){s.append(buf,0,n);if(s.length()>3500000)throw new IOException("Oversized response");}
      }
      return new JSONObject(s.toString());
    }finally{if(c!=null)c.disconnect();}
  }
  private void getTracks(String q){
    try{
      String term=q==null?"":q.trim();
      if(term.length()<2){callback("onTracks","[]");return;}
      JSONArray output=new JSONArray();
      Set<String> ids=new HashSet<>();
      // Country storefronts are queried separately to include regional releases.
      String[] countries={"AZ","RU","TR","ES","US","GB"};
      int available=0;
      for(String country:countries){
        try{
          String endpoint="https://itunes.apple.com/search?media=music&entity=song&limit=45&country="
             +country+"&term="+URLEncoder.encode(term,"UTF-8");
          JSONObject data=readJson(endpoint);
          JSONArray tracks=data.optJSONArray("results");
          if(tracks==null)continue;
          available++;
          for(int k=0;k<tracks.length();k++){
            JSONObject source=tracks.optJSONObject(k);
            if(source==null||!"song".equals(source.optString("kind")))continue;
            String trackId=source.optString("trackId","");
            String title=source.optString("trackName","");
            String artist=source.optString("artistName","");
            if(trackId.isEmpty()||title.isEmpty()||!ids.add(trackId))continue;
            JSONObject t=new JSONObject();
            t.put("id","apple:"+trackId);
            t.put("name",title);
            t.put("artist",artist);
            t.put("cover",source.optString("artworkUrl100","").replace("100x100bb","300x300bb"));
            t.put("url","");
            t.put("external",source.optString("trackViewUrl",""));
            t.put("type","catalog");
            t.put("origin","Apple Music");
            t.put("region",country);
            output.put(t);
          }
        }catch(Exception ignored){ }
      }
      // Extra metadata source when Apple returns no match across storefronts.
      if(output.length()==0){
        try {
          JSONObject metadata=readJson("https://musicbrainz.org/ws/2/recording/?fmt=json&limit=50&query="
            +URLEncoder.encode(term,"UTF-8"));
          JSONArray recordings=metadata.optJSONArray("recordings");
          if(recordings!=null)for(int k=0;k<recordings.length();k++){
            JSONObject recording=recordings.optJSONObject(k);
            if(recording==null)continue;
            String artist="";
            JSONArray credits=recording.optJSONArray("artist-credit");
            if(credits!=null){
              for(int a=0;a<credits.length();a++){
                JSONObject person=credits.optJSONObject(a);
                if(person!=null)artist+=person.optString("name","");
                else artist+=credits.optString(a,"");
              }
            }
            JSONObject t=new JSONObject();
            t.put("id","mb:"+recording.optString("id",""));
            t.put("name",recording.optString("title",""));
            t.put("artist",artist);
            t.put("cover","");
            t.put("url","");
            t.put("type","catalog");
            t.put("origin","MusicBrainz");
            t.put("external","https://musicbrainz.org/recording/"+recording.optString("id",""));
            output.put(t);
          }
        }catch(Exception ignored){ }
      }
      callback("onTracks",output.toString());
      if(available==0&&output.length()==0)fail("Каталоги сейчас недоступны. Попробуй позже.");
    }catch(Exception e){fail("Ошибка поиска. Проверь интернет.");}
  }
  public class Bridge {
    @JavascriptInterface public void play(String json){ui.post(()->MainActivity.this.play(json));}
    @JavascriptInterface public void toggle(){ui.post(()->{if(music!=null)music.toggle();});}
    @JavascriptInterface public void seek(int ms){ui.post(()->{if(music!=null)music.seek(ms);});}
    @JavascriptInterface public String state(){return cached;}
    @JavascriptInterface public void search(String text){queue.execute(()->getTracks(text));}
    @JavascriptInterface public void pickAudio(){ui.post(()->{
      Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("audio/*");
      i.addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
      i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
      startActivityForResult(i,AUDIO_PICK);
    });}
    @JavascriptInterface public void importPlaylist(String source){
      ui.post(()->{
        importSource=source;
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"text/plain","text/csv","application/json","application/octet-stream","audio/x-mpegurl","application/vnd.apple.mpegurl"});
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(i,PLAYLIST_PICK);
      });
    }
    @JavascriptInterface public void openExternal(String link){
      ui.post(()->{
        try{
          Uri u=Uri.parse(link);
          if(!"https".equalsIgnoreCase(u.getScheme()))return;
          Intent i=new Intent(Intent.ACTION_VIEW,u);
          startActivity(i);
        }catch(Exception ignored){}
      });
    }
  }
  @Override protected void onActivityResult(int req,int result,Intent d){
    super.onActivityResult(req,result,d);
    if(result!=RESULT_OK||d==null)return;
    if(req==AUDIO_PICK){
      JSONArray resultList=new JSONArray();
      Set<String> ids=new HashSet<>();
      if(d.getData()!=null)addAudio(d.getData(),resultList,ids);
      if(d.getClipData()!=null)for(int i=0;i<d.getClipData().getItemCount();i++)
        addAudio(d.getClipData().getItemAt(i).getUri(),resultList,ids);
      callback("onAudio",resultList.toString());
    }else if(req==PLAYLIST_PICK && d.getData()!=null){
      try {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(InputStream in=getContentResolver().openInputStream(d.getData())){
          if(in==null)throw new IOException("No file");
          byte[] buf=new byte[8192];int n;
          while((n=in.read(buf))!=-1){out.write(buf,0,n);if(out.size()>2000000)throw new IOException("Too large");}
        }
        JSONObject data=new JSONObject();
        data.put("source",importSource);
        data.put("text",out.toString("UTF-8"));
        callback("onPlaylistImport",data.toString());
      }catch(Exception e){fail("Невозможно прочитать файл. Используй CSV, TXT или JSON до 2 МБ.");}
    }
  }
  private void addAudio(Uri uri,JSONArray arr,Set<String> ids){
    if(uri==null||!ids.add(uri.toString()))return;
    try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
    String name="Мой трек",artist="На телефоне";
    try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
      if(c!=null&&c.moveToFirst())name=c.getString(0);
    }catch(Exception ignored){}
    MediaMetadataRetriever m=new MediaMetadataRetriever();
    try{
      m.setDataSource(this,uri);
      String a=m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
      String n=m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE);
      if(n!=null&&!n.isEmpty())name=n;
      if(a!=null&&!a.isEmpty())artist=a;
    }catch(Exception ignored){}
    finally{try{m.release();}catch(Exception ignored){}}
    try {
      JSONObject j=new JSONObject();
      j.put("id","local:"+uri.toString());
      j.put("url",uri.toString());
      j.put("name",name);
      j.put("artist",artist);
      j.put("type","local");
      j.put("origin","Телефон");
      arr.put(j);
    }catch(Exception ignored){}
  }
  @Override public void onBackPressed(){if(web!=null)web.evaluateJavascript("window.goBack()",null);else super.onBackPressed();}
  @Override protected void onDestroy(){
    ui.removeCallbacks(refresh);
    queue.shutdownNow();
    if(bound)unbindService(connection);
    if(web!=null){web.removeJavascriptInterface("Android");web.destroy();web=null;}
    super.onDestroy();
  }
}
