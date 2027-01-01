const test=require('node:test'),assert=require('node:assert/strict');
const fs=require('node:fs'),vm=require('node:vm'),path=require('node:path');
const source=name=>fs.readFileSync(path.join(__dirname,'../app/src/main/assets/'+name+'.js'),'utf8');
function setup(){
 const calls=[],nodes={},events={},timers=new Map();let serial=0;
 const ok={dataset:{key:'23'},setPointerCapture(){},setAttribute(){},classList:{add(){},remove(){}},
  addEventListener(k,fn){events[k]=fn}};
 const $=id=>nodes[id]??=( {hidden:false,disabled:false,classList:ok.classList,insertAdjacentHTML(){}} );
 const c=vm.createContext({window:{},performance:{now:()=>1000},$,activeKey:null,
  document:{hidden:false,querySelector:()=>ok,querySelectorAll:()=>[],addEventListener(){}},
  setTimeout:fn=>{timers.set(++serial,fn);return serial},clearTimeout:id=>timers.delete(id),
  hub:{connected:true,guard:true,overlay:true,preview:'off'},tv:{linkOnly:false},sheet:'',screen:'remote',
  R:{gyro:v=>calls.push(v),canTilt:()=>true,previewOK:()=>calls.push('OK')},
  cmd:v=>calls.push(v),send:v=>calls.push(v),cursorAllowed:()=>true,ready:()=>true,
  haptic(){},dialTimer(){},pref:()=>1,hide(){},page(){},button(){},keyBtn(){},refreshSheet(){},toast(){},
  req:(op,attr)=>calls.push(attr.action)
 });
 const remote=source('remote');
 vm.runInContext(remote.slice(remote.indexOf('function repeat('),remote.indexOf('const holdable=')),c);
 vm.runInContext(source('studio'),c);
 const e=(type,x=10,id=1)=>({type,pointerId:id,isPrimary:true,button:0,preventDefault(){},clientX:x,clientY:10});
 const fire=(name,x,id)=>events[name](e(name,x,id));
 return {c,calls,ok,fire,e,$,timers};
}
test('Normal OK then Gyro supports repeated clicks, releases the sensor and never duplicates',()=>{
 const {c,calls,ok,fire,e}=setup();
 c.repeat(ok,e('pointerdown'));ok.onpointerup(e('pointerup'));
 c.changeMode('gyro');
 for(let i=0;i<2;i++){fire('pointerdown');fire('pointerup');fire('lostpointercapture');fire('click')}
 assert.deepEqual(calls,[23,'center',true,false,'tap',true,false,'tap',true]);
});
test('Gyro ignores cancelled presses and drags, and sends a hold without a tap',()=>{
 const {c,calls,fire,timers}=setup();c.changeMode('gyro');
 fire('pointerdown');fire('pointercancel');fire('pointerup');
 fire('pointerdown');fire('pointermove',45);fire('pointerup');
 fire('pointerdown');fire('pointerup',10,2);[...timers.values()].at(-1)();fire('pointerup');
 assert.deepEqual(calls.filter(v=>typeof v==='string'),['center','hold_options']);
 assert.equal(calls.at(-1),true);
});
test('Only one foreground tap can forward OK to the same pending screen sharing prompt',()=>{
 const {c,calls,$}=setup();
 const result={preview:'waiting',previewPrompt:true,previewRequest:'one'};
 c.openPreview();c.previewReply({...result,action:'start'});
 assert.equal(c.canConfirmPreview(),true);assert.deepEqual(calls,[]);
 $('previewOK').onclick();$('previewOK').onclick();assert.deepEqual(calls,['checkPrompt']);
 c.previewReply({...result,action:'checkPrompt',ref:'one'});
 $('previewOK').onclick();assert.deepEqual(calls,['checkPrompt','OK']);
});
test('Never forward OK to a stale, hidden, expired or different prompt or via Link-only',()=>{
 for(const how of ['stale','hidden','unavailable','expired','linkOnly','inactive','delayed']){
  const {c,calls,$}=setup();
  const result={preview:'waiting',previewPrompt:true,previewRequest:'one'};
  c.openPreview();c.previewReply({...result,action:'startAudio'});
  $('previewOK').onclick();
  if(how==='hidden')c.document.hidden=true;
  if(how==='stale')result.previewRequest='two';
  if(how==='unavailable')result.previewPrompt=false;
  if(how==='expired')result.preview='off';
  if(how==='linkOnly')c.tv.linkOnly=true;
  if(how==='inactive')$('panel').hidden=true;
  if(how==='delayed')c.performance.now=()=>9999;
  c.previewReply({...result,action:'checkPrompt',ref:'one'});
  assert.deepEqual(calls,['checkPrompt'],how);
 }
});
