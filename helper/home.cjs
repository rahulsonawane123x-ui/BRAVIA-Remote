'use strict';
// One private endpoint, fixed destination and two pinned TV protocols. No HTTP or shell commands.
const fs = require('node:fs');
const net = require('node:net');
const udp = require('node:dgram');
const crypto = require('node:crypto');
const os = require('node:os');
const path = require('node:path');

function privateIp(ip) {
  if (!net.isIPv4(ip)) return false;
  const [a,b] = ip.split('.').map(Number);
  return a===10 || a===192 && b===168 || a===172 && b>=16 && b<=31 || a===100 && b>=64 && b<=127;
}
function magic(mac) {
  if (!/^([0-9a-f]{2}[:-]){5}[0-9a-f]{2}$/i.test(mac)) throw Error('Invalid TV MAC');
  const address=Buffer.from(mac.replace(/[:-]/g,''),'hex');
  if ((address[0]&1)||!address.some(Boolean)) throw Error('Expected a unicast TV address');
  return Buffer.concat([Buffer.alloc(6,255),...Array(16).fill(address)]);
}
function check(cfg) {
  if(!privateIp(cfg.bind)||!privateIp(cfg.tv)||!privateIp(cfg.lan)||cfg.bind===cfg.tv||
    !/^[0-9a-f]{64}$/.test(cfg.secret))throw Error('Check the private helper, TV and LAN addresses and key');
  magic(cfg.mac);
}
function wake(cfg,done) {
  const iface=Object.values(os.networkInterfaces()).flat().find(x=>x.address===cfg.lan);
  if(!iface)return done(false);
  const mask=iface.netmask.split('.').map(Number);
  const dest=cfg.lan.split('.').map((x,i)=>Number(x)|(255-mask[i])).join('.');
  const packet=magic(cfg.mac);
  const sock=udp.createSocket('udp4');
  let ended=false;
  function finish(ok){if(ended)return;ended=true;try{sock.close()}catch{} done(ok)}
  sock.on('error',()=>finish(false));
  sock.bind(0,cfg.lan,()=>{
    sock.setBroadcast(true);
    let left=3;
    for(const port of [9,7,2304])sock.send(packet,port,dest,err=>{if(err)finish(false);else if(!--left)finish(true)});
  });
}
function server(cfg,dispatchWake=wake) {
  check(cfg);
  let lastWake=0;
  const srv=net.createServer(client=>{
    const nonce=crypto.randomBytes(32);
    client.on('error',()=>client.destroy());
    client.setTimeout(5500,()=>client.destroy());
    client.setNoDelay(true);
    client.write(nonce);
    function authenticate() {
      const req=client.read(33);
      if(!req)return;
      client.removeListener('readable',authenticate);
      const tag=crypto.createHmac('sha256',Buffer.from(cfg.secret,'hex')).update(nonce).update(req.subarray(0,1)).digest();
      if(!crypto.timingSafeEqual(tag,req.subarray(1)))return client.destroy();
      const action=req[0];
      if(action===0)return client.end(Buffer.from([1]));
      if(action===3){
        if(Date.now()-lastWake<4000)return client.end(Buffer.from([2]));
        lastWake=Date.now();
        return dispatchWake(cfg,ok=>client.end(Buffer.from([ok?1:0])));
      }
      if(action!==1&&action!==2)return client.destroy();
      const upstream=net.createConnection({host:cfg.tv,port:action===1?6466:8765,localAddress:cfg.lan});
      client.once('close',()=>upstream.destroy());
      upstream.on('error',()=>client.destroy());
      upstream.once('close',()=>client.destroy());
      upstream.once('connect',()=>{
        client.setTimeout(65000);
        client.write(Buffer.from([1]));
        client.pipe(upstream).pipe(client);
      });
    }
    client.on('readable',authenticate);
  });
  srv.maxConnections=24;
  return srv;
}
module.exports={privateIp,magic,server};
if(require.main===module){
  const file=path.join(os.homedir(),'.bravia-home.json');
  const [op,bind,lan,tv,mac]=process.argv.slice(2);
  if(op==='init'){
    const cfg={bind,lan,tv,mac,secret:crypto.randomBytes(32).toString('hex')};
    check(cfg);
    fs.writeFileSync(file,JSON.stringify(cfg),{mode:0o600,flag:'wx'});
    console.log('Created private configuration in your home directory. Run with code to view your private setup code.');
  }else if(['start','code','rotate'].includes(op)){
    const cfg=JSON.parse(fs.readFileSync(file,'utf8'));
    check(cfg);
    if(op==='rotate'){
      cfg.secret=crypto.randomBytes(32).toString('hex');
      fs.writeFileSync(file,JSON.stringify(cfg),{mode:0o600});
      console.log('Restart the helper and replace the code on your phone.');
    }
    if(op==='code')console.log('BR1:'+cfg.bind+':'+cfg.secret);
    if(op==='start')server(cfg).listen(18765,cfg.bind,()=>console.log('BRAVIA home helper listening on the configured private interface.'));
  }else console.log('node home.cjs init PRIVATE_BIND_IP LAN_IP TV_IP TV_MAC | start | code | rotate');
}
