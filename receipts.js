export function createReceipts(db,online,send) {
  db.exec(`CREATE TABLE IF NOT EXISTS receipt_targets (
    id TEXT, reader TEXT, sender TEXT, group_id TEXT, time INTEGER, seen INTEGER DEFAULT 0, PRIMARY KEY(id,reader));
    CREATE TABLE IF NOT EXISTS phone_events (
    id TEXT, recipient TEXT, payload TEXT, time INTEGER, PRIMARY KEY(id,recipient));
    CREATE INDEX IF NOT EXISTS event_recipient ON phone_events(recipient);`);
  const target=db.prepare('SELECT * FROM receipt_targets WHERE id=? AND reader=?');
  const record=db.prepare('INSERT OR IGNORE INTO receipt_targets(id,reader,sender,group_id,time) VALUES (?,?,?,?,?)');
  const enqueue=db.prepare('INSERT OR IGNORE INTO phone_events VALUES (?,?,?,?)');
  const event=(id,to,payload)=>{
    const n=db.prepare('SELECT count(*) AS n FROM phone_events WHERE recipient=?').get(to).n;
    if (n>=1000) return;
    const obj={...payload,eventId:id};
    if (enqueue.run(id,to,JSON.stringify(obj),Date.now()).changes) send(online.get(to),obj);
  };
  const handle=(ws,p,m)=>{
    if (m.type==='event_ack') {
      if (typeof m.eventId==='string' && m.eventId.length<=160)
        db.prepare('DELETE FROM phone_events WHERE id=? AND recipient=?').run(m.eventId,p);
      return true;
    }
    if (m.type!=='message_read') return false;
    if (typeof m.messageId!=='string' || m.messageId.length>64) return true;
    const row=target.get(m.messageId,p);
    if (row && !row.seen && (row.group_id || '')===(m.groupId || '')) {
      db.prepare('UPDATE receipt_targets SET seen=1 WHERE id=? AND reader=?').run(m.messageId,p);
      event('read:'+m.messageId+':'+p,row.sender,{type:'message_read',messageId:m.messageId,from:p,groupId:row.group_id || ''});
    }
    send(ws,{type:'read_confirmed',messageId:m.messageId,groupId:m.groupId || ''});
    return true;
  };
  const sync=(ws,p)=>{
    for (const row of db.prepare('SELECT payload FROM phone_events WHERE recipient=? ORDER BY time LIMIT 1000').all(p))
      send(ws,JSON.parse(row.payload));
  };
  const sweep=()=>{
    const cutoff=Date.now()-30*86400000;
    db.prepare('DELETE FROM receipt_targets WHERE time<?').run(cutoff);
    db.prepare('DELETE FROM phone_events WHERE time<?').run(cutoff);
  };
  return {record:(id,reader,sender,group='')=>record.run(id,reader,sender,group,Date.now()),event,handle,sync,sweep};
}
