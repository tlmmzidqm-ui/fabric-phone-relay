import test from 'node:test';
import assert from 'node:assert/strict';
import { once } from 'node:events';
import { generateKeyPairSync, sign, randomUUID } from 'node:crypto';
import { WebSocket } from 'ws';
import { createRelay, phoneForKey } from './server.js';

function inbox(ws) {
  const queue=[], waiters=[];
  ws.on('message',(data,binary)=>{ queue.push({data,binary}); for (const wake of [...waiters]) wake(); });
  return predicate=>new Promise((resolve,reject)=>{
    const check=()=>{
      const i=queue.findIndex(predicate); if (i<0) return;
      clearTimeout(timer); waiters.splice(waiters.indexOf(check),1); resolve(queue.splice(i,1)[0]);
    };
    const timer=setTimeout(()=>{waiters.splice(waiters.indexOf(check),1);reject(Error('Timed out'));},4000);
    waiters.push(check); check();
  });
}
test('world invitations relay only a paired binary stream',async t=>{
  const relay=createRelay({database:':memory:'});
  await new Promise(resolve=>relay.server.listen(0,'127.0.0.1',resolve));
  const base='ws://127.0.0.1:'+relay.server.address().port;
  const keys=generateKeyPairSync('ed25519'), der=keys.publicKey.export({type:'spki',format:'der'});
  const control=new WebSocket(base), messages=inbox(control);
  const sockets=[control]; t.after(()=>{for(const ws of sockets) ws.terminate();relay.close();});
  const json=type=>item=>!item.binary && JSON.parse(item.data.toString()).type===type;
  const challenge=JSON.parse((await messages(json('auth_challenge'))).data.toString());
  control.send(JSON.stringify({type:'register',phone:phoneForKey(der),publicKey:der.toString('base64'),
    signature:sign(null,Buffer.from(challenge.nonce),keys.privateKey).toString('base64')}));
  await messages(json('registered')); control.send(JSON.stringify({type:'world_open',requestId:randomUUID()}));
  const room=JSON.parse((await messages(json('world_ready'))).data.toString());
  assert.match(room.code,/^[a-f0-9]{32}$/);
  const guest=new WebSocket(base+'/world-tunnel',{headers:{'X-Phone-World-Code':room.code}}), guestMessages=inbox(guest); sockets.push(guest);
  await once(guest,'open'); guest.send(Buffer.from('handshake'));
  const connect=JSON.parse((await messages(json('world_connect'))).data.toString());
  const host=new WebSocket(base+'/world-tunnel',{headers:{'X-Phone-World-Token':connect.token}}), hostMessages=inbox(host); sockets.push(host);
  await once(host,'open');
  assert.equal((await hostMessages(item=>item.binary)).data.toString(),'handshake');
  host.send(Buffer.from('reply'));
  assert.equal((await guestMessages(item=>item.binary)).data.toString(),'reply');
  const closed=once(guest,'close'); control.send(JSON.stringify({type:'world_close',code:room.code})); await closed;
});
