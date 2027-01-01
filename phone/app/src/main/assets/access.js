'use strict';
// Android owns grants. The WebView never treats a click as approval.
const accessNotice=()=>'<div class="card inset accessNote"><strong>What installation allows</strong>'+
 '<p>Android automatically allows basic network access, device discovery and background service startup. The phone can vibrate and send infrared. The TV can adjust volume and request standby access.</p>'+
 '<p>Android may ask about notifications, TV photos and playback audio. Special access needs separate approval. Screen sharing asks every time.</p>'+
 '<small>Change access later in Settings → Permissions.</small></div>';
const hasTVSetup=()=>typeof hub.recordAudio==='boolean';
const cursorAllowed=()=>hub.guardEnabled??hub.guard;
const tvOptions=()=>[
 ['photos','TV photos','Import wallpapers',hub.photos],
 ['audio','Preview audio','Capture supported TV playback',hub.recordAudio],
 ['tvAlerts','TV notifications','Show receiver notifications',hub.tvAlerts],
 ['guard','Accessibility','BRAVIA Link Cursor & Lock',cursorAllowed()],
 ['overlay','Display over other apps','Show the pointer',hub.overlay],
 ['usage','Usage access','Show viewing history',hub.usage],
 ['media','Notification access','Read what’s playing',hub.access],
 ['installUpdates','Install unknown apps','Receiver updates from this phone',hub.installUpdates],
 ['screenWake','Turn screen on','Extra wake method if supported',hub.screenWake]
].filter(row=>typeof row[3]==='boolean');
function runtimeRows(){
 return tvOptions().filter(([key,,,on])=>!on&&(['photos','audio'].includes(key)||(key==='tvAlerts'&&hub.tvAlertRuntime)));
}
function phoneAlerts(){return typeof R.alertsEnabled==='function'&&R.alertsEnabled()}
function grantRow(action,title,info,allowed){
 return item(action,allowed?'check':'settings',title,(allowed?'Allowed':'Off')+' · '+info);
}
function permissionList(){
 let result=group('This phone',
  grantRow('phoneNotices','Notifications','TV and family alerts',phoneAlerts())+
  item('phoneDetails','settings','Android app settings','Network, battery and permission controls'));
 if(!hub.connected)return result+group('Your TV',item('installer','tv','BRAVIA Link offline','Connect the TV to review its permissions'));
 const rows=tvOptions();
 const setup=hasTVSetup()&&(runtimeRows().length>0||hub.guidedAccess&&!cursorAllowed())?button('runtimeTV','Set up TV access','main wide'):'';
 result+=group('Your TV',rows.map(([key,title,desc,on])=>grantRow('permission-'+key,title,desc,on)).join('')+
  (hasTVSetup()?item('tvDetails','tv','TV app settings','Manage BRAVIA Link on your TV'):item('installer','tv','Update receiver','See audio and installation permissions')));
 const advanced=hub.guidedAccess?group('Advanced',item('tvDeveloper','settings','TV developer options','Optional for setup with a trusted computer')):'';
 return result+setup+advanced+'<p class="accessFoot">Screen sharing needs your approval for each session. Android manages basic permissions automatically.</p>';
}
function firstAccessNotice(){
 if(pref('installNotice',false)||sheet||tv.saved||tv.phase!=='search')return;
 save('installNotice',true);
 show('installNotice','Set up BRAVIA Remote',accessNotice()+
  button('startSetup',phoneAlerts()?'Continue':'Continue and request alerts','main wide')+
  button('close','Set up later','quiet'));
}
function manageAccess(id){
 if(id==='permissions'){
  show(id,'Permissions','<small>Tap an item to allow or change it. TV settings open on your TV.</small><div id="grants"></div>',true);
  refreshSheet();return true;
 }
 if(id==='startSetup'){hide();if(!phoneAlerts())R.phoneAccess(true);return true}
 if(id==='phoneNotices'||id==='phoneDetails'){R.phoneAccess(id==='phoneNotices');return true}
 if(id==='tvDetails'||id==='runtimeTV'||id==='tvDeveloper'||id.startsWith('permission-')){
  if(!hub.connected){toast('Wait for BRAVIA Link to connect.');return true}
  if(id==='tvDeveloper'&&!hub.guidedAccess){toast('Update the TV receiver first.');return true}
  let action=id==='tvDeveloper'?'developer':id==='runtimeTV'?'setup':id==='tvDetails'?'appDetails':id.slice(11);
  if(id.startsWith('permission-')){
   const row=tvOptions().find(r=>r[0]===action);
   if(!row){toast('Update BRAVIA Link to manage this setting.');return true}
   if(action==='screenWake'||(row[3]&&['photos','audio','tvAlerts'].includes(action))||
      (action==='tvAlerts'&&!hub.tvAlertRuntime))action='appDetails';
  }
  if(!hasTVSetup()&&action==='appDetails'){toast('Open TV Settings → Apps → BRAVIA Link.');return true}
  hide();page('remote');req('settings',{action});toast('Review access on your TV.');return true;
 }
 return false;
}
window.accessChanged=()=>{if(sheet==='permissions')refreshSheet()};
let accessUpdate=null;
function beginUpdateAccess(){
 accessUpdate={version:hub.linkVersion,installed:hub.linkInstalledAt,until:Date.now()+300000};
}
function checkUpdateAccess(){
 if(!accessUpdate)return;
 if(Date.now()>accessUpdate.until){accessUpdate=null;return}
 if(!hub.connected||hub.linkVersion!=='3.21'||!hub.linkInstalledAt||
    (accessUpdate.version===hub.linkVersion&&accessUpdate.installed===hub.linkInstalledAt))return;
 accessUpdate=null;
 if(sheet==='installer')installerStatus('','Receiver updated. You can review access in Settings → Permissions.');
}
