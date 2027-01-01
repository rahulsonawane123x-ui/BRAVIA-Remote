'use strict';
let range='today',editing=false,selected,ordered=[],pictureName='',notices=['wake','locked','timer','limit'];
const links=[['YouTube','https://www.youtube.com/'],['Netflix','https://www.netflix.com/'],['Prime Video','https://www.primevideo.com/'],['JioHotstar','https://www.hotstar.com/in/'],['Sony LIV','https://www.sonyliv.com/'],['Spotify','https://open.spotify.com/']].map(([name,url])=>({name,url,pkg:url}));
const missing=()=>'<p>BRAVIA Link brings TV apps, viewing time and wallpaper controls to your phone. Keep your TV awake and check that both devices are on the same Wi-Fi.</p>'+button('link',hub.waiting?'Check approval':'Connect extras','main');
const when=min=>min>0?(min>=60?Math.floor(min/60)+'h ':'')+(min%60?min%60+'m':''):'Off';
function refreshPage(){
 if(!hub.connected)requested.clear();
 if(screen==='apps')listApps();
 if(screen==='activity')activity();
 if(screen==='settings')settings();
 if(screen==='walls')wallStudio();
}
let iconCache={},requested=new Set();
function appImage(a){
 const bytes=iconCache[a.pkg];
 return bytes?'<img alt="" src="data:image/png;base64,'+bytes+'">':esc((a.name||'TV').slice(0,2).toUpperCase());
}
function fetchIcons(){
 if(!hub.connected||!hub.folders)return;
 const batch=ordered.filter(a=>!requested.has(a.pkg)).slice(0,10).map(a=>a.pkg);
 if(!batch.length)return;
 batch.forEach(pkg=>requested.add(pkg));req('icons',{packages:batch});
}

function listApps(){
 const fav=pref('favorites',[]),order=pref('order',[]);
 const apps=hub.connected?hub.apps:links;
 const rank=a=>order.includes(a.pkg)?order.indexOf(a.pkg):Infinity;
 ordered=[...apps].sort((a,b)=>rank(a)-rank(b)).filter(a=>a.name.toLowerCase().includes($('filter').value.toLowerCase()));
 const row=(a,i)=>`<div class="appLine"><button class="plain" data-action="open-${i}"><span class="box">${appImage(a)}</span><span class="copy"><strong>${esc(a.name)}</strong><small>${hub.locks?.includes(a.pkg)?'Locked':tv.app===a.pkg?'Open on TV':''}</small></span></button>${editing?button('up-'+i,'','plain','angle')+button('down-'+i,'','plain','chevron'):button('options-'+i,'','plain','more')}</div>`;
 const part=flag=>ordered.map((a,i)=>flag===fav.includes(a.pkg)?row(a,i):'').join('');
 const top=editing?'':part(true),all=editing?ordered.map(row).join(''):part(false);
 setHTML('appList',(top?group('Favorites',top):'')+(all?group(hub.connected?'Installed on your TV':'Streaming shortcuts',all):'')+(!ordered.length?'<p class="inset">No matching apps.</p>':'')+(!hub.connected?'<div class="stack inset">'+missing()+'</div>':''));
 $('order').textContent=editing?'Done':'Edit';$('filter').disabled=editing;fetchIcons()
}
function setHTML(id,html){const el=$(id);if(el._html!==html){el._html=html;el.innerHTML=html;
 for(const b of el.querySelectorAll('button[data-action]'))if(!b.textContent)b.setAttribute('aria-label',b.dataset.action.split('-')[0])}}
