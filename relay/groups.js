import { randomUUID } from 'node:crypto';

const phone = p => typeof p === 'string' && /^\d{10}$/.test(p);
const uuid = s => typeof s === 'string' && /^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(s);
const unique = a => [...new Set(Array.isArray(a) ? a.filter(phone) : [])];

export function createGroups(db, online, send, directBusy, receipts) {
  db.exec(`CREATE TABLE IF NOT EXISTS phone_groups (id TEXT PRIMARY KEY, name TEXT NOT NULL, owner TEXT NOT NULL);
    CREATE TABLE IF NOT EXISTS group_members (id TEXT, phone TEXT, admin INTEGER NOT NULL, PRIMARY KEY(id,phone));
    CREATE TABLE IF NOT EXISTS group_pending (id TEXT, recipient TEXT, group_id TEXT, sender TEXT, body TEXT, time INTEGER,
      PRIMARY KEY(id,recipient));
    CREATE INDEX IF NOT EXISTS group_recipient ON group_pending(recipient);
    CREATE TABLE IF NOT EXISTS blocks (phone TEXT, blocked TEXT, PRIMARY KEY(phone,blocked));`);
  const blocked = db.prepare('SELECT 1 FROM blocks WHERE phone=? AND blocked=?');
  const blocks = db.prepare('SELECT blocked FROM blocks WHERE phone=?');
  const group = db.prepare('SELECT * FROM phone_groups WHERE id=?');
  const members = db.prepare('SELECT phone,admin FROM group_members WHERE id=?');
  const myGroups = db.prepare('SELECT id FROM group_members WHERE phone=?');
  const pending = db.prepare('SELECT * FROM group_pending WHERE recipient=? ORDER BY time LIMIT 1000');
  const calls = new Map();
  const rate = new Map();
  const state = id => {
    const g=group.get(id);
    if (!g) return null;
    const list=members.all(id);
    return { type:'group_state', id, name:g.name, owner:g.owner,
      members:list.map(m=>m.phone), admins:list.filter(m=>m.admin).map(m=>m.phone) };
  };
  const notify = (p,m) => send(online.get(p),m);
  const isMember = (s,p) => s?.members.includes(p);
  const isAdmin = (s,p) => s?.admins.includes(p);
  const busy = p => directBusy(p) || [...calls.values()].some(c=>c.invited.has(p) || c.joined.has(p));
  const blockedBy = (a,b) => !!blocked.get(a,b);
  const finish = (id, reason) => {
    const c=calls.get(id); if (!c) return;
    calls.delete(id);
    for (const p of new Set([...c.invited,...c.joined])) notify(p,{ type:'group_call_end',callId:id,reason });
  };
  const broadcast = s => { for (const p of s.members) notify(p,s); };
  const sync = (ws,p) => {
    const ids=myGroups.all(p).map(r=>r.id);
    for (const id of ids) send(ws,state(id));
    send(ws,{type:'group_sync_end',ids});
    send(ws,{type:'block_list',phones:blocks.all(p).map(r=>r.blocked)});
    for (const r of pending.all(p)) send(ws,{type:'group_message',id:r.id,groupId:r.group_id,
      from:r.sender,text:r.body,timestampMs:r.time});
  };
  const error = (ws,message) => send(ws,{type:'error',message});
  function handle(ws,p,m) {
    if (m.type==='block_sync') {
      const list=unique(m.phones).filter(n=>n!==p).slice(0,500);
      db.exec('BEGIN');
      try {
        db.prepare('DELETE FROM blocks WHERE phone=?').run(p);
        const add=db.prepare('INSERT OR IGNORE INTO blocks VALUES (?,?)');
        for (const n of list) {
          add.run(p,n);
          db.prepare('DELETE FROM messages WHERE recipient=? AND sender=?').run(p,n);
          db.prepare('DELETE FROM group_pending WHERE recipient=? AND sender=?').run(p,n);
        }
        db.exec('COMMIT');
      } catch(e) { db.exec('ROLLBACK'); throw e; }
      send(ws,{type:'block_list',phones:list}); return true;
    }
    if (m.type === 'block_set') {
      if (!phone(m.phone) || m.phone===p) return true;
      if (m.blocked === true) {
        db.prepare('INSERT OR IGNORE INTO blocks VALUES (?,?)').run(p,m.phone);
        db.prepare('DELETE FROM messages WHERE recipient=? AND sender=?').run(p,m.phone);
        db.prepare('DELETE FROM group_pending WHERE recipient=? AND sender=?').run(p,m.phone);
      }
      else db.prepare('DELETE FROM blocks WHERE phone=? AND blocked=?').run(p,m.phone);
      send(ws,{type:'block_list',phones:blocks.all(p).map(r=>r.blocked)}); return true;
    }
    if (m.type === 'group_ack') {
      if (uuid(m.id)) db.prepare('DELETE FROM group_pending WHERE id=? AND recipient=?').run(m.id,p);
      return true;
    }
    if (!['group_create','group_edit','group_delete','group_leave','group_send','group_call_start',
      'group_call_join','group_call_decline','group_call_leave','group_audio'].includes(m.type)) return false;
    if (m.type === 'group_create' || m.type === 'group_edit') {
      if (!uuid(m.id) || typeof m.name !== 'string' || !m.name.trim() || m.name.length>40) return true;
      const old=state(m.id);
      if (m.type==='group_create' && (old || myGroups.all(p).length>=50)) return true;
      if (m.type==='group_edit' && !isAdmin(old,p)) return error(ws,'Admin permission required'),true;
      const owner=old?.owner || p;
      const list=unique([owner,...unique(m.members)]);
      if (list.length<2 || list.length>16) return error(ws,'Groups need 2–16 members'),true;
      const admins=new Set([owner,...unique(m.admins).filter(a=>list.includes(a))]);
      db.exec('BEGIN');
      try {
        db.prepare('INSERT OR REPLACE INTO phone_groups VALUES (?,?,?)').run(m.id,m.name.trim(),owner);
        db.prepare('DELETE FROM group_members WHERE id=?').run(m.id);
        const add=db.prepare('INSERT INTO group_members VALUES (?,?,?)');
        for (const n of list) add.run(m.id,n,admins.has(n)?1:0);
        db.exec('COMMIT');
      } catch(e) { db.exec('ROLLBACK'); throw e; }
      if (old) for (const n of old.members) if (!list.includes(n)) {
        notify(n,{type:'group_removed',id:m.id});
        db.prepare('DELETE FROM group_pending WHERE group_id=? AND recipient=?').run(m.id,n);
      }
      for (const [callId,c] of calls) if (c.groupId===m.id) finish(callId,'Group changed');
      broadcast(state(m.id)); return true;
    }
    if (m.type==='group_call_join' || m.type==='group_call_decline' || m.type==='group_call_leave' || m.type==='group_audio') {
      const c=calls.get(m.callId); if (!c) return true;
      if (m.type==='group_call_join' && c.invited.delete(p)) {
        c.joined.add(p);
        for (const n of c.joined) notify(n,{type:'group_call_participants',callId:m.callId,phones:[...c.joined]});
      } else if (m.type==='group_call_decline') {
        c.invited.delete(p); if (!c.invited.size && c.joined.size<2) finish(m.callId,'No one answered');
      } else if (m.type==='group_call_leave') {
        if (p===c.host) finish(m.callId,'Host ended call');
        else { c.joined.delete(p); c.invited.delete(p); if (c.joined.size<2 && !c.invited.size) finish(m.callId,'Call ended'); }
      } else if (m.type==='group_audio' && c.joined.has(p) && typeof m.data==='string' && m.data.length===2560 &&
        /^[A-Za-z0-9+/]+={0,2}$/.test(m.data)) {
        for (const n of c.joined) if (n!==p && !blockedBy(n,p)) notify(n,{type:'group_audio',callId:m.callId,from:p,data:m.data});
      }
      return true;
    }
    if (!uuid(m.id)) return true;
    const s=state(m.id);
    if (!isMember(s,p)) return error(ws,'Not a group member'),true;
    if (m.type==='group_delete') {
      if (!isAdmin(s,p)) return error(ws,'Admin permission required'),true;
      db.prepare('DELETE FROM phone_groups WHERE id=?').run(m.id);
      db.prepare('DELETE FROM group_members WHERE id=?').run(m.id);
      db.prepare('DELETE FROM group_pending WHERE group_id=?').run(m.id);
      for (const [callId,c] of calls) if (c.groupId===m.id) finish(callId,'Group deleted');
      for (const n of s.members) notify(n,{type:'group_removed',id:m.id});
    } else if (m.type==='group_leave') {
      if (p===s.owner) return error(ws,'Owner must delete the group'),true;
      db.prepare('DELETE FROM group_members WHERE id=? AND phone=?').run(m.id,p);
      db.prepare('DELETE FROM group_pending WHERE group_id=? AND recipient=?').run(m.id,p);
      for (const [callId,c] of calls) if (c.groupId===m.id) finish(callId,'Group changed');
      notify(p,{type:'group_removed',id:m.id}); broadcast(state(m.id));
    } else if (m.type==='group_send' && uuid(m.messageId) && typeof m.text==='string' && m.text.trim() && m.text.length<=1000) {
      const now=Date.now(), r=rate.get(p) || {start:now,count:0};
      if (now-r.start>60000) { r.start=now; r.count=0; }
      rate.set(p,r);
      if (++r.count>60 || db.prepare('SELECT count(*) AS n FROM group_pending').get().n>=100000)
        return error(ws,'Group message limit reached'),true;
      const time=Date.now(), insert=db.prepare('INSERT OR IGNORE INTO group_pending VALUES (?,?,?,?,?,?)');
      for (const n of s.members) {
        if (blockedBy(n,p)) continue;
        if (insert.run(m.messageId,n,m.id,p,m.text,time).changes) {
          if (n!==p) receipts.record(m.messageId,n,p,m.id);
          notify(n,{type:'group_message',id:m.messageId,groupId:m.id,from:p,text:m.text,timestampMs:time});
        }
      }
    } else if (m.type==='group_call_start' && uuid(m.callId) && !calls.has(m.callId) && !busy(p)) {
      const invited=new Set(s.members.filter(n=>n!==p && online.has(n) && !busy(n) && !blockedBy(n,p) && !blockedBy(p,n)));
      if (!invited.size) return error(ws,'No available group members'),true;
      calls.set(m.callId,{host:p,invited,joined:new Set([p]),time:Date.now(),groupId:m.id});
      notify(p,{type:'group_call_started',callId:m.callId,groupId:m.id});
      for (const n of invited) notify(n,{type:'group_call_invite',callId:m.callId,groupId:m.id,from:p});
    }
    return true;
  }
  const sweep = () => {
    db.prepare('DELETE FROM group_pending WHERE time<?').run(Date.now()-30*86400000);
    for (const [id,c] of calls) if (c.invited.size && Date.now()-c.time>45000) {
      for (const n of c.invited) notify(n,{type:'group_call_end',callId:id,reason:'Timed out'});
      c.invited.clear();
      if (c.joined.size<2) finish(id,'No one answered');
    }
  };
  const disconnect = p => {
    for (const [id,c] of calls) {
      if (c.host===p) finish(id,'Host disconnected');
      else { c.invited.delete(p); c.joined.delete(p); if (c.joined.size<2 && !c.invited.size) finish(id,'Call ended'); }
    }
  };
  return {sync,handle,busy,blockedBy,sweep,disconnect};
}
