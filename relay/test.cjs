// Run with a temporary localhost certificate and key in TLS_CERT and TLS_KEY.
const crypto=require('node:crypto'),tls=require('node:tls'),fs=require('node:fs')
const assert=require('node:assert/strict')
const {once}=require('node:events')
process.env.BRAVIA_SECRET=crypto.randomBytes(32).toString('hex')
process.env.BIND='127.0.0.1'
process.env.PORT='19843'
require('./server.cjs')
setTimeout(()=>process.exit(2),8000)
async function login(role,bad=false){
 const s=tls.connect({host:'127.0.0.1',port:19843,servername:'localhost',ca:fs.readFileSync(process.env.TLS_CERT)})
 const [nonce]=await once(s,'data')
 const a=Buffer.from([role])
 const mac=crypto.createHmac('sha256',bad?Buffer.alloc(32):Buffer.from(process.env.BRAVIA_SECRET,'hex')).update(nonce).update(a).digest()
 s.write(Buffer.concat([a,mac]))
 if(bad){await once(s,'close');return}
 assert.equal((await once(s,'data'))[0][0],1)
 return s
}
setTimeout(async()=>{
 await login(4,true)
 for(const role of [1,2]){
  const tv=await login(4)
  const action=once(tv,'data')
  const phone=await login(role)
  assert.equal((await action)[0][0],role)
  const received=once(tv,'data')
  phone.write('command')
  assert.equal(String((await received)[0]),'command')
  const reply=once(phone,'data')
  tv.write('response')
  assert.equal(String((await reply)[0]),'response')
  phone.destroy();tv.destroy()
 }
 console.log('PASS invalid credentials rejected and both channels round-tripped')
 process.exit(0)
},200)

