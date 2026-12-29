'use strict';
let wantAudio=false,mode='',cleanupTouch,holdTimer,heldId,wallKey='',guideTitle='';
const okButton=document.querySelector('.wheel .ok');
function modeOff(){
 if(mode==='gyro'){R.gyro(false,false,1);if(hub.connected)cmd('hide')}
 if(cleanupTouch){cleanupTouch();cleanupTouch=null}
 clearTimeout(holdTimer);heldId=null;mode='';
 $('padZone').hidden=true;
 document.querySelector('.deck').classList.remove('touching');
 okButton.textContent='OK';okButton.dataset.key='23';
 document.querySelectorAll('#modes button').forEach(b=>b.setAttribute('aria-checked','false'));
}
function changeMode(next){
 const old=mode;modeOff();if(old===next)return;
 if(next==='gyro'){
  if(!R.canTilt())return toast('Gyroscope unavailable');
  if(!hub.connected)return toast('Waiting for BRAVIA Link to connect.');
  if(!cursorAllowed()||!hub.overlay)return toast('Check pointer access in Settings → Permissions.');
  if(!hub.guard)return toast('The TV pointer is starting. Try again in a moment.');
  delete okButton.dataset.key;okButton.textContent='Click';
  cmd('center');R.gyro(true,true,pref('speed',1))
 }else{
  $('padZone').hidden=false;
  $('padZone').innerHTML=icon('hand')+'<strong>'+(hub.guard&&hub.overlay?'Slide to move':'Swipe to navigate')+'</strong><small>Tap to select · Hold for options</small>';
  document.querySelector('.deck').classList.add('touching');touchSurface()
 }
 mode=next;document.querySelector('#modes [data-action="'+next+'"]').setAttribute('aria-checked','true')
}
okButton.onpointerdown=e=>{
 if(mode!=='gyro'||heldId!=null)return;
 e.preventDefault();heldId=e.pointerId;okButton.setPointerCapture(heldId);
 R.gyro(false,false,1);
 holdTimer=setTimeout(()=>{holdTimer=null;haptic();cmd('hold_options')},500)
};
okButton.onpointerup=okButton.onpointercancel=okButton.onlostpointercapture=e=>{
 if(heldId!==e.pointerId)return;
 heldId=null;
 if(holdTimer&&e.type==='pointerup'){haptic();cmd('tap')}
 clearTimeout(holdTimer);if(mode==='gyro')R.gyro(true,true,pref('speed',1))
};
okButton.onclick=e=>{if(mode==='gyro'&&e.detail===0&&e.isTrusted&&!(e instanceof PointerEvent))cmd('tap')};
document.addEventListener('visibilitychange',()=>{if(document.hidden)modeOff()});
function wallStudio(){
 if(!hub.connected){wallKey='';$('walls').innerHTML='<h1>Wallpapers</h1>'+missing();return}
 const key=JSON.stringify([hub.images,hub.wp_on,hub.wp_rot,hub.wp_dim,hub.wp_shuf]);
 if(key===wallKey)return;
 wallKey=key;wallpapers();
 const first=$('thumb0');
 if(first)first.onload=()=>{const hero=document.querySelector('.wallHero');if(hero)hero.style.backgroundImage='linear-gradient(90deg,#101c31ee,#101c3133),url("'+first.src+'")'};
 $('enabled').onchange=()=>{if($('enabled').checked&&!+$('rotation').value)$('rotation').value=30};
}
function guideKey(){return 'guide:'+JSON.stringify([hub.source,hub.title,hub.imdb])}
function renderGuide(){
 if(!hub.connected&&!$('panel').hidden)closePreview();
 const saved=hub.title?pref(guideKey(),{}):{},age=saved.age||hub.age||'';
 $('adultWarning').hidden=!hub.title||!/^18\+?$|^NC-17$|^R18\+$/i.test(age);
 $('rating').textContent=age;
 if($('previewGuide'))$('previewGuide').textContent='Parental guide · '+(hub.title||'No title');
}
function guideSearch(){
 return '<label>Movie or episode<input id="guideQuery" type="search" maxlength="300" placeholder="Title, year or episode" value="'+esc(guideTitle==='Title unknown'?'':guideTitle.slice(0,300))+'"></label>'+button('sceneLookup','List scenes with Gemini','main wide')+button('guide','Search Google instead','quiet wide')+
 '<small>Gemini uses your personal key and sends the title to Google. Charges may apply. Only cited lines are shown.</small>'+button('clearKey','Clear session key','quiet')
}
function showGuide(){
 const key=guideKey(),saved=pref(key,{});
 guideTitle=hub.title||'';
 if(!guideTitle||guideTitle==='Title unknown'){
  show('guideInfo','Parental guide','<p>Enter a title to look up nudity and scene details.</p>'+guideSearch()+(!hub.access?button('permissions','TV permissions'):''));
  return
 }
 const severity=saved.nudity||hub.nudity||'Unknown',scenes=saved.scenes||hub.scenes||'';
 show('guideInfo','Parental guide','<small>'+esc(hub.source||'Now playing')+'</small><h2>'+esc(guideTitle)+'</h2><strong>Nudity · '+esc(severity)+'</strong><p class="sceneText">'+esc(scenes||'Search Google for nudity ratings and scene descriptions.')+'</p>'+
 guideSearch()+
 '<details><summary>Save personal notes for this title</summary><label>Rating<input id="ageNote" maxlength="16"></label><label>Nudity<select id="severity">'+['Unknown','None','Mild','Moderate','Severe'].map(v=>'<option>'+v+'</option>').join('')+'</select></label><label>Scenes<textarea rows="5" id="notes" maxlength="5000"></textarea></label><button id="saveNotes">Save on phone</button></details>');
 $('ageNote').value=saved.age||hub.age||'';$('severity').value=severity;$('notes').value=scenes;
 $('saveNotes').onclick=()=>{save(key,{age:$('ageNote').value.trim(),nudity:$('severity').value,scenes:$('notes').value.trim()});hide();renderGuide()}
}
function openPreview(){
 hide();page('remote');modeOff();
 $('panel').hidden=false;
 $('panel').innerHTML='<div class="bar"><strong>Live preview</strong>'+button('endPreview','Close')+'</div><img id="frame" hidden alt="TV preview"><small id="liveState"></small><div id="begin" class="stack">'+button('beginLive','Share picture','main')+'<button id="startAudio">Share picture and TV audio</button><small>Approve on the TV. Some apps block picture or audio.</small></div><div class="stack" hidden id="liveButtons"><div class="grid3">'+keyBtn(4,'Back')+keyBtn(85,'Play / pause')+keyBtn(3,'Home')+'</div><div class="grid2"><button id="expand">Fullscreen</button><button id="listen">Audio off</button>'+button('dimLive','Dim TV')+button('restore','Restore picture')+'</div><div id="panelOff">'+button('offLive','Picture off','wide')+'</div></div><button id="previewGuide" data-action="showGuide"></button>';
 $('startAudio').onclick=()=>{
  if(hub.recordAudio===false)return toast('Enable Preview audio in Settings → Permissions, or share just the picture.');
  wantAudio=true;req('preview',{action:'startAudio'})
 };
 $('expand').onclick=()=>{$('panel').classList.add('cinema')};
 $('frame').onclick=()=>$('panel').classList.toggle('cinema');
 $('listen').onclick=()=>R.listen(!R.listening());
 renderGuide();refreshSheet()
}
function previewState(live,wait){
 if(live&&hub.audio&&wantAudio){wantAudio=false;R.listen(true)}
 if(!live)$('panel').classList.remove('cinema');
 $('listen').disabled=!hub.audio;
 $('listen').textContent=hub.audio?(R.listening()?'Mute phone':'Listen on phone'):'No audio shared';
}
function closePreview(){
 if(hub.connected)req('preview',{action:'stop'});
 wantAudio=false;R.listen(false);$('panel').hidden=true;$('panel').classList.remove('cinema');$('panel').replaceChildren()
}