$('filter').oninput=listApps;
function remaining(){return Math.max(0,Math.ceil(Math.max(hub.remaining||0,(tv.timer||0)-Date.now())/60000))}
function activity(){
 $('today').classList.toggle('selected',range==='today');$('week').classList.toggle('selected',range==='week');
 const list=hub[range+'_apps']||[],total=hub[range+'_total'];
 const rows=list.map(v=>`<div class="stat"><div class="bar"><strong>${esc(v.label)}</strong><small>${esc(v.time)}</small></div><div class="meter"><span style="width:${Math.min(100,Math.max(1,+v.pct))}%"></span></div></div>`).join('');
 setHTML('stats','<div class="card stack">'+(!hub.connected?missing():!hub.usage?'<p>Allow usage access for BRAVIA Link to see time spent in each app.</p>'+button('permission-usage','Open TV settings','main'):`<div><small>${range==='today'?'Screen time today':'Screen time over 7 days'}</small><div class="total">${esc(total||'…')}</div>${hub.daily_limit&&range==='today'?'<small>Daily limit · '+when(hub.daily_limit)+'</small>':''}${rows||(total?'<p>No usage recorded yet.</p>':'')}</div>`)+'</div>');
 setHTML('timers',item('timer','timer','Sleep timer',when(remaining()))+item('family','lock','Daily limit',when(hub.daily_limit))+item('alerts','bell','TV alerts'));
}
function settings(){
 setHTML('groups',group('Your TV',item('device','tv',pref('nickname','')||tv.name,hub.connected?'BRAVIA Link connected':ready()?'Google TV connected':'Reconnecting…')+item('installer','tv','Install or update receiver',hub.linkVersion?'BRAVIA Link '+hub.linkVersion:'From this phone')+item('files','plus','Send file to TV','Downloads / BRAVIA')+item('away','tv','Control from anywhere',tv.viaHome&&ready()?'Connected remotely':tv.away?'Automatic · Wi-Fi and mobile data':'Use home Wi-Fi to enable')+item('permissions','check','Permissions','Phone and TV')+(hub.panel||hub.channelKeys?item('sony','screen','Sony picture controls','Connected automatically'):''))+
 group('Home & family',item('wallpaper','photo','Wallpapers',hub.connected?hub.images.length+' saved on TV':'')+item('family','lock','Family controls','PIN, app locks and daily limit')+item('timer','timer','Sleep timer',when(remaining()))+item('preview','screen','Live preview'))+
 group('This phone',item('feel','haptic','Appearance & controls',pref('dark',true)?'Dark':'Light')+item('alerts','bell','Notifications')+item('help','help','Connection help'))+'<small class="inset">BRAVIA Remote · 3.24</small>');
}
function refreshSheet(){
 if(sheet==='away'&&$('standbyOptions'))renderStandbyOptions();
 if(sheet==="installer")installerVersion();
 if(sheet==='permissions'&&$('grants'))setHTML('grants',permissionList());
 if(sheet==='sony'&&$('sonyState'))$('sonyState').textContent=hub.sony||'Checking…';
 if(!$('frame'))return;
 const live=hub.preview==='live',wait=hub.preview==='waiting';
 $('frame').hidden=!live;$('liveButtons').hidden=!live;$('begin').hidden=live||wait;
 $('liveState').textContent=live?(hub.blank?'The picture is dark. Protected videos may appear black.':hub.pictureOff?'Live · TV picture off':'Live · Your TV is sharing its screen'):wait?'Waiting for Android on the TV':'Only start when everyone watching agrees. Android asks for permission each time. Protected video may appear black.';
 $('panelOff').hidden=!hub.panel;previewState(live,wait)
}
window.picture=bytes=>{if(hub.connected&&$('frame'))$('frame').src='data:image/jpeg;base64,'+bytes};
function family(){
 const protect=['com.android.settings','com.android.tv.settings','com.android.systemui','com.gathin.tvhome'];
 const list=hub.apps.filter(a=>!protect.includes(a.pkg));
 show('family','Family controls',
 '<p>A family PIN protects these settings. It’s separate from the one-time TV code.</p>'+
 (hub.hasPin?'<input type="password" inputmode="numeric" maxlength="4" id="pin" placeholder="Current family PIN" autocomplete="off">':'')+
 '<input type="password" inputmode="numeric" maxlength="4" id="newPin" autocomplete="off" placeholder="'+(hub.hasPin?'New PIN · optional':'Create a four-digit PIN')+'">'+
 `<label>Daily limit in minutes · 0 turns it off<input id="limit" type="number" min="0" max="1440" value="${hub.daily_limit}"></label>`+
 (!hub.usage?button('permission-usage','Enable usage access for limits','quiet'):'')+
 '<h3>Locked apps</h3><small>Entering the PIN on TV unlocks an app for 30 minutes. Open Parental guide on the remote for the current title.</small>'+
 (!cursorAllowed()?button('permission-guard','Enable BRAVIA Link in Accessibility','quiet'):'')+
 '<div class="card" id="locks">'+list.map((a,i)=>check('lock'+i,a.name,hub.locks.includes(a.pkg))).join('')+'</div>'+button('saveFamily','Save family controls','main'));
 $('locks')._apps=list
}
let galleryRevision=0;
function wallpapers(){
 const revision=++galleryRevision;
 $('walls').innerHTML='<div class="wallHeading"><div><small>MAKE IT YOURS</small><h1>Wallpapers</h1></div><span class="wallCount">'+hub.images.length+' saved</span></div><div class="wallHero"><small>YOUR SCREEN, YOUR STYLE</small><h2>Give your TV a new view</h2><p>Choose a photo, make it yours and see it on your TV.</p>'+button('editor','Choose a photo','main','plus')+'</div><div class="wallActions">'+button('searchWallpaper','Find wallpapers','', 'search')+button('folder','Import from TV or USB','','photo')+'</div><div class="wallSection"><h3>Your collection</h3><small>'+hub.images.length+' saved on your TV</small></div>'+
 (hub.images.length?'<small>Tap a photo to edit or apply it.</small>':'<small>Your saved photos will appear here.</small>')+
 '<div id="photos" class="grid2">'+hub.images.map((_,i)=>`<div><button data-action="photo-${i}" class="photo" aria-label="Wallpaper ${i+1}"><img id="thumb${i}" class="thumb" alt=""></button><button class="deleteCorner" aria-label="Delete wallpaper" data-action="removePhoto-${i}">×</button></div>`).join('')+'</div>'+
 (hub.images.length?`<label>Dim wallpaper · <output id="dimming">${hub.wp_dim}%</output><input id="dim" type="range" min="0" max="75" value="${hub.wp_dim}"></label>`+
 button('savePhoto','Save dimming'):'');
 if(!hub.images.length)return;
 $('dim').oninput=e=>$('dimming').textContent=e.target.value+'%';
 hub.images.forEach((name,i)=>{
  $('thumb'+i).dataset.name=name;
  req('thumb',{arg:name,ref:revision+':'+i});
 })
}
function features(id,el){
 const [kind,val]=id.split('-'),i=+val;
 if(kind==='modeTheme'&&['dark','light'].includes(val)){
  save('dark',val==='dark');theme(val==='dark');return features('appearance',el)
 }
 if(kind==='paletteTheme'&&['orbit','ocean','aurora','rose'].includes(val)){
  save('palette',val);applyAppearance();return features('appearance',el)
 }
 if(kind==='dockTheme'&&['glass','solid','minimal'].includes(val)){
  save('dock',val);applyAppearance();return features('appearance',el)
 }
 if(['family','preview','sony','wallpaper','editor','folder'].includes(id)&&!hub.connected)return show('unavailable','Connect BRAVIA Link',missing());
 if(['open','options','up','down'].includes(kind)){
  const a=ordered[i];if(!a)return;
  if(kind==='open'){if(a.url)R.launch(a.url);else cmd('launch',a.pkg);return page('remote')}
  if(kind==='options'){
   selected=a;return show(id,a.name,button('star',pref('favorites',[]).includes(a.pkg)?'Remove from favorites':'Add to favorites','','star')+
   (a.url?'':button('details','App info on TV')+button('family','Manage app locks')))
  }
  const j=i+(kind==='up'?-1:1);if(j<0||j>=ordered.length)return;
  [ordered[i],ordered[j]]=[ordered[j],ordered[i]];save('order',ordered.map(x=>x.pkg));return listApps()
 }
 if(kind==='permission'||['permissions','startSetup','phoneDetails','phoneNotices','tvDetails','runtimeTV','tvDeveloper'].includes(id))return manageAccess(id);
 if(kind==='removePhoto'||kind==='photo'){
  const tile=$('thumb'+i);
  if(!tile||!hub.connected||tile.dataset.name!==hub.images[i])return toast('The gallery changed. Choose the photo again.');
  pictureName=tile.dataset.name;
  if(kind==='removePhoto')return features('deletePhoto',el);
  const src=tile.getAttribute('src');
  return show(id,'Saved wallpaper',(src?'<img class="thumb" src="'+src+'" alt="Saved wallpaper">':'')+button('editSaved','Edit & apply','main')+button('applyPhoto','Use original on TV')+button('deletePhoto','Remove wallpaper','danger'))
 }
 if(kind==='timerSet'){
  if(hub.connected){if(tv.timer)R.sleep(0);req('timer',{minutes:i})}
  else R.sleep(i);return hide()
 }
 switch(id){
 case 'airOptions':return cmd('hold_options');case 'center':return cmd('center');
 case 'click':return cmd('tap');
 case 'order':editing=!editing;$('filter').value='';return listApps();
 case 'star':{let fav=pref('favorites',[]);save('favorites',fav.includes(selected.pkg)?fav.filter(k=>k!==selected.pkg):[...fav,selected.pkg]);hide();return listApps()}
 case 'details':cmd('app_options',selected.pkg);return hide();
 case 'week':case 'today':range=id;return activity();
 case 'away':
  show(id,'Control from anywhere',
   '<div class="card inset"><strong>'+(tv.viaHome&&ready()?'Connected remotely':tv.away?'Automatic connection':'Home Wi-Fi only')+'</strong><p>'+(tv.away?'Your saved phone connects to the TV over Wi-Fi or mobile data. Keep the TV online. If your home address changes, open this app at home to refresh it.':'Connect BRAVIA Link at home to save a direct route. No extra code is needed.')+'</p></div>'+
   '<div id="standbyOptions"></div>'+
   (tv.trial?button('stopMobile','End mobile test','main wide'):tv.direct?button('testMobile','Test mobile data','main wide')+'<small id="mobileResult" aria-live="polite">Try the remote over mobile data for two minutes. Data charges may apply.</small>':'')+
   (hub.direct&&!tv.direct&&!tv.away?button('directTV','Enable mobile access','main'):'')+
   (tv.away?button('wakeTV','Wake TV','','power')+button('removeHome','Turn off remote access','quiet'):''));
  renderStandbyOptions();
  window.routeSaved=()=>{if(sheet==='away')hide()};return;
 case 'enableStandby':case 'disableStandby':
  if(!hub.connected||typeof hub.standbyAccess!=='boolean')return toast('Wait for BRAVIA Link to connect.');
  el.disabled=true;el.textContent='Saving…';req('standbyAccess',{on:id==='enableStandby'});return;
 case 'pauseLink':hide();return R.disconnect(tv.phase!=='paused');
 case 'testMobile':el.disabled=true;$('mobileResult').textContent='Testing the paired TV over mobile data…';R.testMobile();return;
 case 'stopMobile':hide();return R.stopMobile();
 case 'directTV':if(hub.direct)return R.route('IP6:'+hub.direct);return;
 case 'removeHome':hide();return R.route('');
 case 'wakeTV':if(tv.phase==='paused')return toast('Resume the connection first.');return R.wake();
 case 'powerOptions':return show(id,'Power options',
  (tv.phase==='paused'?button('pauseLink','Resume connection','main wide'):
   ready()&&tv.awake!==false?item('normalOff','power','Standby','Turn the screen off and keep remote wake available when supported.'):
   button('tryWake','Wake over internet','main wide','power'))+
  (ready()&&tv.awake!==false?item('deepOff','timer','Deep turnoff','Allow the TV to sleep until you turn it on nearby.'):'')+
  (hasIR?item('irOptions','brand','Infrared power','Nearby only. Point the top of the phone at the TV.'):'')+
  item('away','tv','Wake from anywhere','Standby and mobile data settings'));
 case 'normalOff':hide();if(ready()&&tv.awake!==false&&Date.now()>=powerUntil){powerUntil=Date.now()+1800;send(26)}return;
 case 'tryWake':hide();if(tv.phase!=='paused')R.wake();return;
 case 'irOptions':return show(id,'Infrared power','<p>Point the top of your phone at the TV and tap once. The IR button beside Power sends this same command even when the TV is offline.</p>'+
  button('irToggle','Toggle TV power','main wide','power')+'<small>Toggle turns the TV on or off. Some TVs also accept a separate wake command.</small>'+button('irOn','Send power on','quiet'));
 case 'irOn':case 'irToggle':
  if(hasIR&&Date.now()>=powerUntil&&Date.now()>=deepUntil){
   powerUntil=Date.now()+1800;R.infraredPower(id==='irToggle');if(sheet)hide()
  }return;
 case 'deepOff':
  if(!hub.connected)return toast('Wait for BRAVIA Link to connect.');
  if(!hub.canDeepOff)return show(id,'Update BRAVIA Link',button('installer','Update receiver','main wide'));
  return show(id,'Deep turnoff','<p>Release remote wake for this sleep cycle. The TV decides when its processor and network sleep. Once offline, it can’t wake over cellular.</p><p>Use the physical remote or nearby infrared to turn it back on. Your pairing stays saved.</p>'+
   button('confirmDeep','Deep turnoff now','danger wide')+button('close','Cancel','quiet'));
 case 'confirmDeep':
  if(!ready()||tv.awake===false||!hub.connected)return toast('Wait for the TV to be on and connected.');
  if(Date.now()<powerUntil||Date.now()<deepUntil)return;
  el.disabled=true;deepUntil=Date.now()+8000;
  return req('deepOff',{ref:String(deepUntil)});
 case 'energyMode':hide();page('remote');return req('settings',{action:'energy'});

 case 'device':return show(id,'Your TV',`<div class="row"><span class="box">${icon('tv')}</span><div><strong>${esc(tv.name)}</strong><small>${hub.connected?'Remote and BRAVIA Link connected':ready()?'TV remote connected':'Reconnecting automatically'}</small></div></div><p>Your paired TV is remembered when the network changes.</p>`+
 button('pauseLink',tv.phase==='paused'?'Resume connection':'Pause connection','main')+button('rescan','Reconnect')+button('away','Control from anywhere')+
 '<details class="advanced"><summary>Manage connection</summary><label>Room name<input maxlength="32" id="nickname" value="'+esc(pref('nickname','')||tv.name)+'"></label>'+
 button('rename','Save name')+(!hub.connected&&ready()?button('link','Connect BRAVIA Link'):'')+button('resetPair','Pair again with a new code')+button('forget','Forget TV','danger')+'</details>');
 case 'rename':save('nickname',$('nickname').value.trim());hide();return render();
 case 'appearance':{
  const color=pref('palette','orbit'),dock=pref('dock','glass'),dark=pref('dark',true);
  const choices=(values,current,prefix)=>values.map(([value,label])=>'<button data-action="'+prefix+'-'+value+'" aria-pressed="'+(current===value)+'" class="appearance-choice">'+label+'</button>').join('');
  return show(id,'Make it yours','<p>Choose your colours and dock. Your choices stay on this phone.</p><h3>Day & night</h3><div class="appearance-grid">'+choices([['light','Day'],['dark','Night']],dark?'dark':'light','modeTheme')+'</div><h3>Colour</h3><div class="appearance-grid">'+choices([['orbit','Orbit'],['ocean','Ocean'],['aurora','Aurora'],['rose','Rose']],color,'paletteTheme')+'</div><h3>Dock style</h3><div class="appearance-grid">'+choices([['glass','Glass'],['solid','Solid'],['minimal','Minimal']],dock,'dockTheme')+'</div>');
 }
 case 'resetPair':return show(id,'Pair again?','<p>Your current key will be replaced after you enter the new code on this TV.</p>'+button('newCode','Show new code','main'));
 case 'newCode':return start('');
 case 'forget':return show(id,'Forget this TV?','<p>Automatic reconnection will stop. You’ll need to pair again to use this TV. Your TV settings and photos will stay in place.</p>'+button('forgetNow','Forget TV','danger')+button('close','Cancel'));
 case 'forgetNow':if(hub.connected)req('unlink');else R.forget();return;
 case 'timer':return show(id,'Sleep timer','<p>'+(remaining()?'Time left · '+when(remaining())+'. ':'')+(hub.connected?'Your TV runs the timer even after you leave.':'Keep this phone on Wi-Fi. Android may delay the timer.')+'</p><div class="grid3">'+[15,30,45,60,90,120].map(m=>button('timerSet-'+m,m+' min')).join('')+'</div>'+button('timerSet-0','Cancel timer','quiet')+button('turnOff','Turn TV off now','danger'));
 case 'feel':
 show(id,'Appearance & controls','<div class="card">'+check('dark','Dark mode',pref('dark',true))+check('vibration','Button vibration',pref('vibration',true))+'</div><label>Pointer speed<input type="range" id="speed" min=".35" max="2.5" step=".05" value="'+pref('speed',1)+'"></label><small>Applies to the touchpad and gyroscope.</small>');
 $('dark').onchange=e=>{save('dark',e.target.checked);theme(e.target.checked);settings()};
 $('vibration').onchange=e=>save('vibration',e.target.checked);$('speed').oninput=e=>save('speed',+e.target.value);return;
 case 'alerts':return show(id,'TV notifications','<p>Alerts arrive on this phone. Background checks run about every 15 minutes on Wi-Fi and can be delayed by Android.</p><div class="card">'+notices.map((n,i)=>check(n,['TV wakes up','Locked app opens','Sleep timer ends','Daily limit reached'][i],pref('notices',[])[i])).join('')+'</div>'+button('saveAlerts','Save notifications','main')+button('testAlert','Send test notification','quiet'));
 case 'saveAlerts':{const v=notices.map(n=>$(n).checked);save('notices',v);R.notices(...v);return hide()}
 case 'testAlert':return R.test();
 case 'sony':show(id,'Sony picture controls','<p>Supported controls connect through the paired TV.</p>'+(hub.channelKeys?check('sonyNumbers','Use Sony channel keys',pref('sonyNumbers')):''));if($('sonyNumbers'))$('sonyNumbers').onchange=e=>save('sonyNumbers',e.target.checked);return;
 case 'family':return family();
 case 'saveFamily':{
 const list=$('locks')._apps,locks=[...hub.locks.filter(pkg=>!list.some(a=>a.pkg===pkg)),...list.filter((a,i)=>$('lock'+i).checked).map(a=>a.pkg)];
 let newPin=$('newPin').value,pin=$('pin')?.value||'';
 if((hub.hasPin&&!/^\d{4}$/.test(pin))||((newPin||!hub.hasPin)&&!/^\d{4}$/.test(newPin)))return toast('Use a four-digit PIN.');
 if(!$('limit').value||!$('limit').checkValidity())return toast('Enter 0 to 1440 minutes');
 return req('family',{newPin,pin,locks,limit:+$('limit').value})}
 case 'wallpaper':hide();return page('walls');
 case 'editSaved':return editor(pictureName);
 case 'sceneLookup':if(!$('guideQuery').value.trim())return toast('Enter a title first');return R.findScenes($('guideQuery').value);
 case 'clearKey':return R.clearKey();
 case 'installer':return installerSheet();
 case 'files':return fileSheet();
 case 'message':
  if(!hub.connected)return toast('Connect BRAVIA Link first.');
  show(id,'Show a message on TV','<p>Everyone watching the TV can see this message. It disappears after 15 seconds.</p><label for="tvMessage">Message</label><textarea id="tvMessage" maxlength="500" rows="5" placeholder="Type your message"></textarea><button class="main wide" data-action="sendMessage">Show on TV</button>');
  return;
 case 'sendMessage':{
  const text=$('tvMessage').value.trim();
  if(!text)return toast('Type a message first.');
  if(!hub.connected)return toast('Connect BRAVIA Link first.');
  el.disabled=true;return req('message',{arg:text})
 }
 case 'chooseFile':return R.sendFile();
 case 'stopTransfer':return R.cancelTransfer();
 case 'editor':return editor();
 case 'searchWallpaper':
  show(id,'Find wallpapers','<p>Search Google Images in your browser. Download an image you have permission to use, then return here and choose it from your phone.</p><label for="wallQuery">What are you looking for?</label><input id="wallQuery" type="search" maxlength="120" placeholder="Nature, abstract, space…">'+button('openWallpaperSearch','Search Google Images','main wide')+button('editor','Choose a downloaded image','wide'));
  return;
 case 'openWallpaperSearch':{
  const query=$('wallQuery').value.trim();if(!query)return toast('Enter a search first.');
  return R.searchWallpapers(query)
 }
 case 'savePhoto':return req('wallpaper',{action:'save',dim:+$('dim').value,rotation:0,shuffle:false,on:hub.wp_on});
 case 'applyPhoto':case 'confirmDelete':
  if(!hub.connected||!pictureName||!hub.images.includes(pictureName))return toast('Choose a saved photo again.');
  el.disabled=true;
  return req('wallpaper',{action:id==='applyPhoto'?'pick':'remove',arg:pictureName});
 case 'deletePhoto':return show(id,'Remove this wallpaper?', '<p>This removes the saved copy on the TV. The original photo stays on your phone.</p>'+button('confirmDelete','Remove','danger')+button('close','Cancel'));
 case 'folder':show(id,'Import from TV or USB','<p>Add up to 24 photos from a shared folder on your TV or a connected USB drive.</p>'+(!hub.photos?button('permission-photos','Allow TV photos','quiet'):'')+'<label>Choose a folder<select id="presets"><option value="">Saved folder</option>'+(hub.folders||['Pictures/TVWallpapers','Pictures','DCIM','Download'].map(label=>({label,path:'/storage/emulated/0/'+label}))).map(item=>'<option value="'+esc(item.path)+'">'+esc(item.label)+'</option>').join('')+'</select></label><label>Folder on TV<input id="path" value="'+esc(hub.folder)+'"></label>'+button('import','Import photos','main'));$('presets').onchange=e=>$('path').value=e.target.value||hub.folder;return;
 case 'import':el.disabled=true;el.textContent='Importing…';return req('wallpaper',{action:'import',arg:$('path').value.trim()});
 case 'preview':return openPreview();
 case 'endPreview':return closePreview();
 case 'showGuide':return showGuide();
 case 'guide':{
  const title=$('guideQuery').value.trim();
  if(!title){$('guideQuery').focus();return toast('Enter a title first')}
  return R.searchGuide(title)
 }
 case 'turnOff':
 hide();
 if(!ready()||tv.awake===false)return toast('TV is offline or already in standby');
 if(Date.now()<powerUntil)return;
 powerUntil=Date.now()+5000;
 if(hub.connected)return req('standby');
 return send(26);
 case 'beginLive':case 'dimLive':case 'restore':case 'offLive':return req('preview',{action:({beginLive:'start',dimLive:'dim',restore:'restore',offLive:'off'})[id]})
 }
}
function renderStandbyOptions(){
 const panel=$('standbyOptions');
 if(!panel)return;
 if(!hub.connected)return setHTML('standbyOptions','<p>Turn on the TV and connect BRAVIA Link to manage standby.</p>');
 if(typeof hub.standbyAccess!=='boolean')return setHTML('standbyOptions',button('installer','Update Link for remote wake','quiet'));
 const on=hub.standbyAccess,limited=on&&hub.standbyRestricted;
 setHTML('standbyOptions','<div class="card inset"><strong>Wake from anywhere · '+(limited?'Restricted':on?'On':'Off')+'</strong><p>Keep the TV processor and network active while the screen is off. This uses more electricity in standby.</p>'+
  (limited?'<p>TV energy settings restrict Link in standby. Check Always connected and test wake after a few minutes.</p>'+button('energyMode','Open TV energy settings','quiet'):'')+
  (on?button('disableStandby','Turn off remote wake','quiet'):button('enableStandby','Enable remote wake','main wide'))+'</div>');
}
let powerUntil=0,deepUntil=0;
window.response=r=>{
 if(r.op==='deepOff'&&!r.error){
  if(!deepUntil||r.ref!==String(deepUntil))return;
  const canSleep=r.armed&&Date.now()<=deepUntil&&sheet==='deepOff'&&ready()&&tv.awake!==false;
  deepUntil=0;
  if(!canSleep){if(sheet==='deepOff')hide();return toast('Deep turnoff cancelled.')}
  // This BRAVIA accepts the physical power key but ignores the sleep-only key.
  powerUntil=Date.now()+2500;hide();send(26);return;
 }
 if(r.op==='standbyAccess'&&!r.error){
  hub.standbyAccess=r.standbyAccess;renderStandbyOptions();
  return toast(r.standbyAccess?'Remote wake enabled':'Remote wake off');
 }
 if(r.op==='standby'&&!r.error){
    if(r.stillOn&&tv.linkOnly)return toast('Standby needs Google TV or TV accessibility.');
    if(r.stillOn&&ready()&&tv.awake!==false&&Date.now()<powerUntil)send(26);
    return
 }
 if(r.error){
  const messageButton=document.querySelector('[data-action=sendMessage]');if(messageButton)messageButton.disabled=false;
  if(pendingOK){pendingOK=null;refreshSheet()}
  document.querySelectorAll('[data-action=confirmDelete],[data-action=applyPhoto]').forEach(b=>b.disabled=false);
  if(sheet==='away'){if($('standbyOptions'))$('standbyOptions')._html=null;renderStandbyOptions()}
  if(sheet==='deepOff'){deepUntil=0;hide()}
  if($('apply'))$('apply').disabled=false;
  const b=document.querySelector('[data-action=import]');if(b){b.disabled=false;b.textContent='Import photos'}
  return toast(r.error)
 }
 if(r.op==='icons'){Object.assign(iconCache,r.icons);if(screen==='apps')listApps();return}
 if(r.op==='thumb'){
  const [revision,index]=String(r.ref).split(':');
  const t=$('thumb'+Number(index));
  if(+revision===galleryRevision&&t&&t.dataset.name===hub.images?.[index]&&r.thumb)t.src='data:image/jpeg;base64,'+r.thumb;
  return
 }
 if(r.op==='preview'){previewReply(r);return}
 if(r.op==='message'){hide();return toast('Message displayed on TV')}
 if(r.op==='settings'||r.op==='sony')return;
 if(r.op==='timer')return toast('Sleep timer updated');
 if(['family','upload','wallpaper'].includes(r.op)){
  wallKey='';hide();req('state');toast(r.imported?r.imported+' photos added':r.op==='family'?'Family controls saved':r.op==='upload'?'Wallpaper sent to TV':'Wallpapers updated')
 }
};
let editId=0;
function editor(savedName){
 const current=++editId;
 show('editor',savedName?'Edit a copy':'New wallpaper','<canvas id="canvas" width="1920" height="1080"></canvas><input hidden type="file" accept="image/*" id="photo">'+button('choose','Choose a photo','','photo')+'<div class="seg">'+button('fill','Crop','selected')+button('fit','Fit + glass')+button('rotate','Rotate')+button('reset','Reset')+'</div><small>Drag to crop. Edits save a new copy. Saves at 1920 × 1080.</small><label>Zoom<input id="zoom" type="range" min="1" max="4" step=".01" value="1"></label><label>Brightness<input type="range" id="light" min="40" max="160" value="100"></label><label>Glass blur<input id="blur" type="range" min="0" max="100" value="30"></label><button id="apply" class="main" disabled>Apply to TV</button>');
 for(const k of ['fill','fit','rotate','reset'])document.querySelector('[data-action='+k+']').id=k;
 document.querySelector('[data-action=choose]').onclick=()=>$('photo').click();
 const message=toast;

const canvas=$('canvas'),ctx=canvas.getContext('2d',{alpha:false});
let photo=null,angle=0,x=0,y=0,fit=false,pan,drawId,changed=false,replaced=false;
function paint(){
 ctx.fillStyle='#101b29';ctx.fillRect(0,0,1920,1080);
 if(!photo){ctx.fillStyle='#b7cadf';ctx.font='68px system-ui';ctx.textAlign='center';ctx.fillText('16 : 9',960,560);return;}
 const w=angle%2?photo.height:photo.width,h=angle%2?photo.width:photo.height;
 const cover=Math.max(1920/w,1080/h),scale=(fit?Math.min(1920/w,1080/h):cover)*+$('zoom').value;
 function layer(z,a,b,blur){
  ctx.save();ctx.translate(960+a,540+b);ctx.rotate(angle*Math.PI/2);
  ctx.filter='brightness('+$('light').value+'%) blur('+blur+'px)';
  ctx.drawImage(photo,-photo.width*z/2,-photo.height*z/2,photo.width*z,photo.height*z);
  ctx.restore();
 }
 if(fit){layer(cover*1.23,0,0,+$('blur').value);ctx.fillStyle='#09132b55';ctx.fillRect(0,0,1920,1080);}
 const mx=Math.abs(w*scale-1920)/2,my=Math.abs(h*scale-1080)/2;
 x=Math.max(-mx,Math.min(mx,x));y=Math.max(-my,Math.min(my,y));layer(scale,x,y,0);
}
function repaint(){cancelAnimationFrame(drawId);drawId=requestAnimationFrame(paint);}
function mode(flag){fit=flag;x=y=0;$('fill').classList.toggle('selected',!fit);$('fit').classList.toggle('selected',fit);repaint();}
async function loadPhoto(file){
 if(!file)return;
 try{
  const next=await createImageBitmap(file,{imageOrientation:'from-image'});
  if(!$('canvas')||$('canvas')!==canvas){next.close();return}if(photo)photo.close();photo=next;$('reset').onclick();$('apply').disabled=false;
 }catch(err){message('Choose a supported photo');}
}
$('photo').onchange=e=>{if(e.target.files[0]){changed=true;replaced=true;loadPhoto(e.target.files[0])}e.target.value=''};
window.wallImage=(id,base64)=>{
 if(id!==current||$('canvas')!==canvas)return;
 const bytes=Uint8Array.from(atob(base64),c=>c.charCodeAt(0));loadPhoto(new Blob([bytes],{type:'image/jpeg'}))
};
if(savedName)R.original(savedName,current);
$('reset').onclick=()=>{angle=0;$('light').value=100;$('zoom').value=1;$('blur').value=30;mode(false);};
$('fill').onclick=()=>{changed=true;mode(false)};$('fit').onclick=()=>{changed=true;mode(true)};
$('rotate').onclick=()=>{changed=true;angle=(angle+1)%4;mode(fit);};
$('light').oninput=$('zoom').oninput=$('blur').oninput=()=>{changed=true;repaint()};
canvas.onpointerdown=e=>{
 if(!photo||pan||!e.isPrimary||e.button!==0)return;
 canvas.setPointerCapture(e.pointerId);pan={id:e.pointerId,x:e.clientX,y:e.clientY,moved:false};
};
canvas.onpointermove=e=>{
 if(!pan||pan.id!==e.pointerId||!canvas.clientWidth)return;
 if(!pan.moved&&Math.hypot(e.clientX-pan.x,e.clientY-pan.y)<6)return;
 const k=1920/canvas.clientWidth;x+=(e.clientX-pan.x)*k;y+=(e.clientY-pan.y)*k;
 changed=true;pan.moved=true;pan.x=e.clientX;pan.y=e.clientY;repaint();
};
canvas.onlostpointercapture=canvas.onpointercancel=canvas.onpointerup=e=>{if(pan?.id===e.pointerId)pan=null};
$('apply').onclick=()=>{
 if(!photo||!hub.connected)return message('Select a photo and connect to the TV');
 if(savedName&&!replaced&&angle===0&&!fit&&x===0&&y===0&&+$('zoom').value===1&&+$('light').value===100){
  if(!hub.images.includes(savedName))return message('Choose a saved photo again.');
  $('apply').disabled=true;return req('wallpaper',{action:'pick',arg:savedName});
 }
 paint();message('Sending wallpaper…');$('apply').disabled=true;
 R.upload(canvas.toDataURL('image/jpeg',.92).split(',')[1]);
};
paint();closeAction=()=>{cancelAnimationFrame(drawId);if(photo)photo.close()};
}
