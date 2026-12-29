// Run with node --test phone/tests/power.test.cjs. Use a fake WebView bridge, no hardware.
const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const vm=require('node:vm');
const js=fs.readFileSync(path.join(__dirname,'../app/src/main/assets/features.js'),'utf8');

function remote(){
    let now=100000;
    const calls=[];
    const c={
        window:{},Date:{now:()=>now},hub:{connected:true,canDeepOff:true,standbyAccess:true,standbyRestricted:true},
        tv:{phase:'ready',awake:true},sheet:'',ready:()=>c.tv.phase==='ready',hasIR:true,
        button:(_,title)=>title,item:(_id,_icon,title)=>title,
        show:(id,_title,html)=>{c.sheet=id;c.html=html;},hide:()=>c.sheet='',
        setHTML:(_,html)=>c.html=html,$:()=>({}),toast:()=>{},
        req:(op,data)=>calls.push({op,...data}),send:key=>calls.push({key}),
        R:{infraredPower:toggle=>calls.push({toggle})}
    };
    vm.createContext(c);
    vm.runInContext(js.slice(js.indexOf('function features('),js.indexOf('let editId=')),c);
    return {c,calls,go:id=>c.features(id,{}),reply:c.window.response,advance:ms=>{now+=ms;}};
}

test('Deep turnoff needs confirmation and the matching live TV response',()=>{
    const {go,reply,calls}=remote();
    go('deepOff');
    assert.deepEqual(calls,[]);
    go('confirmDeep');
    go('confirmDeep');
    assert.equal(calls.length,1);
    assert.equal(calls[0].op,'deepOff');
    const answer={...calls[0],armed:true};
    reply({...answer,ref:'old'});
    assert.equal(calls.length,1);
    reply(answer);
    reply(answer);
    assert.deepEqual(calls.slice(1),[{key:26}]);
});
for(const action of ['cancelled','late','asleep','offline']){
    test('Skip the power toggle when the request or TV is '+action,()=>{
        const {go,c,advance,reply,calls}=remote();
        go('deepOff');go('confirmDeep');
        if(action==='cancelled')c.hide();
        if(action==='late')advance(9000);
        if(action==='asleep')c.tv.awake=false;
        if(action==='offline')c.tv.phase='retry';
        reply({...calls[0],armed:true});
        assert.equal(calls.length,1);
    });
}
test('IR works offline, suppresses double taps and sends no network key',()=>{
    const {go,c,advance,calls}=remote();
    c.tv.phase='retry';c.hub.connected=false;
    go('irToggle');go('irToggle');
    advance(2000);go('irOn');
    assert.deepEqual(calls,[{toggle:true},{toggle:false}]);
    c.hasIR=false;go('powerOptions');
    assert.doesNotMatch(c.html,/Infrared power/);
});
test('Standby screen reflects Android power policy',()=>{
    const {c}=remote();
    c.renderStandbyOptions();assert.match(c.html,/Restricted/);
    c.hub.standbyRestricted=false;c.renderStandbyOptions();assert.match(c.html,/· On/);
});
