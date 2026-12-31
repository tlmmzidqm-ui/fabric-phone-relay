// Run after `gradle worldGuestJar` and `npm ci` in relay. Local-only integration test.
import { createRequire } from 'node:module';
import { spawn } from 'node:child_process';
import { once } from 'node:events';
import { connect } from 'node:net';
import { generateKeyPairSync, sign } from 'node:crypto';
import assert from 'node:assert/strict';
import { createRelay, phoneForKey } from '../../relay/server.js';
const require=createRequire(new URL('../../relay/package.json',import.meta.url));
const { WebSocket }=require('ws');
const relay=createRelay({database:':memory:'});
await new Promise(resolve=>relay.server.listen(0,'127.0.0.1',resolve));
const base='ws://127.0.0.1:'+relay.server.address().port;
const control=new WebSocket(base), keys=generateKeyPairSync('ed25519');
const der=keys.publicKey.export({type:'spki',format:'der'});
let child, tcp, host;
const timeout=p=>Promise.race([p,new Promise((_,reject)=>{
  const timer=setTimeout(()=>reject(Error('Timeout')),10000); timer.unref();
})]);
let resolveCode, resolveRegistered;
const codePromise=new Promise(r=>resolveCode=r), registered=new Promise(r=>resolveRegistered=r);
control.on('message',raw=>{
  const m=JSON.parse(raw.toString());
  if(m.type==='auth_challenge') control.send(JSON.stringify({type:'register',phone:phoneForKey(der),
    publicKey:der.toString('base64'),signature:sign(null,Buffer.from(m.nonce),keys.privateKey).toString('base64')}));
  if(m.type==='registered') resolveRegistered();
  if(m.type==='world_ready') resolveCode(m.code);
  if(m.type==='world_connect') {
    host=new WebSocket(base+'/world-tunnel',{headers:{'X-Phone-World-Token':m.token}});
    host.on('message',(bytes,binary)=>{if(binary) host.send(bytes,{binary:true});});
  }
});
try {
  await timeout(registered); control.send(JSON.stringify({type:'world_open',requestId:crypto.randomUUID()}));
  const code=await timeout(codePromise);
  child=spawn('java',['-jar','build/libs/phone-world-guest.jar',code,base,'0'],{stdio:['pipe','pipe','pipe']});
  const port=await timeout(new Promise((resolve,reject)=>{
    let text=''; child.stdout.on('data',b=>{text+=b; const m=text.match(/127\.0\.0\.1:(\d+)/); if(m) resolve(Number(m[1]));});
    child.on('error',reject); child.on('exit',n=>reject(Error('Guest exited '+n)));
  }));
  tcp=connect(port,'127.0.0.1'); await timeout(once(tcp,'connect'));
  const reply=once(tcp,'data'); tcp.write(Buffer.from('Minecraft stream smoke test'));
  assert.equal((await timeout(reply))[0].toString(),'Minecraft stream smoke test');
  console.log('Standalone Java guest bridge passed local TCP/WebSocket round trip');
} finally {
  tcp?.destroy(); child?.stdin.end(); host?.terminate(); control.terminate(); relay.close();
}
