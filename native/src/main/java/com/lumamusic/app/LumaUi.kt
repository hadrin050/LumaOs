package com.lumamusic.app

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.webkit.WebView
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.imageLoader
import kotlinx.coroutines.delay

private val Ink=Color(0xFF0C0915)
private val Panel=Color(0xFF1D1729)
private val CardInk=Color(0xFF292038)
private val Purple=Color(0xFFC5A9FF)
private val Secondary=Color(0xFFADA2BB)
private val AccentPink=Color(0xFFF090DA)

private val labels=mapOf(
 "ru" to mapOf("home" to "Главная","search" to "Поиск","charts" to "Чарты","library" to "Медиатека","settings" to "Настройки","play" to "Слушать","favorites" to "Избранное"),
 "az" to mapOf("home" to "Əsas","search" to "Axtarış","charts" to "Çartlar","library" to "Kitabxana","settings" to "Ayarlar","play" to "Dinlə","favorites" to "Sevimlilər"),
 "en" to mapOf("home" to "Home","search" to "Search","charts" to "Charts","library" to "Library","settings" to "Settings","play" to "Play","favorites" to "Favorites"),
 "tr" to mapOf("home" to "Ana sayfa","search" to "Ara","charts" to "Listeler","library" to "Kitaplık","settings" to "Ayarlar","play" to "Dinle","favorites" to "Favoriler")
)
private fun label(language:String,key:String):String=labels[language]?.get(key)?:labels["ru"]?.get(key)?:key
private fun mins(ms:Long):String {
 val s=ms.coerceAtLeast(0)/1000
 return (s/60).toString()+":"+(s%60).toString().padStart(2,'0')
}
@Composable
fun LumaApp(activity:MainActivity){
 val vm=activity.vm
 val settings by vm.settings.collectAsStateWithLifecycle()
 val library by vm.library.collectAsStateWithLifecycle()
 val favorites by vm.favorites.collectAsStateWithLifecycle()
 val recent by vm.recent.collectAsStateWithLifecycle()
 val local by vm.local.collectAsStateWithLifecycle()
 val playlists by vm.playlists.collectAsStateWithLifecycle()
 val chartSongs by vm.charts.collectAsStateWithLifecycle()
 val chartRegion by vm.chartRegion.collectAsStateWithLifecycle()
 val openMusic by vm.openTracks.collectAsStateWithLifecycle()
 val error by vm.error.collectAsStateWithLifecycle()
 val busy by vm.busy.collectAsStateWithLifecycle()
 var tab by remember { mutableStateOf("home") }
 var details by remember { mutableStateOf<SavedTrack?>(null) }
 var adding by remember { mutableStateOf<SavedTrack?>(null) }
 var newPlaylist by remember { mutableStateOf(false) }
 var chosenPlaylist by remember { mutableStateOf<Playlist?>(null) }
 var sleepDialog by remember { mutableStateOf(false) }
 var wave by remember { mutableStateOf(false) }

 val scheme=if(settings.light)lightColorScheme(primary=Color(0xFF743AC5),background=Color(0xFFF5F2FA),surface=Color(0xFFFDFBFF))
            else darkColorScheme(primary=Purple,background=Ink,surface=Panel,onSurface=Color.White,onBackground=Color.White)
 LaunchedEffect(settings.shuffle,settings.repeat){activity.syncModes(settings.shuffle,settings.repeat)}
 LaunchedEffect(tab){if(tab=="charts"&&chartSongs.isEmpty())vm.charts(chartRegion)}
 MaterialTheme(colorScheme=scheme){
 Scaffold(
  containerColor=scheme.background,
  topBar={
   Row(Modifier.fillMaxWidth().background(scheme.background)
       .padding(start=19.dp,end=13.dp,top=13.dp,bottom=7.dp),
       verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
    Row(verticalAlignment=Alignment.CenterVertically) {
      Box(Modifier.size(37.dp).background(Brush.linearGradient(listOf(Color(0xFF6E40D8),AccentPink)),RoundedCornerShape(13.dp)),contentAlignment=Alignment.Center){
       Icon(Icons.Default.MusicNote,null,tint=Color.White)
      }
      Spacer(Modifier.width(9.dp))
      Text("LUMA",fontSize=25.sp,fontWeight=FontWeight.Black,letterSpacing=(-1).sp)
      Text(".",fontSize=27.sp,fontWeight=FontWeight.Black,color=Purple)
    }
    IconButton(onClick={tab="settings"}){Icon(Icons.Default.Tune,"Settings")}
   }
  },
  bottomBar={
    Column {
     activity.currentTrack?.let {track->
      Row(Modifier.fillMaxWidth().padding(horizontal=9.dp, vertical=2.dp)
         .background(Brush.horizontalGradient(listOf(Color(0xFF533273),Color(0xFF352346))),RoundedCornerShape(15.dp))
         .clickable{activity.playerOpen=true}.padding(8.dp),verticalAlignment=Alignment.CenterVertically){
       Cover(track,44)
       Spacer(Modifier.width(10.dp))
       Column(Modifier.weight(1f)){Text(track.title,maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=13.sp,fontWeight=FontWeight.Bold)
         Text(track.artist,maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=11.sp,color=Color(0xFFE0CDEA))}
       IconButton(onClick={activity.pauseOrPlay()}){Icon(if(activity.playing)Icons.Default.Pause else Icons.Default.PlayArrow,"Pause / Play")}
       IconButton(onClick={activity.next()}){Icon(Icons.Default.SkipNext,"Next")}
      }
     }
     NavigationBar(containerColor=scheme.surface,tonalElevation=0.dp){
      val names=listOf("home","search","charts","library","settings")
      val icons=listOf(Icons.Default.Home,Icons.Default.Search,Icons.Default.BarChart,Icons.Default.LibraryMusic,Icons.Default.Settings)
      names.forEachIndexed { index,key->
       NavigationBarItem(selected=tab==key,onClick={tab=key},
        icon={Icon(icons[index],key,modifier=Modifier.size(21.dp))},
        label={Text(label(settings.language,key),fontSize=10.sp)},alwaysShowLabel=true)
      }
     }
    }
  }
 ) { padding ->
  Box(Modifier.fillMaxSize().padding(padding)){
   when(tab){
    "home"->HomeScreen(vm,activity,library,favorites,recent,openMusic,busy,onPlay={song,list->activity.playFrom(song,list)},onDetails={details=it},onAdd={adding=it},onNav={tab=it},onWave={
      val list=vm.recommendations(library+openMusic,recent)
      if(list.isNotEmpty()){activity.playFrom(list.first(),list);wave=true;vm.setRepeat("all");vm.setShuffle(true)}
      else activity.toast("Сначала добавь музыку или найди треки со свободной лицензией")
    })
    "search"->SearchScreen(vm,activity,library,onPlay={song,list->activity.playFrom(song,list)},onDetails={details=it},onAdd={adding=it})
    "charts"->ChartsScreen(activity,vm,chartRegion,chartSongs,busy,error,onDetails={details=it},onAdd={adding=it})
    "library"->LibraryScreen(activity,vm,library,local,favorites,recent,playlists,onPlay={song,list->activity.playFrom(song,list)},onDetails={details=it},onAdd={adding=it},onNew={newPlaylist=true},onSelected={chosenPlaylist=it})
    "settings"->SettingsScreen(activity,vm,settings,onTimer={sleepDialog=true})
   }
   if(error.isNotBlank() && (tab=="charts"||tab=="search")){
     Text(error,Modifier.align(Alignment.BottomCenter).padding(bottom=8.dp).background(Color(0xFF33233C),RoundedCornerShape(9.dp)).padding(8.dp),fontSize=11.sp)
   }
  }
 }
 if(activity.playerOpen && activity.currentTrack!=null) {
  Dialog(onDismissRequest={activity.playerOpen=false},properties=DialogProperties(usePlatformDefaultWidth=false)){
   LargePlayer(activity,settings,onAdd={adding=it},onFavorite=vm::toggleFavorite)
  }
 }
 if(details!=null) {
  val item=details!!
  AlertDialog(onDismissRequest={details=null},title={Text(item.title)},
   text={Column {
    Text(item.artist+" • "+item.source,color=Secondary)
    Spacer(Modifier.height(10.dp))
    if(item.playable())Text("Доступно полное воспроизведение. Лицензия: "+item.license)
    else Text("Каталог содержит сведения о песне, но не аудиофайл. Для полного прослушивания открой лицензионный сервис.")
    if(item.album.isNotBlank())Text("Альбом: "+item.album,fontSize=12.sp)
   }},
   confirmButton={
    TextButton(onClick={details=null;activity.openOfficial(item)}){Text("Открыть в сервисе")}
   },
   dismissButton={TextButton(onClick={details=null}){Text("Закрыть")}}
  )
 }
 if(adding!=null){
  AlertDialog(onDismissRequest={adding=null},title={Text("Добавить в плейлист")},
   text={
    Column {
     if(playlists.isEmpty())Text("Сначала создай плейлист")
     playlists.forEach {p->
      TextButton(onClick={vm.addToPlaylist(p,adding!!);adding=null}){Text(p.name)}
     }
     TextButton(onClick={adding=null;newPlaylist=true}){Text("＋ Новый плейлист")}
    }
   },confirmButton={TextButton(onClick={adding=null}){Text("Готово")}})
 }
 if(newPlaylist){
  var name by remember { mutableStateOf("") }
  AlertDialog(onDismissRequest={newPlaylist=false},
   title={Text("Новый плейлист")},
   text={OutlinedTextField(value=name,onValueChange={name=it.take(64)},label={Text("Название")})},
   confirmButton={TextButton(onClick={vm.createPlaylist(name);newPlaylist=false}){Text("Создать")}},
   dismissButton={TextButton(onClick={newPlaylist=false}){Text("Отмена")}})
 }
 if(sleepDialog){
  AlertDialog(onDismissRequest={sleepDialog=false},title={Text("Таймер сна")},
   text={Column {
    listOf(0,15,30,60).forEach {m->
     TextButton(onClick={activity.sleepTimer(m);sleepDialog=false}){
      Text(if(m==0)"Выключить таймер" else "$m минут")
     }
    }
   }},confirmButton={TextButton(onClick={sleepDialog=false}){Text("Закрыть")}})
 }
 }
}
@Composable private fun Cover(t:SavedTrack,size:Int=54){
 if(t.artwork.isNotBlank()){
  AsyncImage(model=t.artwork,contentDescription="Обложка",contentScale=ContentScale.Crop,
   modifier=Modifier.size(size.dp).background(CardInk,RoundedCornerShape(12.dp)))
 }else{
  Box(Modifier.size(size.dp).background(Brush.linearGradient(listOf(Color(0xFF5F3FA9),Color(0xFFE180C8))),RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center){
   Icon(Icons.Default.MusicNote,null,tint=Color.White)
  }
 }
}
@Composable private fun Header(title:String,subtitle:String?=null){
 Column(Modifier.padding(top=10.dp,bottom=12.dp)){
  Text(title,fontWeight=FontWeight.Bold,fontSize=21.sp)
  if(subtitle!=null)Text(subtitle,fontSize=12.sp,color=Secondary)
 }
}
@Composable private fun TrackRow(track:SavedTrack,queue:List<SavedTrack>,vm:LumaViewModel,
 onPlay:(SavedTrack,List<SavedTrack>)->Unit,onDetails:(SavedTrack)->Unit,onAdd:(SavedTrack)->Unit){
 val favorites by vm.favorites.collectAsStateWithLifecycle()
 val isLiked=favorites.any{it.id==track.id}
 Surface(shape=RoundedCornerShape(15.dp),color=MaterialTheme.colorScheme.surface,
  modifier=Modifier.fillMaxWidth().padding(bottom=7.dp)){
  Row(Modifier.fillMaxWidth().clickable{
    if(track.playable())onPlay(track,queue)else onDetails(track)
   }.padding(9.dp),verticalAlignment=Alignment.CenterVertically){
    Cover(track,53)
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)){
     Text(track.title,fontWeight=FontWeight.SemiBold,fontSize=14.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
     Text(track.artist,fontSize=12.sp,color=Secondary,maxLines=1,overflow=TextOverflow.Ellipsis)
     Text(if(track.playable())"▶ Лицензированный поток / локально" else "↗ Каталог · открыть сервис",
      color=if(track.playable())Purple else Secondary,fontSize=10.sp,maxLines=1)
    }
    IconButton(onClick={vm.toggleFavorite(track)},modifier=Modifier.size(32.dp)){
      Icon(if(isLiked)Icons.Default.Favorite else Icons.Default.FavoriteBorder,
        "Избранное",tint=if(isLiked)AccentPink else Secondary,modifier=Modifier.size(20.dp))
    }
    IconButton(onClick={onAdd(track)},modifier=Modifier.size(32.dp)){
      Icon(Icons.Default.Add,"Добавить в плейлист",modifier=Modifier.size(21.dp))
    }
  }
 }
}
@Composable private fun SongSection(
 name:String,tracks:List<SavedTrack>,vm:LumaViewModel,
 onPlay:(SavedTrack,List<SavedTrack>)->Unit,onDetails:(SavedTrack)->Unit,onAdd:(SavedTrack)->Unit
){
 if(tracks.isEmpty())return
 Header(name)
 tracks.take(8).forEach {t->TrackRow(t,tracks,vm,onPlay,onDetails,onAdd)}
}
@Composable private fun EmptyState(title:String,text:String){
 Column(Modifier.fillMaxWidth().padding(vertical=19.dp)
   .background(MaterialTheme.colorScheme.surface,RoundedCornerShape(17.dp)).padding(23.dp),
   horizontalAlignment=Alignment.CenterHorizontally){
   Icon(Icons.Default.LibraryMusic,null,modifier=Modifier.size(37.dp),tint=Purple)
   Spacer(Modifier.height(9.dp))
   Text(title,fontWeight=FontWeight.Bold)
   Spacer(Modifier.height(4.dp))
   Text(text,color=Secondary,fontSize=12.sp)
 }
}
