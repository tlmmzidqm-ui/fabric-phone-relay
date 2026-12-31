import test from 'node:test';
import assert from 'node:assert/strict';
import { generateKeyPairSync, sign, randomUUID } from 'node:crypto';
import { WebSocket } from 'ws';
import { createRelay, phoneForKey } from './server.js';

function client(url, keys = generateKeyPairSync('ed25519')) {
  const der = keys.publicKey.export({ type: 'spki', format: 'der' });
  const phone = phoneForKey(der);
  const ws = new WebSocket(url);
  const messages = [], waiters = [];
  ws.on('message', raw => {
    const m = JSON.parse(raw.toString());
    if (m.type === 'auth_challenge') {
      ws.send(JSON.stringify({ type: 'register', phone, publicKey: der.toString('base64'),
        signature: sign(null, Buffer.from(m.nonce), keys.privateKey).toString('base64') }));
      return;
    }
    messages.push(m);
    for (const wake of [...waiters]) wake();
  });
  const wait = type => new Promise((resolve, reject) => {
    const check = () => {
      const i = messages.findIndex(m => m.type === type);
      if (i < 0) return;
      clearTimeout(timeout); waiters.splice(waiters.indexOf(check), 1);
      resolve(messages.splice(i,1)[0]);
    };
    const timeout = setTimeout(() => {
      waiters.splice(waiters.indexOf(check), 1); reject(Error('Timed out: ' + type));
    }, 4000);
    waiters.push(check); check();
  });
  return { ws, phone, wait, send: obj => ws.send(JSON.stringify(obj)) };
}

test('authenticated presence, offline delivery, and call audio', async t => {
  const relay = createRelay({ database: ':memory:' });
  await new Promise(resolve => relay.server.listen(0, '127.0.0.1', resolve));
  const url = 'ws://127.0.0.1:' + relay.server.address().port;
  const a = client(url);
  let b;
  t.after(() => { a.ws.terminate(); b?.ws.terminate(); relay.close(); });
  await a.wait('registered');
  const messageId = randomUUID();
  const bKeys = generateKeyPairSync('ed25519');
  const bPhone = phoneForKey(bKeys.publicKey.export({ type: 'spki', format: 'der' }));
  a.send({ type: 'chat_message', to: bPhone, messageId, text: 'Hello' });
  await a.wait('message_accepted');
  b = client(url, bKeys);
  await b.wait('registered');
  const message = await b.wait('chat_message');
  assert.equal(message.from, a.phone);
  assert.equal(message.text, 'Hello');
  b.send({ type: 'message_ack', messageId });
  assert.equal((await a.wait('message_delivered')).messageId, messageId);
  b.send({type:'message_read',messageId});
  await b.wait('read_confirmed');
  const read=await a.wait('message_read');
  assert.equal(read.from,b.phone);
  a.send({type:'event_ack',eventId:read.eventId});
  a.send({ type: 'presence_subscribe', phones: [b.phone] });
  assert.equal((await a.wait('presence_snapshot')).statuses[b.phone], true);
  const callId = randomUUID();
  a.send({ type: 'call_invite', to: b.phone, callId });
  assert.equal((await b.wait('call_invite')).from, a.phone);
  b.send({ type: 'call_accept', to: a.phone, callId });
  await a.wait('call_accept');
  const data = Buffer.alloc(1920, 7).toString('base64');
  a.send({ type: 'audio', to: b.phone, callId, data });
  assert.equal((await b.wait('audio')).data, data);
  const video=Buffer.alloc(300,0x55).toString('base64');
  a.send({type:'video',to:b.phone,callId,mode:'spectate',data:video});
  const picture=await b.wait('video');
  assert.equal(picture.from,a.phone); assert.equal(picture.mode,'spectate'); assert.equal(picture.data,video);
  a.send({type:'video_off',to:b.phone,callId});
  assert.equal((await b.wait('video_off')).from,a.phone);
  a.send({ type: 'call_hangup', to: b.phone, callId });
  await b.wait('call_hangup');
});

test('missed calls are delivered when an offline recipient reconnects', async t => {
  const relay=createRelay({database:':memory:'});
  await new Promise(resolve=>relay.server.listen(0,'127.0.0.1',resolve));
  const url='ws://127.0.0.1:'+relay.server.address().port;
  const a=client(url), keys=generateKeyPairSync('ed25519');
  const phone=phoneForKey(keys.publicKey.export({type:'spki',format:'der'}));
  let b;
  t.after(()=>{a.ws.terminate();b?.ws.terminate();relay.close();});
  await a.wait('registered');
  const callId=randomUUID();
  a.send({type:'call_invite',to:phone,callId}); await a.wait('call_unavailable');
  b=client(url,keys); await b.wait('registered');
  const missed=await b.wait('missed_call');
  assert.equal(missed.callId,callId); assert.equal(missed.from,a.phone);
  b.send({type:'event_ack',eventId:missed.eventId});
});

test('group permissions, messages, blocking and mixed-call routing', async t => {
  const relay=createRelay({database:':memory:'});
  await new Promise(resolve=>relay.server.listen(0,'127.0.0.1',resolve));
  const url='ws://127.0.0.1:'+relay.server.address().port;
  const a=client(url), b=client(url), c=client(url);
  t.after(()=>{a.ws.terminate();b.ws.terminate();c.ws.terminate();relay.close();});
  await Promise.all([a.wait('registered'),b.wait('registered'),c.wait('registered')]);
  const id=randomUUID();
  a.send({type:'group_create',id,name:'Friends',members:[a.phone,b.phone,c.phone],admins:[a.phone]});
  const state=await b.wait('group_state');
  assert.equal(state.members.length,3);
  await c.wait('group_state');
  b.send({type:'group_delete',id});
  assert.match((await b.wait('error')).message,/Admin/);
  a.send({type:'group_edit',id,name:'Friends',members:state.members,admins:[a.phone,b.phone]});
  await b.wait('group_state'); await c.wait('group_state');
  const messageId=randomUUID();
  b.send({type:'group_send',id,messageId,text:'Hi everyone'});
  assert.equal((await c.wait('group_message')).from,b.phone);
  await a.wait('group_message'); await b.wait('group_message');
  c.send({type:'message_read',messageId,groupId:id});
  await c.wait('read_confirmed');
  const read=await b.wait('message_read');
  assert.equal(read.from,c.phone); assert.equal(read.groupId,id);
  b.send({type:'event_ack',eventId:read.eventId});
  for (const p of [a,b,c]) p.send({type:'group_ack',id:messageId});
  const callId=randomUUID();
  a.send({type:'group_call_start',id,callId});
  await a.wait('group_call_started'); await b.wait('group_call_invite'); await c.wait('group_call_invite');
  b.send({type:'group_call_join',callId}); await a.wait('group_call_participants');
  c.send({type:'group_call_join',callId}); await c.wait('group_call_participants');
  const data=Buffer.alloc(1920,3).toString('base64');
  b.send({type:'group_audio',callId,data});
  assert.equal((await c.wait('group_audio')).data,data);
  a.send({type:'group_call_leave',callId}); await c.wait('group_call_end');
  c.send({type:'block_set',phone:b.phone,blocked:true}); await c.wait('block_list');
  b.send({type:'chat_message',to:c.phone,messageId:randomUUID(),text:'Blocked'});
  assert.match((await b.wait('error')).message,/unavailable/);
  b.send({type:'group_delete',id}); await c.wait('group_removed');
});
