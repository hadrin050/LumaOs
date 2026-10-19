'use strict';
const A=window.Android||null;
const $=id=>document.getElementById(id);
function read(k,d){try{return JSON.parse(localStorage.getItem('luma2_'+k))||d}catch(_){return d}}
const S={tab:'home',results:[],local:read('local',[]),liked:read('liked',[]),playlists:read('playlists',[]),selected:null,current:null,queue:[],index:0,playing:false,state:'idle',ended:false,chosen:null};
let rows=[],tmt=0;
function save(){localStorage.setItem('luma2_local',JSON.stringify(S.local));localStorage.setItem('luma2_liked',JSON.stringify(S.liked));localStorage.setItem('luma2_playlists',JSON.stringify(S.playlists))}
function esc(v){return String(v==null?'':v).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]))}
function id(t){return String(t.id||t.url||t.name+'|'+t.artist)}
function liked(t){return S.liked.some(x=>id(x)===id(t))}
function toast(v){$('toast').textContent=v;$('toast').style.display='block';clearTimeout(tmt);tmt=setTimeout(()=>$('toast').style.display='none',3000)}
function pic(t,klass){
 if(t.cover&&/^https:\/\//.test(t.cover))return '<div class="'+klass+'"><img alt="" src="'+esc(t.cover)+'" loading="lazy"></div>';
 return '<div class="'+klass+'">♫</div>';
}
function empty(sym,title,sub){return '<div class="empty"><span class="emoji">'+sym+'</span><strong>'+esc(title)+'</strong>'+esc(sub)+'</div>'}
function setTab(tab){
 S.tab=tab;
 $('homeHero').style.display=tab==='home'?'block':'none';
 $('searchArea').style.display=tab==='search'?'flex':'none';
 document.querySelectorAll('.nav button').forEach(b=>b.classList.toggle('active',b.dataset.tab===tab));
 const h={home:['СЛУШАЙ СВОЁ','Музыка без границ'],search:['МИР МУЗЫКИ','Найди любимую песню'],charts:['ТОПЫ МУЗЫКАЛЬНЫХ СЕРВИСОВ','Музыкальные чарты'],playlists:['МОЯ КОЛЛЕКЦИЯ','Твои плейлисты'],settings:['СДЕЛАЙ ПО-СВОЕМУ','Настройки'],local:['БЕЗ ИНТЕРНЕТА','Музыка на телефоне'],favorites:['ВСЁ ЛЮБИМОЕ','Избранное'],playlistDetail:['СОБРАНО ТОБОЙ',S.selected?S.selected.name:'Плейлист']}[tab];
 $('eyebrow').textContent=h[0];$('headline').textContent=h[1];
 render();

}
function loadSongs(term){
 if(!A){toast('Поиск музыки доступен в APK');return}
 $('list').innerHTML=empty('♫','Ищем по странам…','Азербайджан, Россия, Испания, Турция, США и Великобритания');
 A.search(term||'');
}
function searchTracks(){const q=$('q').value.trim();if(q.length<2){toast('Введи минимум 2 символа');return}loadSongs(q)}
$('q').addEventListener('keydown',e=>{if(e.key==='Enter'){searchTracks();e.target.blur()}});
function listTracks(items){
 rows=items.slice();
 if(!items.length)return empty('♫','Пусто','Здесь появятся песни');
 return '<div class="rows">'+items.map((t,i)=>{
   const imported=t.type==='imported';
   return '<div class="track">'+pic(t,'cover')+'<div class="trackName" onclick="chooseTrack('+i+')"><strong>'+
     esc(t.name)+'</strong><small>'+esc(t.artist)+(imported?' · Нажми, чтобы найти':'')+'</small></div>'+
     (imported?'<button class="iconbtn" onclick="chooseTrack('+i+')">⌕</button>':
      '<button class="iconbtn '+(liked(t)?'liked':'')+'" onclick="toggleLike('+i+')">'+(liked(t)?'♥':'♡')+'</button>')+
     '<button class="iconbtn addbtn" onclick="pickPlaylist('+i+')">＋</button></div>';
 }).join('')+'</div>';
}
function render(){
 let heading='',count='',html='';const t=S.tab;
 if(t==='home'||t==='search'){
   heading=t==='home'?'Музыка разных стран':'Результаты поиска';
   count=S.results.length?S.results.length+' песен':'';
   const discover='<div class="countryChips">'+
   [['🇦🇿','Röya'],['🇷🇺','Miyagi'],['🇪🇸','Shakira'],['🇺🇸','Taylor Swift'],['🇹🇷','Tarkan']].map(x=>'<button class="pill" onclick=\'quickSearch('+JSON.stringify(x[1])+')\'>'+x[0]+' '+esc(x[1])+'</button>').join('')+
   '</div>';
   html=(t==='home'?'<p class="caption">Поиск популярных и региональных песен в международных каталогах. Для прослушивания полной песни переходи в лицензированный сервис.</p>'+discover:'')+
   (S.results.length?listTracks(S.results):empty('⌕','Введи название песни или исполнителя','Поиск доступен на русском, английском, азербайджанском, испанском и других языках'));
 }else if(t==='charts'){
   heading='Официальные чарты';rows=[];count='';
   html='<div class="card"><h3 class="cardTitle">🟢 Spotify · Top 50 Global</h3>'+
   '<p class="cardSub">Официальный плейлист Spotify. Список обновляется самим Spotify. Встроенный плеер может требовать вход.</p>'+
   '<div class="chartFrame"><iframe title="Spotify Top 50 Global" src="https://open.spotify.com/embed/playlist/37i9dQZEVXbMDoHDwVN2tF" allow="autoplay; encrypted-media; fullscreen; picture-in-picture" loading="lazy"></iframe></div>'+
   '<button class="primaryWide" onclick="openUrl(\'https://open.spotify.com/playlist/37i9dQZEVXbMDoHDwVN2tF\')">Открыть чарт Spotify ↗</button></div>'+
   '<div class="card"><h3 class="cardTitle">🔴 Чарт Яндекс Музыки</h3>'+
   '<p class="cardSub">Официальный чарт Яндекса. Открывается в Яндекс Музыке или браузере. Список может быть недоступен без входа или вне поддерживаемого региона.</p>'+
   '<button class="primaryWide" onclick="openUrl(\'https://music.yandex.ru/chart\')">Смотреть чарт Яндекс Музыки ↗</button></div>'+
   '<p class="caption">Рейтинги берутся из официальных страниц сервисов, а не из придуманного топа. Само приложение не копирует защищённое аудио.</p>';
 }else if(t==='local'){
   heading='Офлайн-треки';count=S.local.length+' шт.';
   html='<button class="pill" onclick="setTab(\'settings\')" style="margin-bottom:14px">← Настройки</button>'+listTracks(S.local);
 }else if(t==='favorites'){
   heading='Понравившиеся';count=S.liked.length+' шт.';
   html='<button class="pill" onclick="setTab(\'playlists\')" style="margin-bottom:14px">← Плейлисты</button>'+listTracks(S.liked);
 }else if(t==='playlists'){
   heading='Мои плейлисты';count=S.playlists.length+' шт.';rows=[];
   html='<button class="primaryWide" onclick="newPlaylist()">＋ Создать плейлист</button><div style="height:15px"></div>';
   html+=S.playlists.length?S.playlists.map((p,i)=>
     '<div class="playlistCard" onclick="openPlaylist('+i+')"><div class="playlistCover">♫</div><div class="playlistInfo"><strong>'+esc(p.name)+'</strong><small>'+p.items.length+' треков'+(p.origin?' · '+esc(p.origin):'')+'</small></div><span>›</span></div>'
   ).join(''):empty('▤','Пока нет плейлистов','Создай первый и добавь в него музыку');
   html+='<button class="settingBtn" onclick="setTab(\'favorites\')"><span>♥</span><div style="flex:1"><strong>Избранное</strong><small>'+S.liked.length+' треков</small></div><i>›</i></button>';
 }else if(t==='playlistDetail'){
   const p=S.selected;if(!p)return setTab('playlists');
   heading=p.name;count=p.items.length+' треков';
   html='<div style="display:flex;gap:9px;margin-bottom:12px"><button class="pill" onclick="setTab(\'playlists\')">← Назад</button><button class="pill" onclick="renamePlaylist()">Название</button><button class="pill" onclick="removePlaylist()">Удалить</button></div>'+
       listTracks(p.items);
   if(p.items.length)html+='<button class="settingBtn" onclick="removeSongs()"><span>−</span><div style="flex:1"><strong>Убрать песню</strong></div><i>›</i></button>';
 }else if(t==='settings'){
   rows=[];heading='Библиотека и импорт';
   html='<div class="card"><h3 class="cardTitle">Музыка на телефоне</h3><p class="cardSub">Добавь MP3, M4A или другие аудиофайлы, чтобы слушать без интернета.</p>'+
   '<button class="settingBtn" onclick="addFiles()"><span>＋</span><div style="flex:1"><strong>Добавить музыку с телефона</strong><small>Выбрать аудиофайлы</small></div><i>›</i></button>'+
   '<button class="settingBtn" onclick="setTab(\'local\')"><span>▦</span><div style="flex:1"><strong>Офлайн-библиотека</strong><small>'+S.local.length+' треков</small></div><i>›</i></button></div>'+
   '<div class="card"><h3 class="cardTitle">Импорт плейлистов</h3><p class="cardSub">Выбери экспортированный CSV, TXT или JSON со списком песен. Прямой вход в аккаунты пока не поддерживается.</p>'+
   [['Spotify','🟢'],['Яндекс Музыка','🔴'],['Apple Music','🍎']].map(x=>
    '<button class="settingBtn" onclick="importFrom(\''+x[0]+'\')"><span>'+x[1]+'</span><div style="flex:1"><strong>Импорт из '+x[0]+'</strong><small>Выбрать CSV / TXT / JSON</small></div><i>›</i></button>'
   ).join('')+
   '<div class="sourceBox"><small>Импортирует названия песен и исполнителей, но не копирует музыку из сервисов. Нажми на трек, чтобы найти его в международных каталогах.</small></div></div>'+
   '<div class="card"><h3 class="cardTitle">Онлайн-каталог</h3><p class="cardSub">Глобальный поиск музыки и переход в официальные сервисы. Собственные аудиофайлы играют офлайн. Радио отключено.</p>'+
   '<button class="settingBtn" onclick="openUrl(\'https://open.spotify.com\')"><span>♫</span><div style="flex:1"><strong>Spotify</strong><small>Официальный сервис музыки</small></div><i>↗</i></button></div>';
 }
 $('listTitle').textContent=heading;$('count').textContent=count;$('list').innerHTML=html;
}
function quickSearch(query){setTab('search');$('q').value=query;loadSongs(query)}
function chooseTrack(i){
 const t=rows[i];if(!t)return;
 if(t.type==='imported'){
   quickSearch((t.artist?t.artist+' ':'')+t.name);return;
 }
 if(t.type==='catalog'||!t.url){openCatalogSong(t);return}
 S.queue=rows.filter(x=>x.url&&x.type==='local');
 S.index=Math.max(0,S.queue.findIndex(x=>id(x)===id(t)));
 playItem(t);
}
function openCatalogSong(t){
 const query=encodeURIComponent((t.artist?t.artist+' ':'')+t.name);
 const spotify='https://open.spotify.com/search/'+query;
 const yandex='https://music.yandex.ru/search?text='+query;
 let body='<p class="cardSub"><strong>'+esc(t.name)+'</strong> · '+esc(t.artist)+'</p>';
 body+='<p class="caption">Это результат поиска по каталогу, не загруженный аудиофайл. Для полного прослушивания открой музыкальный сервис.</p>';
 if(t.external&&/^https:\/\//.test(t.external)){
  body+='<button class="sheetOption" onclick=&#39;openUrl('+JSON.stringify(t.external)+');closeSheet()&#39;>🍎 Открыть в Apple Music ↗</button>';
 }
 body+='<button class="sheetOption" onclick=&#39;openUrl('+JSON.stringify(spotify)+');closeSheet()&#39;>🟢 Найти в Spotify ↗</button>';
 body+='<button class="sheetOption" onclick=&#39;openUrl('+JSON.stringify(yandex)+');closeSheet()&#39;>🔴 Найти в Яндекс Музыке ↗</button>';
 sheet('Где послушать',body);
}
function playItem(t){
 S.current=t;S.ended=false;S.playing=false;S.state='loading';
 if(A)A.play(JSON.stringify(t));else toast('Плеер доступен в APK');
 paint();
}
function paint(){
 const t=S.current;if(!t)return;
 $('mini').classList.add('show');
 $('miniName').textContent=$('playerName').textContent=t.name||'Трек';
 $('miniArtist').textContent=$('playerArtist').textContent=t.artist||'Исполнитель';
 $('miniCover').innerHTML=t.cover&&/^https:\/\//.test(t.cover)?'<img src="'+esc(t.cover)+'" alt="">':'♫';
 $('playerCover').innerHTML=t.cover&&/^https:\/\//.test(t.cover)?'<img src="'+esc(t.cover)+'" alt="">':'♫';
 $('miniToggle').textContent=$('bigToggle').textContent=S.playing?'⏸':'▶';
 $('playerSource').textContent=t.type==='local'?'Музыка с телефона · офлайн':'Музыкальный каталог · открой сервис';
}
function togglePlay(){if(A&&S.current)A.toggle()}
function nextTrack(){if(S.queue.length<2)return;S.index=(S.index+1)%S.queue.length;playItem(S.queue[S.index])}
function prevTrack(){if(S.queue.length<2)return;S.index=(S.index-1+S.queue.length)%S.queue.length;playItem(S.queue[S.index])}
function openPlayer(){if(S.current)$('player').classList.add('open')}
function closePlayer(){$('player').classList.remove('open')}
function clock(ms){const s=Math.max(0,Math.floor(ms/1000));return Math.floor(s/60)+':'+String(s%60).padStart(2,'0')}
$('seek').addEventListener('change',e=>{if(A&&S.current)try{const p=JSON.parse(A.state());if(p.duration>0)A.seek(Math.round(p.duration*e.target.value/1000))}catch(_){}});
setInterval(()=>{
 if(!A||!S.current)return;
 try{
  const st=JSON.parse(A.state());S.playing=st.state==='playing';paint();
  $('seek').disabled=!(st.duration>0);
  $('seek').value=st.duration>0?Math.round(st.position*1000/st.duration):0;
  $('elapsed').textContent=clock(st.position);$('total').textContent=clock(st.duration);
  if(st.state==='error'&&S.state!=='error')toast('Не удалось воспроизвести файл');
  if(st.state==='ended'&&!S.ended){S.ended=true;nextTrack()}
  S.state=st.state;
 }catch(_){}
},850);
function toggleLike(i){
 const t=rows[i];if(!t)return;
 S.liked=liked(t)?S.liked.filter(x=>id(x)!==id(t)):[t,...S.liked];
 save();render();
}
function sheet(title,body){$('sheetTitle').textContent=title;$('sheetBody').innerHTML=body;$('sheet').classList.add('show')}
function closeSheet(){$('sheet').classList.remove('show')}
function newPlaylist(){sheet('Новый плейлист','<div class="sheetOption"><input id="newName" maxlength="65" placeholder="Название плейлиста"></div><button class="primaryWide" onclick="createPlaylist()">Создать</button>')}
function createPlaylist(){
 const name=($('newName').value||'').trim();if(!name){toast('Напиши название');return}
 S.playlists.unshift({id:String(Date.now())+Math.random(),name,items:[]});save();closeSheet();setTab('playlists');
}
function openPlaylist(i){S.selected=S.playlists[i];setTab('playlistDetail')}
function renamePlaylist(){if(!S.selected)return;sheet('Название плейлиста','<div class="sheetOption"><input id="newName" maxlength="65" value="'+esc(S.selected.name)+'"></div><button class="primaryWide" onclick="applyRename()">Сохранить</button>')}
function applyRename(){const v=$('newName').value.trim();if(!v)return;S.selected.name=v;save();closeSheet();setTab('playlistDetail')}
function removePlaylist(){sheet('Удалить плейлист?','<p class="cardSub">Исходные аудиофайлы не удаляются.</p><button class="primaryWide" onclick="confirmRemove()">Удалить плейлист</button>')}
function confirmRemove(){S.playlists=S.playlists.filter(x=>x.id!==S.selected.id);S.selected=null;save();closeSheet();setTab('playlists')}
function pickPlaylist(i){S.chosen=rows[i];playlistSheet()}
function addCurrentToPlaylist(){if(!S.current)return;S.chosen=S.current;playlistSheet()}
function playlistSheet(){
 sheet('В какой плейлист?', '<button class="sheetOption" onclick="newPlaylist()">＋ Создать новый</button>'+
 S.playlists.map((p,i)=>'<button class="sheetOption" onclick="appendSong('+i+')">▤ '+esc(p.name)+' ('+p.items.length+')</button>').join(''));
}
function appendSong(i){
 const p=S.playlists[i],t=S.chosen;if(!p||!t)return;
 if(p.items.some(x=>id(x)===id(t))){closeSheet();toast('Песня уже в плейлисте');return}
 p.items.push(t);save();closeSheet();toast('Добавлено в '+p.name);render();
}
function removeSongs(){sheet('Убрать песню',S.selected.items.map((t,i)=>'<button class="sheetOption" onclick="deleteSong('+i+')">− '+esc(t.name)+'</button>').join(''))}
function deleteSong(i){S.selected.items.splice(i,1);save();closeSheet();render()}
function addFiles(){if(A)A.pickAudio();else toast('Нужен APK')}
function importFrom(source){if(A)A.importPlaylist(source);else toast('Нужен APK')}
function openUrl(url){if(A)A.openExternal(url)}
window.onTracks=tracks=>{S.results=tracks.filter(t=>t.name);if(['home','search'].includes(S.tab))render()};
window.onAudio=tracks=>{
 const d=new Map(S.local.map(t=>[id(t),t]));tracks.forEach(t=>d.set(id(t),t));S.local=[...d.values()];
 save();toast('Добавлено: '+tracks.length);setTab('local');
};
window.onError=message=>{toast(message);if(['home','search'].includes(S.tab))render()};
function csvRows(text){
 let all=[],row=[],v='',quote=false;
 for(let i=0;i<text.length;i++){const c=text[i];
  if(c==='"'){if(quote&&text[i+1]==='"'){v+='"';i++}else quote=!quote}
  else if(c===','&&!quote){row.push(v.trim());v=''}
  else if((c==='\n'||c==='\r')&&!quote){if(c==='\r'&&text[i+1]==='\n')i++;row.push(v.trim());v='';if(row.some(Boolean))all.push(row);row=[]}
  else v+=c;
 }
 row.push(v.trim());if(row.some(Boolean))all.push(row);return all;
}
function parseImport(text){
 const all=[],seen=new Set();
 function add(name,artist){name=String(name||'').trim().slice(0,140);artist=String(artist||'').trim().slice(0,140);if(!name)return;
  const k=(name+'|'+artist).toLowerCase();if(seen.has(k))return;seen.add(k);
  all.push({id:'import:'+k,name,artist:artist||'Неизвестный исполнитель',type:'imported',origin:'Импорт',url:''});
 }
 function object(v){
  if(!v||typeof v!=='object')return;
  if(Array.isArray(v)){v.forEach(object);return}
  if(v.items){object(v.items);return}if(v.tracks){object(v.tracks);return}
  const o=(v.track&&typeof v.track==='object')?v.track:v;
  const name=o.name||o.title||o.trackName||o['Track Name']||o.track_name;
  let artist=o.artist||o.artistName||o.artist_name||o['Artist Name(s)']||o.artists||'';
  if(Array.isArray(artist))artist=artist.map(x=>typeof x==='string'?x:x.name).filter(Boolean).join(', ');
  if(name)add(name,artist);
 }
 const t=text.replace(/^\uFEFF/,'').trim();
 if(t.startsWith('{')||t.startsWith('[')){try{object(JSON.parse(t));return all}catch(_){}}
 if(t.includes(',')&&!t.startsWith('#EXTM3U')){
  const rs=csvRows(t);const head=(rs[0]||[]).map(x=>x.toLowerCase().replace(/[\s_()\-]/g,''));
  const n=head.findIndex(x=>['trackname','song','name','title','track'].includes(x));
  const a=head.findIndex(x=>['artist','artistname','artistnames','artists','performer'].includes(x));
  if(n>=0){rs.slice(1).forEach(r=>add(r[n],a>=0?r[a]:''));return all}
  if(rs.length&&rs[0].length>=2){rs.forEach(r=>add(r[0],r[1]));return all}
 }
 t.split(/\r?\n/).forEach(line=>{
  line=line.trim();if(!line||line.startsWith('#')||/^https?:\/\//i.test(line))return;
  const separator=line.includes(' - ')?' - ':line.includes(' — ')?' — ':null;
  if(separator){const split=line.split(separator);add(split.slice(1).join(separator),split[0]);}
  else add(line,'');
 });
 return all;
}
window.onPlaylistImport=obj=>{
 const tracks=parseImport(obj.text).slice(0,500);
 if(!tracks.length){toast('Не найдены названия песен. Нужен CSV, TXT или JSON.');return}
 const p={id:String(Date.now())+Math.random(),name:obj.source+' — импорт',origin:obj.source,items:tracks};
 S.playlists.unshift(p);save();S.selected=p;setTab('playlistDetail');toast('Импортировано: '+tracks.length+' треков');
};
function goBack(){
 if($('sheet').classList.contains('show'))closeSheet();
 else if($('player').classList.contains('open'))closePlayer();
 else if(['favorites','playlistDetail'].includes(S.tab))setTab('playlists');
 else if(S.tab==='local')setTab('settings');
 else setTab('home');
}
setTab('home');