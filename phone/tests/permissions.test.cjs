const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const vm=require('node:vm');
const code=fs.readFileSync(path.join(__dirname,'../app/src/main/assets/access.js'),'utf8');

function harness(){
    const calls=[],preferences={};
    const c={
        window:{},hub:{connected:true,recordAudio:false,tvAlertRuntime:true,tvAlerts:true,photos:true,
            overlay:true,access:true,guard:false,usage:true,installUpdates:true,screenWake:false,
            linkInstalledAt:10,linkVersion:'3.24'},
        tv:{phase:'search',saved:false},sheet:'',
        button:(id,label)=>id+' '+label,item:(id,_icon,title,desc)=>id+' '+title+' '+desc,
        group:(label,html)=>label+' '+html,show:(id,_title,html)=>{c.sheet=id;c.html=html},
        hide:()=>c.sheet='',page:()=>{},toast:()=>{},refreshSheet:()=>{},
        save:(k,v)=>preferences[k]=v,pref:k=>preferences[k],
        req:(op,params)=>calls.push(op+' '+params.action),features:name=>calls.push(name),
        installerStatus:(_url,message)=>calls.push(message),
        R:{phoneAccess:v=>calls.push('phone '+v),alertsEnabled:()=>false}
    };
    vm.createContext(c);vm.runInContext(code,c);return {c,calls};
}
test('First launch explains prompts once and waits for Continue',()=>{
    const {c,calls}=harness();c.firstAccessNotice();
    assert.match(c.html,/What installation allows/);assert.deepEqual(calls,[]);
    c.manageAccess('startSetup');assert.deepEqual(calls,['phone true']);
    c.firstAccessNotice();assert.equal(c.sheet,'');
});
test('Saved pairings skip setup and offline phones retain Android settings',()=>{
    const {c,calls}=harness();c.tv.saved=true;c.firstAccessNotice();assert.equal(c.sheet,'');
    c.hub={};assert.match(c.permissionList(),/phoneDetails/);
    c.manageAccess('phoneDetails');c.manageAccess('permission-guard');assert.deepEqual(calls,['phone false']);
});
test('TV special grants stay editable and ordinary grants open app details',()=>{
    const {c,calls}=harness();
    c.manageAccess('permission-overlay');c.manageAccess('permission-guard');c.manageAccess('permission-photos');
    c.manageAccess('permission-audio');c.manageAccess('permission-screenWake');c.manageAccess('permission-unknown');
    assert.deepEqual(calls,['settings overlay','settings guard','settings appDetails','settings audio','settings appDetails']);
    assert.match(c.permissionList(),/Preview audio Off/);
    c.hub.recordAudio=true;assert.match(c.permissionList(),/Preview audio Allowed/);
    assert.doesNotMatch(c.permissionList(),/runtimeTV/);
});
test('Updating with missing permissions only changes the inline status, never opens setup',()=>{
    const {c,calls}=harness();c.sheet='installer';c.beginUpdateAccess();c.checkUpdateAccess();
    assert.deepEqual(calls,[]);
    c.hub.guidedAccess=true;
    c.hub.linkInstalledAt=20;c.checkUpdateAccess();c.checkUpdateAccess();
    assert.deepEqual(calls,['Receiver updated. You can review access in Settings → Permissions.']);
    assert.equal(c.sheet,'installer');
});
test('Returning on mobile data after an update never requests missing grants',()=>{
    const {c,calls}=harness();c.hub.guidedAccess=true;c.beginUpdateAccess();
    c.hub.connected=false;c.checkUpdateAccess();
    c.hub.connected=true;c.hub.linkInstalledAt++;c.checkUpdateAccess();
    assert.deepEqual(calls,[]);assert.equal(c.sheet,'');
    c.manageAccess('runtimeTV');assert.deepEqual(calls,['settings setup']);
});
test('A service rebinding after an update is still shown as enabled',()=>{
    const {c,calls}=harness();Object.assign(c.hub,{guardEnabled:true,guard:false,guidedAccess:true,recordAudio:true});
    assert.match(c.permissionList(),/Accessibility Allowed/);
    assert.doesNotMatch(c.permissionList(),/Set up TV access/);
    c.hub.guardEnabled=false;assert.match(c.permissionList(),/Accessibility Off/);
    assert.deepEqual(calls,[]);
});
test('Updates skip prompts when all ordinary permissions are allowed',()=>{
    const {c,calls}=harness();c.hub.recordAudio=true;c.beginUpdateAccess();c.hub.linkInstalledAt++;
    c.checkUpdateAccess();assert.deepEqual(calls,[]);
});
test('Old receiver gets an update option and no unsupported special operations',()=>{
    const {c,calls}=harness();c.hub={connected:true,guard:false,photos:true};
    assert.match(c.permissionList(),/Update receiver/);
    c.manageAccess('permission-photos');c.manageAccess('permission-audio');assert.deepEqual(calls,[]);
});
test('Developer setup goes to a paired TV, never to an older receiver or an offline TV',()=>{
    const {c,calls}=harness();c.manageAccess('tvDeveloper');
    assert.deepEqual(calls,[]);
    c.hub.guidedAccess=true;assert.match(c.permissionList(),/TV developer options/);
    c.manageAccess('tvDeveloper');assert.deepEqual(calls,['settings developer']);
    c.hub.connected=false;c.manageAccess('tvDeveloper');assert.equal(calls.length,1);
});
test('Guided setup offers the correct accessibility service and stops when allowed',()=>{
    const {c,calls}=harness();c.hub.recordAudio=true;c.hub.guidedAccess=true;
    assert.match(c.permissionList(),/BRAVIA Link Cursor & Lock/);
    assert.match(c.permissionList(),/Set up TV access/);
    c.hub.guard=true;assert.doesNotMatch(c.permissionList(),/Set up TV access/);
    c.beginUpdateAccess();c.hub.linkInstalledAt++;c.checkUpdateAccess();assert.deepEqual(calls,[]);
});
test('Gyro never opens Permissions while disconnected, denied or rebinding',()=>{
    const {c,calls}=harness();
    const element={dataset:{},classList:{remove(){}},setAttribute(){},addEventListener(){}};
    c.document={querySelector:()=>element,querySelectorAll:()=>[],addEventListener(){}};
    c.$=()=>element;c.clearTimeout=clearTimeout;
    c.R.canTilt=()=>true;c.R.gyro=on=>calls.push(on);
    c.cmd=action=>calls.push(action);
    vm.runInContext(fs.readFileSync(path.join(__dirname,'../app/src/main/assets/studio.js'),'utf8'),c);
    c.hub.connected=false;c.changeMode('gyro');
    c.hub.connected=true;c.changeMode('gyro');
    c.hub.guardEnabled=true;c.changeMode('gyro');
    c.hub.guard=true;c.hub.overlay=false;c.changeMode('gyro');
    assert.equal(c.sheet,'');assert.deepEqual(calls,[]);
    c.hub.overlay=true;c.changeMode('gyro');
    assert.equal(element.textContent,'Click');
    c.changeMode('gyro');assert.equal(element.textContent,'OK');
    assert.deepEqual(calls,['center',true,false,'hide']);
});
