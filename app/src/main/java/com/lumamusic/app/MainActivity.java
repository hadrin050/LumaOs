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
  private static final int PICK=11;
  private WebView web;
  private MusicService service;
  private boolean bound=false;
  private String pending;
  private final Handler handler=new Handler(Looper.getMainLooper());
  private final ExecutorService jobs=Executors.newSingleThreadExecutor();
  private volatile String cached="{\"state\":\"idle\",\"position\":0,\"duration\":0,\"live\":false}";
  private final ServiceConnection connection=new ServiceConnection(){
    @Override public void onServiceConnected(ComponentName n,IBinder b){
      service=((MusicService.LocalBinder)b).getService();
      if(pending!=null){String p=pending;pending=null;play(p);}
    }
    @Override public void onServiceDisconnected(ComponentName n){service=null;}
  };
  private final Runnable poll=new Runnable(){
    @Override public void run(){
      if(service!=null)cached=service.getState();
      handler.postDelayed(this,650);
    }
  };
  @Override public void onCreate(Bundle b){
    super.onCreate(b);
    getWindow().setStatusBarColor(Color.rgb(12,11,20));
    getWindow().setNavigationBarColor(Color.rgb(12,11,20));
    web=new WebView(this);
    web.setBackgroundColor(Color.rgb(12,11,20));
    web.getSettings().setJavaScriptEnabled(true);
    web.getSettings().setDomStorageEnabled(true);
    web.getSettings().setAllowFileAccess(true);
    web.setWebChromeClient(new WebChromeClient());
    web.setWebViewClient(new WebViewClient(){
      @Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest request){
        return !"file".equals(request.getUrl().getScheme());
      }
    });
    web.addJavascriptInterface(new Bridge(),"Android");
    setContentView(web);
    web.loadUrl("file:///android_asset/index.html");
    bound=bindService(new Intent(this,MusicService.class),connection,BIND_AUTO_CREATE);
    handler.post(poll);
  }
  private void send(String event,String json){
    handler.post(()->{
      if(web!=null)web.evaluateJavascript("window["+JSONObject.quote(event)+"]("+json+")",null);
    });
  }
  private void error(String message){send("onError",JSONObject.quote(message));}
  private void play(String json){
    try{
      JSONObject j=new JSONObject(json);
      String url=j.optString("url","");
      String scheme=Uri.parse(url).getScheme();
      if(!"content".equalsIgnoreCase(scheme)&&!"http".equalsIgnoreCase(scheme)&&!"https".equalsIgnoreCase(scheme)){
        error("Неподдерживаемый аудиоадрес");return;
      }
      if(service==null){pending=json;return;}
      Intent i=new Intent(this,MusicService.class);
      if(Build.VERSION.SDK_INT>=26)startForegroundService(i);
      else startService(i);
      if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},22);
      }
      service.play(url,j.optString("name","Музыка"),"radio".equals(j.optString("type")));
    }catch(Exception e){error("Не удалось открыть трек");}
  }
  public final class Bridge {
    @JavascriptInterface public void play(String json){handler.post(()->MainActivity.this.play(json));}
    @JavascriptInterface public void toggle(){handler.post(()->{if(service!=null)service.toggle();});}
    @JavascriptInterface public void seek(int t){handler.post(()->{if(service!=null)service.seek(t);});}
    @JavascriptInterface public String state(){return cached;}
    @JavascriptInterface public void pick(){handler.post(()->{
      Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
      i.setType("audio/*");
      i.addCategory(Intent.CATEGORY_OPENABLE);
      i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
      i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
      startActivityForResult(i,PICK);
    });}
    @JavascriptInterface public void stations(String query){
      jobs.execute(()->fetchStations(query));
    }
  }
  private void fetchStations(String query){
    HttpURLConnection c=null;
    try{
      String api="https://de1.api.radio-browser.info/json/stations/search?hidebroken=true&limit=60&order=votes&reverse=true";
      if(query!=null&&!query.trim().isEmpty())api+="&name="+URLEncoder.encode(query.trim(),"UTF-8");
      else api+="&tag=pop";
      c=(HttpURLConnection)new URL(api).openConnection();
      c.setConnectTimeout(12000);c.setReadTimeout(12000);
      c.setRequestProperty("User-Agent","LumaMusic/1.0 (Android)");
      if(c.getResponseCode()!=200)throw new IOException("HTTP "+c.getResponseCode());
      StringBuilder raw=new StringBuilder();
      try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream(),StandardCharsets.UTF_8))){
        char[] buf=new char[4096];int n;
        while((n=r.read(buf))!=-1){raw.append(buf,0,n);if(raw.length()>2000000)throw new IOException("Too large");}
      }
      JSONArray input=new JSONArray(raw.toString()),output=new JSONArray();
      Set<String> seen=new HashSet<>();
      for(int a=0;a<input.length();a++){
        JSONObject s=input.optJSONObject(a);
        if(s==null)continue;
        String url=s.optString("url_resolved",s.optString("url",""));
        if(!(url.startsWith("http://")||url.startsWith("https://")))continue;
        String codec=s.optString("codec","").toUpperCase(Locale.ROOT);
        if(!(codec.contains("MP3")||codec.contains("AAC")||codec.contains("OGG")||codec.isEmpty()))continue;
        String id=s.optString("stationuuid",url);
        if(!seen.add(id))continue;
        JSONObject j=new JSONObject();
        j.put("id",id);j.put("url",url);j.put("name",s.optString("name","Радио").trim());
        j.put("artist",s.optString("country","Прямой эфир"));j.put("type","radio");
        j.put("genre",s.optString("tags",""));output.put(j);
      }
      send("onStations",output.toString());
    }catch(Exception e){error("Радиостанции не загрузились. Проверь интернет.");}
    finally{if(c!=null)c.disconnect();}
  }
  @Override protected void onActivityResult(int request,int result,Intent data){
    super.onActivityResult(request,result,data);
    if(request!=PICK||result!=RESULT_OK||data==null)return;
    JSONArray arr=new JSONArray();
    Set<String> seen=new HashSet<>();
    if(data.getData()!=null)addFile(data.getData(),arr,seen);
    if(data.getClipData()!=null)for(int k=0;k<data.getClipData().getItemCount();k++)
      addFile(data.getClipData().getItemAt(k).getUri(),arr,seen);
    send("onFiles",arr.toString());
  }
  private void addFile(Uri u,JSONArray output,Set<String> seen){
    if(u==null||!seen.add(u.toString()))return;
    try{getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);}
    catch(Exception ignored){}
    String title="Локальный трек",artist="На телефоне";
    try(Cursor c=getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
      if(c!=null&&c.moveToFirst())title=c.getString(0);
    }catch(Exception ignored){}
    MediaMetadataRetriever mr=new MediaMetadataRetriever();
    try{
      mr.setDataSource(this,u);
      String t=mr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE);
      String a=mr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
      if(t!=null&&!t.isEmpty())title=t;
      if(a!=null&&!a.isEmpty())artist=a;
    }catch(Exception ignored){}
    finally{try{mr.release();}catch(Exception ignored){}}
    try{
      JSONObject j=new JSONObject();
      j.put("id",u.toString());j.put("url",u.toString());
      j.put("name",title);j.put("artist",artist);j.put("type","local");
      output.put(j);
    }catch(Exception ignored){}
  }
  @Override public void onBackPressed(){
    if(web!=null)web.evaluateJavascript("window.goBack()",null);
    else super.onBackPressed();
  }
  @Override protected void onDestroy(){
    handler.removeCallbacks(poll);jobs.shutdownNow();
    if(bound)unbindService(connection);
    if(web!=null){web.removeJavascriptInterface("Android");web.destroy();web=null;}
    super.onDestroy();
  }
}
