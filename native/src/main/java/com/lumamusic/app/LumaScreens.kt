package com.lumamusic.app

import android.content.Intent
import android.media.audiofx.AudioEffect
import android.webkit.WebView
import android.graphics.Color as AndroidColor
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(vm:LumaViewModel,activity:MainActivity,library:List<SavedTrack>,
 favorites:List<SavedTrack>,recent:List<SavedTrack>,openMusic:List<SavedTrack>,busy:Boolean,
 onPlay:(SavedTrack,List<SavedTrack>)->Unit,onDetails:(SavedTrack)->Unit,
 onAdd:(SavedTrack)->Unit,onNav:(String)->Unit,onWave:()->Unit){
 LaunchedEffect(Unit) {vm.ensureOpenMusic()}
 val recommended=remember(library,recent,openMusic) {
  vm.recommendations(library+openMusic,recent)
 }
 val groups=remember(library){library.map{it.genre}.filter{it.isNotBlank()}.distinct().take(7)}
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)){
  Text("ТВОЯ МУЗЫКА",color=Purple,fontSize=11.sp,letterSpacing=2.sp,fontWeight=FontWeight.Bold)
  Spacer(Modifier.height(7.dp))
  Text("Найди своё звучание",fontSize=28.sp,fontWeight=FontWeight.Black)
  Spacer(Modifier.height(15.dp))
  Box(Modifier.fillMaxWidth().height(178.dp)
    .background(Brush.linearGradient(listOf(Color(0xFF6F38AF),Color(0xFFCC57AE))),RoundedCornerShape(24.dp))
    .clickable {onNav("search")}.padding(20.dp)){
    Column(Modifier.align(Alignment.CenterStart)){
     Text("LUMA DISCOVER",fontWeight=FontWeight.SemiBold,fontSize=11.sp,letterSpacing=2.sp)
     Spacer(Modifier.height(9.dp))
     Text("Твоя следующая\nлюбимая песня",fontSize=24.sp,fontWeight=FontWeight.Black,lineHeight=27.sp)
     Spacer(Modifier.height(8.dp))
     Text("Искать по всему миру  →",fontSize=12.sp)
    }
    Icon(Icons.Default.MusicNote,null,Modifier.size(95.dp).align(Alignment.BottomEnd),tint=Color(0x55FFFFFF))
  }
  Spacer(Modifier.height(15.dp))
  Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
   Button(onClick=onWave,modifier=Modifier.weight(1f),shape=RoundedCornerShape(14.dp)){
    Icon(Icons.Default.AutoAwesome,null,Modifier.size(18.dp));Spacer(Modifier.width(5.dp))
    Text("Моя волна")
   }
   OutlinedButton(onClick={onNav("charts")},modifier=Modifier.weight(1f),shape=RoundedCornerShape(14.dp)){
    Icon(Icons.Default.BarChart,null,Modifier.size(18.dp));Spacer(Modifier.width(4.dp))
    Text("Чарты")
   }
  }
  SongSection("Недавно прослушано",recent,vm,onPlay,onDetails,onAdd)
  SongSection("Мой любимый микс",recommended,vm,onPlay,onDetails,onAdd)
  SongSection("Любимые треки",favorites,vm,onPlay,onDetails,onAdd)
  Header("Слушай прямо здесь","Полные настоящие треки • Openverse • Creative Commons")
  Text("Нажми на песню, чтобы слушать её прямо в Luma Music. Треки от независимых исполнителей с разрешённой лицензией.",
       fontSize=12.sp,color=Secondary)
  Spacer(Modifier.height(10.dp))
  OutlinedButton(onClick={vm.findOpenMusic()},shape=RoundedCornerShape(12.dp)){
    Icon(Icons.Default.CloudDownload,null,Modifier.size(18.dp))
    Spacer(Modifier.width(7.dp));Text("Обновить песни")
  }
  if(busy)LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical=12.dp))
  SongSection("Слушать сейчас ▶",openMusic,vm,onPlay,onDetails,onAdd)
  Header("Популярные страны","Топ-50 по официальным источникам")
  val locations=listOf("🇦🇿 Азербайджан","🇷🇺 Россия","🇹🇷 Турция","🇺🇸 США","🇪🇸 Испания")
  locations.chunked(2).forEach { pair->
   Row(horizontalArrangement=Arrangement.spacedBy(8.dp),modifier=Modifier.fillMaxWidth()){
     pair.forEach {name->
      AssistChip(onClick={onNav("charts")},label={Text(name,fontSize=11.sp)},modifier=Modifier.weight(1f))
     }
   }
  }
  if(groups.isNotEmpty()){
   Header("Твои жанры")
   Text(groups.joinToString("  •  "),fontSize=12.sp,color=Secondary)
  }
  if(recent.isEmpty()&&openMusic.isEmpty()&&library.isEmpty())
   EmptyState("Пока не было прослушиваний","Найди песню с открытой лицензией выше или добавь аудиофайлы.")
  Spacer(Modifier.height(18.dp))
 }
}
@Composable
fun SearchScreen(vm:LumaViewModel,activity:MainActivity,library:List<SavedTrack>,
 onPlay:(SavedTrack,List<SavedTrack>)->Unit,onDetails:(SavedTrack)->Unit,onAdd:(SavedTrack)->Unit){
 val found by vm.results.collectAsStateWithLifecycle()
 val free by vm.openTracks.collectAsStateWithLifecycle()
 val busy by vm.busy.collectAsStateWithLifecycle()
 var query by remember { mutableStateOf("") }
 var filter by remember { mutableStateOf("playable") }
 LaunchedEffect(query,filter){
  delay(650)
  if(filter=="all"&&query.length>=2)vm.search(query)
  if(filter=="playable"&&query.length>=2)vm.findOpenMusic(query)
  if(filter=="playable"&&query.isBlank())vm.ensureOpenMusic()
 }
 val filtered=remember(found,free,filter,library,query){
  when(filter){
   "local"->library.filter {it.title.contains(query,true)||it.artist.contains(query,true)}
   "playable"->free
   else->found
  }
 }
 Column(Modifier.fillMaxSize().padding(horizontal=17.dp)){
  Header("Поиск музыки","Десять региональных каталогов, кириллица и другие алфавиты")
  OutlinedTextField(value=query,onValueChange={query=it},
    leadingIcon={Icon(Icons.Default.Search,null)},
    placeholder={Text("Песня, исполнитель или альбом")},
    singleLine=true,shape=RoundedCornerShape(18.dp),
    keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),
    keyboardActions=KeyboardActions(onSearch={vm.search(query)}),
    modifier=Modifier.fillMaxWidth())
  Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical=12.dp),
    horizontalArrangement=Arrangement.spacedBy(8.dp)){
   listOf("playable" to "▶ Слушать","local" to "На телефоне","all" to "Каталог").forEach{(k,text)->
    FilterChip(selected=filter==k,onClick={
      filter=k
      if(k=="playable"&&free.isEmpty())vm.findOpenMusic(query)
    },label={Text(text,fontSize=12.sp)})
   }
  }
  when(filter){
   "all"->Text("Здесь только информация о песнях. Для прослушивания — официальные сервисы.",fontSize=11.sp,color=Secondary)
   "playable"->Text("▶ Здесь настоящие полные песни, которые можно слушать прямо в Luma Music.",fontSize=11.sp,color=Purple)
   else->Text("Поиск по сохранённой на устройстве библиотеке.",fontSize=11.sp,color=Secondary)
  }
  if(busy)LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical=8.dp))
  Spacer(Modifier.height(10.dp))
  if(filtered.isEmpty()&&!busy)EmptyState("Нет результатов","Попробуй другое написание, язык или исполнителя.")
  LazyColumn(verticalArrangement=Arrangement.spacedBy(3.dp),contentPadding=PaddingValues(bottom=14.dp)){
   items(filtered,key={it.id}) { t->TrackRow(t,filtered,vm,onPlay,onDetails,onAdd) }
  }
 }
}
@Composable
fun ChartsScreen(activity:MainActivity,vm:LumaViewModel,country:String,
 charts:List<RankedTrack>,busy:Boolean,error:String,
 onDetails:(SavedTrack)->Unit,onAdd:(SavedTrack)->Unit){
 val countries=listOf("az" to "🇦🇿 AZ","ru" to "🇷🇺 RU","tr" to "🇹🇷 TR","us" to "🇺🇸 US","gb" to "🇬🇧 UK","es" to "🇪🇸 ES","fr" to "🇫🇷 FR","jp" to "🇯🇵 JP")
 LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(horizontal=16.dp,vertical=12.dp)){
  item{
   Header("Чарты","Официальные источники, без вымышленных мест")
   Text("Apple Music — Top 50 по странам",fontWeight=FontWeight.SemiBold,fontSize=14.sp)
   Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical=9.dp),
     horizontalArrangement=Arrangement.spacedBy(6.dp)){
    countries.forEach{(code,name)->
     FilterChip(selected=country==code,onClick={vm.charts(code)},label={Text(name,fontSize=11.sp)})
    }
   }
   if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
  }
  if(charts.isEmpty()&&!busy){
   item{EmptyState("Чарт не загружен","Если официальный RSS недоступен, рейтинг не подменяется другим.")}
  }
  items(charts,key={it.rank}){ rank->
   Row(Modifier.fillMaxWidth().padding(bottom=6.dp),verticalAlignment=Alignment.CenterVertically){
    Text(rank.rank.toString().padStart(2,'0'),Modifier.width(35.dp),fontWeight=FontWeight.Bold,color=Purple)
    Box(Modifier.weight(1f)){
     TrackRow(rank.track,charts.map{it.track},vm,{_,_->onDetails(rank.track)},onDetails,onAdd)
    }
   }
  }
  item {
   Spacer(Modifier.height(18.dp))
   Header("Spotify Global Top 50","Официальный публичный плейлист Spotify")
   AndroidView(factory={context->
     WebView(context).apply{
      settings.javaScriptEnabled=true
      setBackgroundColor(AndroidColor.TRANSPARENT)
      loadUrl("https://open.spotify.com/embed/playlist/37i9dQZEVXbMDoHDwVN2tF")
     }
   },modifier=Modifier.fillMaxWidth().height(360.dp))
   OutlinedButton(onClick={activity.openUrl("https://open.spotify.com/playlist/37i9dQZEVXbMDoHDwVN2tF")},modifier=Modifier.fillMaxWidth()){
    Text("Открыть Top 50 Global в Spotify ↗")
   }
   Spacer(Modifier.height(12.dp))
   Header("Яндекс Музыка","Официальный чарт — внешний сервис")
   OutlinedButton(onClick={activity.openUrl("https://music.yandex.ru/chart")},modifier=Modifier.fillMaxWidth()){
    Text("Чарт Яндекс Музыки ↗")
   }
   Text("Рейтинг Spotify для AZ/RU/TR и TikTok не показывается без проверенного официального источника. Изменение позиций появится только при наличии сопоставимых официальных данных за разные дни.",
       color=Secondary,fontSize=11.sp)
   Spacer(Modifier.height(18.dp))
  }
 }
}
