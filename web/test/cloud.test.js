// SPEAKO_FIREBASE=1 node --test web/test/cloud.test.js   (the real Firebase project: it makes two test accounts and deletes them again)
import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { Store } from '../js/store.js';
import { CloudAccount } from '../js/cloud.js';

const on = !!process.env.SPEAKO_FIREBASE;
const device = async config => {
  let text = null; const kept = new Map();
  const store = await new Store({ load: () => text, save: t => { text = t; } }).open();
  return { store, account: new CloudAccount(config, store, { getItem: k => kept.get(k) ?? null, setItem: (k, v) => kept.set(k, v), removeItem: k => kept.delete(k) }) };
};
test('Firebase: two devices share one account, and nobody else can reach it', { skip: !on }, async t => {
  const c = JSON.parse(readFileSync(new URL('../firebase-config.json', import.meta.url))), config = { key: c.apiKey, project: c.projectId };
  const never = () => assert.fail('asked'), who = n => ({ email: `speako-test-${n}-${Date.now()}@example.com`, password: crypto.randomUUID() });
  const [a, b, x] = await Promise.all([device(config), device(config), device(config)]), mine = who('a'), other = who('b');
  const gone = async d => { const s = d.account.session; if (s) await d.account.remove().catch(() => d.account.login('delete', { idToken: s.access })); };
  t.after(async () => { await gone(a); await gone(x); });

  a.store.start(1, 5); a.store.put('lesson', 'fr|x', { n: 1, best: 80, last: '2026-12-20' }); a.store.put('mistake', 'fr|m', { count: 1, last: '2026-12-20' });
  for (let i = 0; i < 1500; i++) a.store.put('srs', `fr|word-${i}`, { reps: 1, ease: 2.5, interval: 1, due: '2026-12-30', note: 'é'.repeat(60) }); // more than one entry
  await a.account.enter('register', mine, never);
  b.store.put('lesson', 'fr|x', { n: 1, best: 95, last: '2026-12-19' }); b.store.put('lesson', 'fr|y', { n: 1, best: 60, last: '2026-12-21' });
  await assert.rejects(b.account.enter('login', { ...mine, password: 'wrong-password' }, never), /Wrong email or password/);
  await b.account.enter('login', mine, never);
  b.store.put('mistake', 'fr|m', {}, true); await b.account.sync();
  a.account.keep({ ...a.account.session, access: 'expired' }); // renewed on its own
  await a.account.sync();
  for (const d of [a, b]) {
    assert.deepEqual([...d.store.state().lessons].sort(), ['x', 'y']); assert.equal(d.store.data('lesson', 'fr|x').best, 95);
    assert.equal(d.store.all('srs').length, 1500); assert.equal(d.store.data('mistake', 'fr|m'), null);
    assert.ok(![...d.store.records.values()].some(r => r.dirty));
  }
  const before = a.store.cursor; let writes = 0; const commit = a.account.commit; a.account.commit = w => { writes++; return commit.call(a.account, w); };
  await a.account.sync(); assert.equal(writes, 0); assert.ok(a.store.cursor >= before); // quiet when nothing changed
  a.account.commit = commit;

  // the rules
  await x.account.enter('register', other, never);
  const theirs = a.account.session.account, log = `${a.account.docs}/u/${theirs}/log`, denied = p => assert.rejects(p, e => e.status === 403);
  const write = (name, c, more = {}) => ({ update: { name, fields: { c, ...more } }, updateTransforms: [{ fieldPath: 'at', setToServerValue: 'REQUEST_TIME' }] });
  const own = `${a.account.docs}/u/${x.account.session.account}`;
  const real = x.account.session; x.account.session = { ...real, account: theirs };
  await denied((async () => { for await (const _ of x.account.entries(0, ['at', 'c'])); })());
  x.account.session = real;
  await denied(x.account.commit([write(`${log}/hack`, { stringValue: '[]' })]));
  await denied(x.account.commit([write(`${own}/log/big`, { stringValue: 'x'.repeat(200_001) })]));
  await denied(x.account.commit([write(`${own}/log/more`, { stringValue: '[]' }, { extra: { stringValue: 'x' } })]));
  await denied(x.account.commit([write(`${own}/elsewhere/1`, { stringValue: '[]' })]));
  await denied(x.account.commit([{ update: { name: `${own}/log/old`, fields: { c: { stringValue: '[]' }, at: { timestampValue: '2020-01-01T00:00:00Z' } } } }]));
  const r = await fetch(`https://firestore.googleapis.com/v1/${log}`); assert.equal(r.status, 403); // without signing in

  await b.account.leave(); assert.equal(b.store.records.size, 0);
  await a.account.remove();
  assert.equal(a.store.state().lessons.size, 2); // stays in this browser
  await assert.rejects(b.account.enter('login', mine, never), /Wrong email or password/);
});
