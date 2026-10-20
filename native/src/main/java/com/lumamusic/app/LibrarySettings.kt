package com.lumamusic.app

import android.content.Intent
import android.media.audiofx.AudioEffect
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import coil.imageLoader
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun LibraryScreen(activity:MainActivity,vm:LumaViewModel,all:List<SavedTrack>,
 local:List<SavedTrack>,favorites:List<SavedTrack>,recent:List<SavedTrack>,playlists:List<Playlist>,
 onPlay:(SavedTrack,List<SavedTrack>)->Unit,onDetails:(SavedTrack)->Unit,
 onAdd:(SavedTrack)->Unit,onNew:()->Unit,onSelected:(Playlist?)->Unit){
 val selectedId by vm.selectedPlaylistId.collectAsStateWithLifecycle()
 val selectedTracks by vm.selectedTracks.collectAsStateWithLifecycle()
 val selected=playlists.firstOrNull{it.id==selectedId}
 var category by remember { mutableStateOf("playlists") }
 var search by remember { mutableStateOf("") }
 var rename by remember { mutableStateOf<Playlist?>(null) }
 var delete by remember { mutableStateOf<Playlist?>(null) }
 Column(Modifier.fillMaxSize().padding(horizontal=16.dp)){
  if(selected!=null) {
   Row(verticalAlignment=Alignment.CenterVertically){
    IconButton(onClick={vm.selectedPlaylistId.value=""}){Icon(Icons.Default.ArrowBack,"Назад")}
    Column(Modifier.weight(1f)){
     Text(selected.name,fontSize=20.sp,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
     Text(selectedTracks.size.toString()+" песен",fontSize=11.sp,color=Secondary)
    }
    IconButton(onClick={activity.pickCover(selected)}){Icon(Icons.Default.Image,"Обложка")}
    IconButton(onClick={rename=selected}){Icon(Icons.Default.Edit,"Переименовать")}
    IconButton(onClick={activity.share(selected,selectedTracks)}){Icon(Icons.Default.Share,"Поделиться")}
    IconButton(onClick={delete=selected}){Icon(Icons.Default.Delete,"Удалить")}
   }
   if(selected.coverUri.isNotBlank()){
    AsyncImage(model=selected.coverUri,contentDescription="Обложка плейлиста",
     modifier=Modifier.fillMaxWidth().height(170.dp).padding(bottom=9.dp),contentScale=ContentScale.Crop)
   }
   LazyColumn {
    items(selectedTracks,key={it.id}){t->
     Row(verticalAlignment=Alignment.CenterVertically){
      Box(Modifier.weight(1f)){TrackRow(t,selectedTracks,vm,onPlay,onDetails,onAdd)}
      Column {
       IconButton(onClick={vm.moveInPlaylist(selected,t,-1)},modifier=Modifier.size(28.dp)){Icon(Icons.Default.KeyboardArrowUp,"Вверх")}
       IconButton(onClick={vm.moveInPlaylist(selected,t,1)},modifier=Modifier.size(28.dp)){Icon(Icons.Default.KeyboardArrowDown,"Вниз")}
      }
      IconButton(onClick={vm.removeFromPlaylist(selected,t)}){Icon(Icons.Default.RemoveCircleOutline,"Убрать")}
     }
    }
    if(selectedTracks.isEmpty())item{EmptyState("Пока пусто","Найди песню и нажми + рядом с ней")}
   }
  }else{
   Header("Моя музыка","Плейлисты, история, локальные файлы и любимые песни")
   Row(Modifier.horizontalScroll(rememberScrollState()),
     horizontalArrangement=Arrangement.spacedBy(8.dp)){
    listOf("playlists" to "Плейлисты","favorite" to "Любимые","local" to "Офлайн",
      "history" to "История","all" to "Все","artist" to "Артисты","album" to "Альбомы").forEach{(key,label)->
     FilterChip(selected=category==key,onClick={category=key},label={Text(label)})
    }
   }
   if(category=="playlists"){
    Button(onClick=onNew,modifier=Modifier.fillMaxWidth().padding(vertical=8.dp),
      shape=RoundedCornerShape(13.dp)){
     Icon(Icons.Default.Add,null);Spacer(Modifier.width(6.dp));Text("Создать плейлист")
    }
    LazyColumn {
     items(playlists,key={it.id}){p->
      Row(Modifier.fillMaxWidth().padding(bottom=8.dp)
        .background(MaterialTheme.colorScheme.surface,RoundedCornerShape(15.dp))
        .clickable{vm.selectedPlaylistId.value=p.id;onSelected(p)}.padding(12.dp),
        verticalAlignment=Alignment.CenterVertically){
       if(p.coverUri.isNotBlank())AsyncImage(p.coverUri,null,Modifier.size(52.dp),contentScale=ContentScale.Crop)
       else Box(Modifier.size(52.dp).background(CardInk,RoundedCornerShape(13.dp)),contentAlignment=Alignment.Center){
        Icon(Icons.Default.LibraryMusic,null,tint=Purple)
       }
       Spacer(Modifier.width(12.dp))
       Text(p.name,Modifier.weight(1f),fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
       Icon(Icons.Default.ChevronRight,null,tint=Secondary)
      }
     }
     if(playlists.isEmpty())item{EmptyState("Плейлистов нет","Создай список песен, которые хочешь сохранить")}
    }
   }else {
    val contents=when(category){
     "favorite"->favorites
     "local"->local
     "history"->recent
     else->all
    }
    if(category in listOf("artist","album")){
     val groups=if(category=="artist") all.map{it.artist}.filter{it.isNotBlank()}.distinct()
          else all.map{it.album}.filter{it.isNotBlank()}.distinct()
     LazyColumn {
      items(groups){name->
       Surface(color=MaterialTheme.colorScheme.surface,shape=RoundedCornerShape(14.dp),
        modifier=Modifier.fillMaxWidth().padding(bottom=9.dp).clickable{
         search=name;category="all"
        }){
        Row(Modifier.padding(15.dp),verticalAlignment=Alignment.CenterVertically){
         Icon(if(category=="artist")Icons.Default.Person else Icons.Default.Album,null,tint=Purple)
         Spacer(Modifier.width(14.dp));Text(name)
        }
       }
      }
      if(groups.isEmpty())item{EmptyState("Пока пусто","Добавь песни или плейлисты")}
     }
    }else{
     OutlinedTextField(value=search,onValueChange={search=it},
      leadingIcon={Icon(Icons.Default.Search,null)},label={Text("Поиск в медиатеке")},
      modifier=Modifier.fillMaxWidth().padding(vertical=9.dp),singleLine=true)
     val sorted=contents.filter{
      it.title.contains(search,true)||it.artist.contains(search,true)||it.album.contains(search,true)
     }.sortedWith(compareByDescending<SavedTrack>{it.lastPlayed}.thenBy{it.title})
     LazyColumn {
      items(sorted,key={it.id}){track->
       TrackRow(track,sorted,vm,onPlay,onDetails,onAdd)
      }
      if(sorted.isEmpty())item{EmptyState("Песен нет","Выбери аудиофайлы через настройки")}
     }
    }
   }
  }
 }
 if(rename!=null){
  var value by remember(rename){mutableStateOf(rename!!.name)}
  AlertDialog(onDismissRequest={rename=null},title={Text("Название плейлиста")},
   text={OutlinedTextField(value=value,onValueChange={value=it.take(64)})},
   confirmButton={TextButton(onClick={vm.renamePlaylist(rename!!,value);rename=null}){Text("Сохранить")}},
   dismissButton={TextButton(onClick={rename=null}){Text("Отмена")}})
 }
 if(delete!=null){
  AlertDialog(onDismissRequest={delete=null},title={Text("Удалить плейлист?")},
   text={Text("Треки не будут удалены с телефона.")},
   confirmButton={TextButton(onClick={vm.deletePlaylist(delete!!);vm.selectedPlaylistId.value="";delete=null}){Text("Удалить")}},
   dismissButton={TextButton(onClick={delete=null}){Text("Отмена")}})
 }
}
@Composable
fun SettingsScreen(activity:MainActivity,vm:LumaViewModel,settings:LumaSettings,onTimer:()->Unit){
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=17.dp)){
  Header("Настройки","Luma Music • Kotlin / Media3")
  SettingCard("Аккаунт"){
   Text("Сейчас используется локальный профиль без облачной синхронизации. Для входа нужен отдельный безопасный сервер авторизации.",
    color=Secondary,fontSize=12.sp)
  }
  SettingCard("Тема"){
   Row(verticalAlignment=Alignment.CenterVertically){
    Text("Светлая тема",Modifier.weight(1f))
    Switch(checked=settings.light,onCheckedChange=vm::setLight)
   }
  }
  SettingCard("Язык интерфейса"){
   Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(7.dp)){
    listOf("ru" to "Русский","az" to "Azərbaycanca","en" to "English","tr" to "Türkçe").forEach{(code,name)->
     FilterChip(selected=settings.language==code,onClick={vm.setLanguage(code)},label={Text(name,fontSize=11.sp)})
    }
   }
   Text("Переведены основные элементы навигации. Полная локализация остальных экранов ещё продолжается.",
     color=Secondary,fontSize=11.sp)
  }
  SettingCard("Добавить музыку с устройства"){
   Text("MP3, FLAC, WAV, AAC, M4A, OGG (если формат поддерживается системой Android).",
     color=Secondary,fontSize=12.sp)
   Spacer(Modifier.height(10.dp))
   Button(onClick=activity::pickAudio,modifier=Modifier.fillMaxWidth()){
    Icon(Icons.Default.FolderOpen,null);Spacer(Modifier.width(7.dp));Text("Выбрать аудиофайлы")
   }
  }
  SettingCard("Импортировать музыку"){
   Text("Перенос названий и исполнителей из CSV, TXT и JSON. Защищённые аудиозаписи и подписки не копируются.",
    color=Secondary,fontSize=12.sp)
   listOf("Spotify","Яндекс Музыка","Apple Music").forEach {provider->
    OutlinedButton(onClick={activity.pickPlaylistExport(provider)},modifier=Modifier.fillMaxWidth().padding(top=5.dp)){
     Text("Импортировать из "+provider)
    }
   }
   Text("Прямые подключения OAuth требуют регистраций приложений и разрешений платформ.",
    color=Secondary,fontSize=11.sp)
  }
  SettingCard("Воспроизведение"){
   Row(verticalAlignment=Alignment.CenterVertically){
    Text("Случайный порядок",Modifier.weight(1f))
    Switch(checked=settings.shuffle,onCheckedChange=vm::setShuffle)
   }
   Text("Повтор",fontSize=13.sp)
   Row(horizontalArrangement=Arrangement.spacedBy(7.dp)){
    listOf("off" to "Выкл.","one" to "Трек","all" to "Все").forEach{(code,name)->
     FilterChip(selected=settings.repeat==code,onClick={vm.setRepeat(code)},label={Text(name)})
    }
   }
   OutlinedButton(onClick=onTimer,modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.Timer,null);Spacer(Modifier.width(8.dp));Text("Таймер сна")}
   OutlinedButton(onClick={
    try{activity.startActivity(Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL))}
    catch(_:Exception){activity.toast("Системный эквалайзер на устройстве недоступен")}
   },modifier=Modifier.fillMaxWidth()){
    Icon(Icons.Default.Equalizer,null);Spacer(Modifier.width(8.dp));Text("Системный эквалайзер")
   }
  }
  SettingCard("Кэш и приватность"){
   OutlinedButton(onClick={
    activity.imageLoader.memoryCache?.clear()
    activity.imageLoader.diskCache?.clear()
    activity.toast("Кэш изображений очищен")
   },modifier=Modifier.fillMaxWidth()){Text("Очистить кэш обложек")}
   Text("Медиатека и история хранятся локально в Room. Данные не отправляются на отдельный сервер Luma.",
    fontSize=11.sp,color=Secondary)
  }
  SettingCard("Качество звука"){
   Text("Локальные файлы воспроизводятся без перекодирования. Качество онлайн-потока определяется законным источником. Переключатель не может повысить качество исходного файла.",
    fontSize=12.sp,color=Secondary)
  }
  SettingCard("О приложении"){
   Text("Luma Music 4.0 Native Alpha",fontWeight=FontWeight.Bold)
   Text("Kotlin • Jetpack Compose • Media3 • Room • DataStore • Retrofit",fontSize=11.sp,color=Secondary)
   Text("Интеграции платных каталогов требуют официальных договоров и доступа к API.",fontSize=11.sp,color=Secondary)
  }
  Spacer(Modifier.height(30.dp))
 }
}
@Composable
private fun SettingCard(title:String,content:@Composable ColumnScope.()->Unit){
 Column(Modifier.fillMaxWidth().padding(bottom=13.dp)
   .background(MaterialTheme.colorScheme.surface,RoundedCornerShape(17.dp))
   .padding(16.dp)){
   Text(title,fontWeight=FontWeight.Bold,fontSize=16.sp)
   Spacer(Modifier.height(10.dp))
   content()
 }
}
@Composable
fun LargePlayer(activity:MainActivity,settings:LumaSettings,onAdd:(SavedTrack)->Unit,onFavorite:(SavedTrack)->Unit){
 val track=activity.currentTrack?:return
 val pulse by animateFloatAsState(if(activity.playing)1.02f else 0.97f,label="album pulse")
 Column(Modifier.fillMaxSize()
   .background(Brush.verticalGradient(listOf(Color(0xFF442459),Color(0xFF190F2D),Color(0xFF0C0915))))
   .padding(22.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.SpaceBetween){
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
   IconButton(onClick={activity.playerOpen=false}){Icon(Icons.Default.KeyboardArrowDown,"Закрыть",Modifier.size(33.dp))}
   Text("СЕЙЧАС ИГРАЕТ",fontSize=12.sp,fontWeight=FontWeight.Bold,letterSpacing=2.sp)
   IconButton(onClick={onAdd(track)}){Icon(Icons.Default.PlaylistAdd,"В плейлист")}
  }
  if(track.artwork.isNotBlank()){
   AsyncImage(track.artwork,"Обложка",contentScale=ContentScale.Crop,
    modifier=Modifier.fillMaxWidth(0.9f).aspectRatio(1f).scale(pulse)
      .background(CardInk,RoundedCornerShape(24.dp)))
  }else{
   Box(Modifier.fillMaxWidth(0.9f).aspectRatio(1f).scale(pulse)
     .background(Brush.linearGradient(listOf(Color(0xFF744BB2),AccentPink)),RoundedCornerShape(27.dp)),
     contentAlignment=Alignment.Center){
    Icon(Icons.Default.MusicNote,null,Modifier.size(130.dp),tint=Color.White)
   }
  }
  Column(Modifier.fillMaxWidth()){
   Row(verticalAlignment=Alignment.CenterVertically){
    Column(Modifier.weight(1f)){
     Text(track.title,fontSize=24.sp,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
     Text(track.artist,fontSize=14.sp,color=Secondary,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
    IconButton(onClick={onFavorite(track)}){Icon(Icons.Default.FavoriteBorder,"Лайк",tint=AccentPink)}
   }
   Spacer(Modifier.height(14.dp))
   Slider(value=if(activity.duration>0)(activity.position.toFloat()/activity.duration).coerceIn(0f,1f)else 0f,
    onValueChange={activity.seekTo((it*activity.duration).toLong())})
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
    Text(mins(activity.position),fontSize=11.sp,color=Secondary)
    Text(mins(activity.duration),fontSize=11.sp,color=Secondary)
   }
  }
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically){
   IconButton(onClick={activity.vm.setShuffle(!settings.shuffle)}){
    Icon(Icons.Default.Shuffle,"Случайно",tint=if(settings.shuffle)Purple else Secondary)
   }
   IconButton(onClick=activity::previous){Icon(Icons.Default.SkipPrevious,"Назад",Modifier.size(40.dp))}
   FilledIconButton(onClick=activity::pauseOrPlay,modifier=Modifier.size(75.dp)){
    Icon(if(activity.playing)Icons.Default.Pause else Icons.Default.PlayArrow,"Пауза",Modifier.size(36.dp))
   }
   IconButton(onClick=activity::next){Icon(Icons.Default.SkipNext,"Далее",Modifier.size(40.dp))}
   IconButton(onClick={
     val next=when(settings.repeat){"off"->"all";"all"->"one";else->"off"}
     activity.vm.setRepeat(next)
   }){
    Icon(if(settings.repeat=="one")Icons.Default.RepeatOne else Icons.Default.Repeat,
     "Повтор",tint=if(settings.repeat!="off")Purple else Secondary)
   }
  }
  var volume by remember { mutableFloatStateOf(0.5f) }
  Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
   Icon(Icons.Default.VolumeDown,null,tint=Secondary)
   Slider(value=volume,onValueChange={volume=it;activity.volume(it)},modifier=Modifier.weight(1f))
   Icon(Icons.Default.VolumeUp,null,tint=Secondary)
  }
  if(track.source=="Device"){
   Text("Локальный файл",color=Secondary,fontSize=10.sp)
  }else{
   Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
    TextButton(onClick={activity.openOfficial(track)},modifier=Modifier.weight(1f)){
     Text("Автор и оригинал ↗",fontSize=11.sp,maxLines=1)
    }
    if(track.license.isNotBlank())TextButton(onClick={activity.openUrl(track.license)},modifier=Modifier.weight(1f)){
     Text("Лицензия ↗",fontSize=11.sp,maxLines=1)
    }
   }
  }
 }
}
