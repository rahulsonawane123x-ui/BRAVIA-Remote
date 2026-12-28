'use strict'
const tls=require('node:tls'), fs=require('node:fs'), crypto=require('node:crypto')
const secret=process.env.BRAVIA_SECRET
if(!/^[a-f0-9]{64}$/.test(secret||''))throw Error('Set BRAVIA_SECRET to 32 random bytes in hex')
const waiting=new Set()
const server=tls.createServer({
 key:fs.readFileSync(process.env.TLS_KEY),cert:fs.readFileSync(process.env.TLS_CERT),
 minVersion:'TLSv1.2',handshakeTimeout:8000
},s=>{
 s.on('error',()=>s.destroy())
 s.setTimeout(8000,()=>s.destroy())
 const nonce=crypto.randomBytes(32)
 s.write(nonce)
 function auth(){
  const buf=s.read(33)
  if(!buf)return
  s.off('readable',auth)
  const action=buf[0]
  const expected=crypto.createHmac('sha256',Buffer.from(secret,'hex')).update(nonce).update(buf.subarray(0,1)).digest()
  if(!crypto.timingSafeEqual(expected,buf.subarray(1)))return s.destroy()
  if(action===4){
   if(waiting.size>=12)return s.destroy()
   s.setTimeout(65000)
   waiting.add(s)
   s.on('close',()=>waiting.delete(s))
   s.write(Buffer.from([1]))
   s.resume()
   return
  }
  if(action===0)return s.end(Buffer.from([1]))
  if(action!==1&&action!==2)return s.destroy()
  const tv=waiting.values().next().value
  if(!tv||tv.destroyed)return s.end(Buffer.from([0]))
  waiting.delete(tv)
  tv.setTimeout(240000);s.setTimeout(240000)
  s.on('close',()=>tv.destroy());tv.on('close',()=>s.destroy())
  tv.write(Buffer.from([action]))
  s.write(Buffer.from([1]))
  tv.pipe(s);s.pipe(tv)
 }
 s.on('readable',auth)
})
server.maxConnections=48
server.listen(Number(process.env.PORT||443),process.env.BIND||'0.0.0.0')

