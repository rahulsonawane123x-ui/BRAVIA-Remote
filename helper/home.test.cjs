const {test}=require('node:test');
const assert=require('node:assert/strict');
const net=require('node:net');
const crypto=require('node:crypto');
const {server,magic,privateIp}=require('./home.cjs');
const cfg={bind:'10.0.0.1',tv:'10.0.0.2',lan:'10.0.0.3',secret:crypto.randomBytes(32).toString('hex'),mac:'02:00:00:00:00:01'};
test('private addresses and wake packet',()=>{
 for(const ip of ['8.8.8.8','0.0.0.0','127.0.0.1','100.128.0.1','100.63.0.1','1.2.3.256'])assert.equal(privateIp(ip),false);
 assert.equal(privateIp('100.64.1.2'),true);
 const p=magic(cfg.mac);
 assert.equal(p.length,102);
 assert.equal(p.toString('hex'),'ff'.repeat(6)+'020000000001'.repeat(16));
 assert.throws(()=>magic('ff:ff:ff:ff:ff:ff'));
 assert.throws(()=>server({...cfg,bind:'0.0.0.0'}));
});
function request(s,op,key=cfg.secret){
 return new Promise((resolve,reject)=>{
  const c=net.connect(s.address().port,'127.0.0.1');let input=Buffer.alloc(0),sent=false;
  c.setTimeout(2500,()=>c.destroy(Error('Timed out')));
  c.on('error',reject);
  c.on('data',data=>{
   input=Buffer.concat([input,data]);
   if(!sent&&input.length===32){
    const auth=crypto.createHmac('sha256',Buffer.from(key,'hex')).update(input).update(Buffer.from([op])).digest();
    input=Buffer.alloc(0);sent=true;c.write(Buffer.from([op]));c.write(auth);
   }
  });
  c.on('close',()=>resolve(input[0]));
 });
}
test('reject wrong keys, reject unknown operations, acknowledge and rate-limit wake',async t=>{
 let count=0;
 const s=server(cfg,(_,done)=>{count++;done(true)});
 await new Promise(r=>s.listen(0,'127.0.0.1',r));t.after(()=>s.close());
 assert.equal(await request(s,3,'00'.repeat(32)),undefined);
 assert.equal(await request(s,4),undefined);
 assert.equal(await request(s,0),1);
 assert.equal(count,0);
 assert.equal(await request(s,3),1);
 assert.equal(await request(s,3),2);
 assert.equal(count,1);
});