let transferBusy=false,transferText='';
function fileSheet(){
 if(!hub.connected&&!transferBusy)return show('offline','Connect BRAVIA Link',missing());
 show('files','Send file to TV','<div class="card inset"><small>Destination</small><h2>'+esc(tv.name||'Paired TV')+'</h2><p>Downloads / BRAVIA</p></div><p id="fileProgress"></p><div id="fileAction"></div><small>Choose a file to send immediately. Keep this app open until delivery finishes. Files are saved without opening or installing them.</small>');
 displayTransfer()
}
function displayTransfer(){
 if(sheet!=='files')return;
 $('fileProgress').textContent=transferText||'Photos, documents, videos, APKs or other files.';
 $('fileAction').innerHTML=transferBusy?button('stopTransfer','Cancel transfer','danger wide'):button('chooseFile','Choose file','main wide')
}
window.transferStatus=(text,busy)=>{
 transferText=text;transferBusy=busy;displayTransfer();if(!busy&&sheet!=='files')toast(text)
};

function installerVersion(){
 if(!$('installedLink'))return;
 const version=hub.connected?hub.linkVersion:'';
 $('installedLink').textContent=version?'Connected · BRAVIA Link '+version:hub.connected?'Earlier receiver · Use the browser link once':'First install · Use the browser link';
 $('sendLink').hidden=!version;
 $('sendLink').textContent=version==='3.19'?'Reinstall receiver':'Update receiver';
 $('openLink').hidden=!ready()||!$('linkAddress').textContent;
}
function installerSheet(){
 show('installer','TV receiver',
  '<div class="card inset"><small>Included with this phone app</small><h2>BRAVIA Link 3.19</h2><p id="installedLink"></p></div>'+
  accessNotice()+'<button class="main wide" id="sendLink" hidden>Update receiver</button>'+
  '<strong>Install over home Wi-Fi</strong><small>Use only on trusted Wi-Fi. This temporary HTTP link shares the receiver APK alone. Do not uninstall the existing receiver.</small>'+
  '<button id="hostLink">Create 5-minute link</button><strong id="linkAddress" style="overflow-wrap:anywhere"></strong><button id="openLink" class="main" hidden>Open on TV</button><p aria-live="polite" id="linkStatus"></p>'+
  '<small>Enter the link manually if the TV does not open it. Choose Download receiver, open the APK and review Android’s prompt. After installation, choose Start installed receiver in the TV browser if needed. Close this sheet to stop sharing.</small>');
 installerVersion();
 $('hostLink').onclick=()=>{R.receiver('host');$('linkStatus').textContent='Starting…'};
 $('openLink').onclick=()=>R.receiver('open');
 $('sendLink').onclick=()=>{
  beginUpdateAccess();R.receiver('update');installerStatus('','Sending signed receiver…');$('sendLink').disabled=true;
 };
 closeAction=()=>{accessUpdate=null;R.receiver('stop')}
}
window.installerStatus=(url,message)=>{
 if(sheet!=='installer')return;
 $('sendLink').disabled=false;$('linkAddress').textContent=url;$('linkStatus').textContent=message;
 $('hostLink').textContent=url?'Replace link':'Create 5-minute link';installerVersion()
}

window.mobileReady=()=>{if(sheet==='away')hide();page('remote');toast('Try the remote over mobile data for two minutes.')};
window.mobileResult=text=>{
 const label=$('mobileResult');
 if(sheet==='away'&&!label)hide();
 if(!label)return toast(text);
 label.textContent=text;
 document.querySelector('[data-action="testMobile"]').disabled=false
};
