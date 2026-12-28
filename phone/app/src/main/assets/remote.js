'use strict';
Object.assign(paths,{
 activity:'M3 20h18M6 16V9m6 7V4m6 12v-5',backAngle:'M15 6l-6 6 6 6',
 gyro:'M8 4l10 3-4 14-10-3zM4 10Q3 4 10 2m-3 0h3v3m10 4q3 8-4 12',
 screen:'M3 9V5h5m8 0h5v4M3 15v4h5m8 0h5v-4M10 9l5 3-5 3z',
 lock:'M5 10h14v11H5zM8 10V7a4 4 0 0 1 8 0v3m-4 5v2',
 sound:'M3 10v4m4-8v12m5-15v18m5-14v10m4-7v4',
 photo:'M3 4h18v16H3zM4 17l5-5 4 4 4-5 4 5M7 8h.2',
 bell:'M5 11q0-7 7-7t7 7v3l2 3H3l2-3zM9 20q3 3 6 0M12 2v2',
 timer:'M3 12a9 9 0 1 0 18 0 9 9 0 1 0-18 0M12 7v5l4 2',
 mic:'M9 5a3 3 0 1 1 6 0v6a3 3 0 1 1-6 0zM5 10a7 7 0 1 0 14 0M12 17v4m-4 0h8',
 star:'M12 3l3 6 6 1-4.5 4.5 1 6-5.5-3-5.5 3 1-6L3 10l6-1z',
 moon:'M20 15A9 9 0 0 1 9 3a9 9 0 1 0 11 12z',check:'M4 12l5 5L20 6',
 pause:'M8 5v14M16 5v14',resume:'M6 4l13 8-13 8z'
});
const esc=v=>String(v??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const icon=id=>`<i><svg aria-hidden="true" viewBox="0 0 24 24"><path stroke-width="${['dial','more'].includes(id)?3.5:1.65}" d="${paths[id]||paths.tv}"/></svg></i>`;
document.querySelectorAll('[data-i]').forEach(el=>el.outerHTML=icon(el.dataset.i));
const pref=(key,d=false)=>{try{return JSON.parse(localStorage.getItem(key)??'null')??d}catch{return d}};
const save=(key,v)=>localStorage.setItem(key,JSON.stringify(v));
function theme(dark){document.documentElement.dataset.theme=dark?'dark':'light';R.theme(dark)}
theme(pref('dark'));
const button=(id,title,style='',image='')=>`<button class="${style}" data-action="${id}">${image?icon(image):''}${esc(title)}</button>`;
const keyBtn=(k,title,i='')=>`<button data-key="${k}">${i?icon(i):''}${esc(title)}</button>`;
const item=(id,i,t,desc='')=>`<button class="item" data-action="${id}">${icon(i)}<span class="copy"><strong>${esc(t)}</strong>${desc?'<small>'+esc(desc)+'</small>':''}</span>${icon('next')}</button>`;
const check=(id,label,on)=>`<label class="check">${esc(label)}<input type="checkbox" id="${id}" ${on?'checked':''}></label>`;
const group=(label,content)=>`<h3 class="group">${esc(label)}</h3><div class="card">${content}</div>`;
let tv={},hub={},screen='remote',sheet='',idle,alertTimer,closeAction=null,activeKey;
const ready=()=>tv.phase==='ready';
const haptic=()=>{if(pref('vibration',true))R.tap()};
const req=(op,attrs={})=>R.request(JSON.stringify({op,...attrs}));
const cmd=(action,arg='')=>req('command',{action,arg:String(arg)});
const send=(key,dir=3)=>{if(sheet==='numbers'&&key>=7&&key<=16&&hub.channelKeys&&pref('sonyNumbers'))return cmd('channel',key-7);if(ready())R.send(+key,dir);else toast('Waiting for your TV')};
window.toast=text=>{clearTimeout(alertTimer);$('toast').textContent=text;$('toast').hidden=false;alertTimer=setTimeout(()=>$('toast').hidden=true,3000)};
function hide(){
 clearTimeout(idle);if(closeAction){closeAction();closeAction=null}
 document.activeElement?.blur();sheet='';$('cover').hidden=true;$('content').replaceChildren();document.body.style.overflow='';
}
function show(id,title,body,full=false){
 hide();sheet=id;$('caption').textContent=title;$('content').innerHTML=body;
 $('cover').hidden=false;$('cover').classList.toggle('full',full);$('content').scrollTop=0;document.body.style.overflow='hidden';
}
function dialTimer(){clearTimeout(idle);if(sheet==='numbers')idle=setTimeout(hide,5000)}
$('cover').onclick=e=>{if(e.target===$('cover'))hide()};
window.goBack=()=>{
 if(sheet){hide();return true}
 if(!$('pairing').hidden&&!$('setup').hidden){R.cancel();return true}
 if(screen!=='remote'){page('remote');return true}
 return false
};
const pages=[['remote','Remote','brand'],['apps','Apps','apps'],['activity','Activity','activity'],['settings','Settings','settings']];
$('nav').innerHTML=pages.map(([id,t,i])=>button(id,t,id==='remote'?'selected':'',i)).join('');
$('quick').innerHTML=[[4,'Back','back'],[3,'Home','home'],[164,'Mute','muted'],[178,'Input','input']].map(v=>keyBtn(...v)).join('');
$('tools').innerHTML=button('type','Type','','keyboard')+button('numbers','Numbers','','dial')+keyBtn(219,'Assistant','mic')+button('more','More','','more');
function page(id){
 screen=id;$('scroll').scrollTop=0;
 for(const [n] of pages){$(n).hidden=n!==id;document.querySelector('[data-action="'+n+'"]').classList.toggle('selected',n===id)}
 if(id==='activity'&&hub.connected)req('state');
 refreshPage();
}
function render(){
 const setup=!tv.saved||['pair','code','failed'].includes(tv.phase);
 $('app').hidden=setup;$('setup').hidden=!setup;
 if(setup){
  const first=tv.phase==='search',code=tv.phase==='code',failed=tv.phase==='failed';
  $('greeting').textContent=first?'Find your TV':code?'Enter the TV code':failed?'Let’s try again':'Connecting to your TV';
  $('intro').textContent=first?'Turn on your TV and connect this phone to the same Wi-Fi. Choose your TV below.':code?'Type the six letters and numbers shown on '+tv.name+'. You’ll only do this once.':failed?'Keep your TV on and request a new code.':'Look for a pairing code on '+tv.name+'.';
  $('search').hidden=!first;$('pairing').hidden=first;$('code').hidden=!code;
  $('submit').hidden=!code&&!failed;$('submit').textContent=failed?'Get a new code':'Pair TV';
  $('submit').disabled=code&&$('code').value.length!==6;$('pairError').textContent=tv.error||'';
  $('devices').innerHTML=tv.devices?.length?tv.devices.map((v,i)=>`<button data-action="pair-${i}">${icon('tv')}<strong>${esc(v.name)}</strong>${icon('next')}</button>`).join(''):'<div class="row inset card"><span class="loader"></span>Looking for nearby TVs…</div>';
  return;
 }
 $('name').textContent=pref('nickname','')||tv.name;
 $('connection').textContent=tv.phase==='paused'?'Paused':!ready()?'Reconnecting…':tv.awake===false?'Standby':tv.viaHome?'Connected remotely':'Connected';
 $('connection').classList.toggle('online',ready());
 const name=hub.apps?.find(a=>a.pkg===tv.app)?.name||friendly[tv.app]||'TV audio';
 $('source').textContent=hub.title?(hub.source||name):'Now playing';
 $('title').textContent=hub.title||name;renderGuide();renderAccess();
 const playingIcon=iconCache[tv.app];$('mediaIcon').innerHTML=playingIcon?appImage({pkg:tv.app}):icon('sound');
 $('play').innerHTML=icon(hub.title?hub.playing?'pause':'resume':'play');
 $('camera').classList.toggle('live',hub.preview==='live');
 const vol=tv.volume>=0?tv.volume:hub.volume;
 $('vol').setAttribute('aria-label','Volume '+(vol??''));
 $('vol').innerHTML=(tv.volume>=0?tv.muted:hub.muted)?icon('muted'):vol==null?'VOL':String(vol);
 const n=$('notice');n.hidden=true;
 if(ready()&&hub.offline&&!pref('dismissLink')){n.hidden=false;n.innerHTML='<p>TV controls are ready. Still looking for BRAVIA Link.</p><div class="bar">'+button('link','Try again','quiet')+button('dismiss','Hide','quiet')+'</div>'}
 if(tv.phase==='paused'){n.hidden=false;n.innerHTML='<p>Connection paused. Your pairing is saved.</p>'+button('pauseLink','Resume','quiet')}else if(!ready()&&tv.phase==='retry'){n.hidden=false;n.innerHTML=(tv.away?'<p>Looking for your TV. Check the TV network and remote access.</p>':'<p>Keep your TV on the same Wi-Fi. We’ll keep trying.</p>')+'<div class="bar">'+button('rescan','Retry now','quiet')+(tv.away?button('wakeTV','Wake TV','quiet'):button('away','Remote access','quiet'))+'</div>'}
 if(ready()&&hub.approval){
  n.hidden=false;n.innerHTML=hub.waiting?`<p>On the TV, choose <strong>Allow</strong> if you see <strong class="num">${esc(hub.check)}</strong>. This connects apps, activity and wallpapers.</p>`:'<p>Connect BRAVIA Link to use TV apps, wallpapers and activity.</p>'+button('link','Connect extras','quiet')
 }
 refreshPage();
}
window.receive=data=>{
 let prev=tv.phase;tv=data;
 if(!ready())hub={};
 if(data.phase==='search'&&prev!=='search'){if(prev)for(const k of ['nickname','order','favorites','notices','sonyNumbers','accessReviewed','dismissLink'])localStorage.removeItem(k);iconCache={};requested.clear();hide();page('remote')}
 render();
 if(data.phase==='code'&&prev!=='code')$('code').focus();
};
window.linkState=data=>{
 hub=data.connected&&hub.connected?{...data,today_total:data.today_total??hub.today_total,today_minutes:data.today_minutes??hub.today_minutes,today_apps:data.today_apps??hub.today_apps,week_total:data.week_total??hub.week_total,week_apps:data.week_apps??hub.week_apps}:data;
 render();refreshSheet();if(sheet==='air'&&!hub.connected)hide()
};
function start(target){hide();$('code').value='';R.pair(target)}
$('ip').onkeydown=e=>{if(e.key==='Enter')document.querySelector('[data-action=connect]').click()};
$('code').oninput=e=>{e.target.value=e.target.value.toUpperCase().replace(/[^A-F0-9]/g,'');$('submit').disabled=e.target.value.length!==6};
$('code').onkeydown=e=>{if(e.key==='Enter'&&!$('submit').disabled)$('submit').click()};
function repeat(el,e){
 if(activeKey)return;e.preventDefault();haptic();el.setPointerCapture(e.pointerId);
 const key=+el.dataset.key;el.classList.add('pressed');
 let held=false;let delay=setTimeout(()=>{held=true;send(key,1)},460);
 activeKey=el;
 const finish=ev=>{
  if(activeKey!==el)return;
  activeKey=null;clearTimeout(delay);el.classList.remove('pressed');
  // Android can synthesize a zero-detail click after pointerup. Only a standalone click is a new key.
  el.lastPointer=performance.now();
  if(held)send(key,2);else if(ev.type==='pointerup')send(key);
  el.onpointerup=el.onlostpointercapture=el.onpointercancel=null;dialTimer()
 };
 el.onpointerup=el.onlostpointercapture=el.onpointercancel=finish
}
const holdable=[19,20,21,22,23,24,25,166,167,67,89,90];
document.addEventListener('pointerdown',e=>{const el=e.target.closest('[data-key]');if(el&&holdable.includes(+el.dataset.key))repeat(el,e)});
document.addEventListener('click',e=>{
 const el=e.target.closest('button');if(!el||el.disabled)return;
 if(el.id==='power'&&!ready()){if(tv.phase==='paused')return toast('Resume the connection first.');if(tv.away)return R.wake();return features('away',el)}
 if(el.dataset.key){
  if(!holdable.includes(+el.dataset.key)||el.lastPointer===undefined||performance.now()-el.lastPointer>650){haptic();send(el.dataset.key)}
  dialTimer();return
 }
 const id=el.dataset.action;if(!id)return;
 haptic();if(pages.some(([p])=>p===id))return page(id);
 if(id.startsWith('pair-'))return start(tv.devices[+id.slice(5)].id);
 switch(id){
 case 'close':return hide();
 case 'manual':$('manual').hidden=false;return $('ip').focus();
 case 'connect':if(!$('ip').value.trim())return toast('Enter the address shown on your TV.');return start($('ip').value.trim());
 case 'submit':if(tv.phase==='failed')return start('retry');el.disabled=true;R.submit($('code').value);return;
 case 'cancel':return R.cancel();
 case 'rescan':hide();return R.scan();
 case 'dismiss':save('dismissLink',true);return render();
 case 'link':hide();return req('link');
 case 'help':return show(id,'Find your TV','<p>Use the same home Wi-Fi as your TV. Guest Wi-Fi can block nearby devices.</p><p>On the TV, open Settings → Network to find its address. Enter it on your phone if discovery takes more than a few seconds.</p>'+button('rescan','Search again','main'));
 case 'directions':return;
 case 'numbers':show(id,'Numbers','<div class="grid3 numbers">'+[1,2,3,4,5,6,7,8,9].map(n=>keyBtn(7+n,n)).join('')+keyBtn(67,'⌫')+keyBtn(7,0)+keyBtn(23,'OK')+'</div><small>Closes after 5 seconds of inactivity.</small>');return dialTimer();
 case 'type':show(id,'Type on TV','<p>Select a text field on the TV first.</p><input id="text" autocomplete="off" maxlength="500" placeholder="Search or enter text">'+button('send','Send to TV','main')+'<div class="grid2">'+keyBtn(67,'Delete')+keyBtn(66,'Enter')+'</div>');$('text').focus();$('text').onkeydown=e=>{if(e.key==='Enter')document.querySelector('[data-action=send]').click()};return;
 case 'send':if($('text').value){R.type($('text').value);hide()}return;
 case 'more':return show(id,'More controls','<div class="grid3">'+[['Guide',172],['Menu',82],['Search',84],['Previous',88],['Stop',86],['Next',87],['Play',126],['Pause',127],['Info',165],['HDMI 1',243],['HDMI 2',244],['HDMI 3',245],['TV',170],['Recent',187],['Captions',175],['Settings',176],['Wake',224],['Sleep',223]].map(([t,k])=>k===223?button('turnOff',t):keyBtn(k,t)).join('')+'</div><div class="card">'+item('timer','timer','Sleep timer')+item('preview','screen','Live preview')+'</div>');
 case 'volume':{
 const v=tv.volume>=0?tv.volume:hub.volume;
 show(id,'Volume',(hub.connected?`<label>TV volume <output id="level">${v}%</output><input type="range" min="0" max="100" value="${v}" id="slider"></label>`:'')+'<div class="grid3">'+keyBtn(25,'Lower')+keyBtn(164,'Mute')+keyBtn(24,'Raise')+'</div>');
 if($('slider')){$('slider').oninput=e=>$('level').textContent=e.target.value+'%';$('slider').onchange=e=>cmd('volume',e.target.value)}return}
 case 'touch':case 'gyro':return pointer(id);
 default:features(id,el)
 }
});
function pointer(kind){
 const gyro=kind==='gyro',cursor=!!(hub.connected&&hub.guard&&hub.overlay);
 if(gyro&&cursor&&R.canTilt())return airPointer();
 if(gyro&&!R.canTilt())return toast('No gyroscope on this phone. Try Touchpad.');
 show(kind,gyro?'Gyro':'Touchpad',`<div class="card" id="surface">${icon(gyro?'gyro':'hand')}<h2>${gyro?'Hold to move':cursor?'Slide to move':'Swipe to navigate'}</h2><p>${gyro?'Tilt your phone while holding here. Release to stop.':'Tap to select. Press and hold for options.'}</p></div>`+
 (!cursor?'<small>Using directional keys. Enable pointer access in Settings for a free-moving cursor.</small>':'')+
 '<div class="grid3">'+keyBtn(4,'Back')+(cursor?button('center','Center'):keyBtn(3,'Home'))+(cursor&&gyro?button('click','Click','main'):keyBtn(23,'OK'))+'</div>',true);
 const surface=$('surface');let point,delay,speed=pref('speed',1);
 function end(e){
  clearTimeout(delay);surface.classList.remove('pressed');
  if(!point)return;
  if(gyro){R.gyro(false,false,1);if(cursor)cmd('hide')}
  else if(!point.moved&&e?.type==='pointerup'){if(cursor)cmd('tap');else send(23)}
  if(point.held)send(23,2);point=null
 }
 closeAction=()=>{end();if(cursor)cmd('hide')};
 surface.onpointerdown=e=>{
  if(point)return;surface.setPointerCapture(e.pointerId);haptic();surface.classList.add('pressed');point={x:e.clientX,y:e.clientY,dx:0,dy:0};
  if(gyro)R.gyro(true,cursor,speed);
  else delay=setTimeout(()=>{if(point&&!point.moved){haptic();point.moved=true;if(cursor)cmd('hold_options');else{point.held=true;send(23,1)}}},600)
 };
 surface.onpointermove=e=>{
  if(gyro||!point)return;
  point.dx+=e.clientX-point.x;point.dy+=e.clientY-point.y;point.x=e.clientX;point.y=e.clientY;
  const {dx,dy}=point;if(!point.moved&&Math.hypot(dx,dy)<5)return;
  point.moved=true;
  if(cursor)R.move(dx*3*speed,dy*3*speed);
  else if(Math.max(Math.abs(dx),Math.abs(dy))>32)send(Math.abs(dx)>Math.abs(dy)?dx<0?21:22:dy<0?19:20);else return;
  point.dx=point.dy=0
 };
 surface.onlostpointercapture=surface.onpointercancel=surface.onpointerup=end;
}

function airPointer(){
 show('air','Motion pointer',
  '<div class="bar"><span id="airState">Tracking</span><button class="quiet" id="airPause">Pause</button></div>'+
  '<button class="card" id="airPad">'+icon('gyro')+'<strong>Tap to select</strong><small>Point the top of your phone at the TV. Turn your wrist to aim. Hold here to reposition without moving the pointer.</small></button>'+
  '<label>Pointer speed <output id="airLevel"></output><input id="airSpeed" type="range" min=".35" max="2.5" step=".05"></label>'+
  '<div class="grid3">'+keyBtn(4,'Back')+'<button id="airCenter">Center</button>'+button('airOptions','Options')+'</div>',true);
 const pad=$('airPad'),slider=$('airSpeed');
 let paused=false,held=null,start=0,resume;
 slider.value=pref('speed',1);
 function track(){
  if(sheet!=='air')return;
  const moving=!paused&&held===null&&!document.hidden;
  R.gyro(moving,true,+slider.value);
  $('airState').textContent=paused?'Paused':moving?'Tracking':'Pointer locked';
  $('airPause').textContent=paused?'Resume':'Pause';
  $('airLevel').textContent=(+slider.value).toFixed(2)+'×';
 }
 slider.oninput=()=>{save('speed',+slider.value);track()};
 $('airPause').onclick=()=>{paused=!paused;track()};
 $('airCenter').onclick=()=>{cmd('center');haptic()};
 pad.onpointerdown=e=>{
  if(held!==null)return;
  clearTimeout(resume);held=e.pointerId;start=performance.now();
  pad.setPointerCapture(held);track();
 };
 function release(e){
  if(held!==e.pointerId)return;
  held=null;
  if(e.type==='pointerup'&&performance.now()-start<350){cmd('tap');haptic()}
  resume=setTimeout(track,140);
 }
 pad.onpointerup=pad.onpointercancel=pad.onlostpointercapture=release;
 pad.onclick=e=>{if(e.detail===0&&performance.now()-start>650)cmd('tap')};
 const visibility=()=>{if(document.hidden){paused=true;held=null}track()};
 document.addEventListener('visibilitychange',visibility);
 closeAction=()=>{clearTimeout(resume);document.removeEventListener('visibilitychange',visibility);R.gyro(false,false,1);if(hub.connected)cmd('hide')};
 cmd('center');track()
}
