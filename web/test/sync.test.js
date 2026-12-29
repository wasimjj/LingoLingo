// SPEAKO_API=http://127.0.0.1:8011 node --test web/test/sync.test.js   (a throwaway server: it makes and deletes a test account)
import test from 'node:test';
import assert from 'node:assert/strict';
import { Store } from '../js/store.js';
import { Account } from '../js/account.js';

const api = process.env.SPEAKO_API;
const device = async () => {
  let text = null; const kept = new Map();
  const store = await new Store({ load: () => text, save: t => { text = t; } }).open();
  return { store, account: new Account(api, store, { getItem: k => kept.get(k) ?? null, setItem: (k, v) => kept.set(k, v), removeItem: k => kept.delete(k) }) };
};
test('two devices share one account', { skip: !api }, async () => {
  const a = await device(), b = await device(), who = { email: `web-${Date.now()}@example.com`, password: crypto.randomUUID() }, never = () => assert.fail('asked');
  a.store.start(1, 5); a.store.put('lesson', 'fr|x', { n: 1, best: 80, last: '2026-12-20' }); // before there was an account
  await a.account.enter('register', { ...who, display_name: 'Web test', native_lang: 'en' }, never);
  b.store.put('lesson', 'fr|x', { n: 1, best: 95, last: '2026-12-19' }); b.store.put('lesson', 'fr|y', { n: 1, best: 60, last: '2026-12-21' });
  await b.account.enter('login', who, never);
  a.account.keep({ ...a.account.session, access: 'expired' }); // renewed on its own
  await a.account.sync();
  for (const d of [a, b]) { assert.deepEqual([...d.store.state().lessons].sort(), ['x', 'y']); assert.equal(d.store.data('lesson', 'fr|x').best, 95); }
  await a.account.authed('GET', '/v1/me');
  await b.account.leave();
  assert.equal(b.store.records.size, 0); assert.equal(b.account.session, null);
  a.store.owner = 'someone-else';
  await a.account.enter('login', who, () => false); // refused: nothing changes
  assert.equal(a.store.owner, 'someone-else'); assert.equal(a.store.state().lessons.size, 2);
  a.store.owner = a.account.session.account;
  await a.account.remove();
  assert.equal(a.store.state().lessons.size, 2); // stays in this browser
  await assert.rejects(b.account.enter('login', who, never));
});
