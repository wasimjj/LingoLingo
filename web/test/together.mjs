// node web/test/together.mjs: the website's code and the Android app's code share one test account on the real Firebase, which is deleted afterwards.
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { spawnSync } from 'node:child_process';
import { Store } from '../js/store.js';
import { CloudAccount } from '../js/cloud.js';

const c = JSON.parse(readFileSync(new URL('../firebase-config.json', import.meta.url))), kept = new Map();
const store = new Store({ load: () => null, save: () => {} }), account = new CloudAccount({ key: c.apiKey, project: c.projectId }, store, { getItem: k => kept.get(k) ?? null, setItem: (k, v) => kept.set(k, v), removeItem: k => kept.delete(k) });
const email = `speako-test-both-${Date.now()}@example.com`, password = crypto.randomUUID();
store.start(1, 10); store.put('lesson', 'fr|from-the-web', { n: 1, best: 80, last: '2026-12-29' }); store.put('xp', 'lesson|fr|from-the-web', { xp: 40, day: '2026-12-29', source: 'Lesson', course: 'fr' });
await account.enter('register', { email, password }, () => assert.fail('asked'));
try {
  const app = spawnSync(process.platform === 'win32' ? '.\\gradlew.bat' : './gradlew', [':app:testDebugUnitTest', '--tests', '*CloudTransportTest*', '-PqaApp', '-PapiBaseUrl=firebase', '--console=plain', '-q', '--rerun'],
    { shell: true, stdio: 'inherit', cwd: new URL('../../', import.meta.url), env: { ...process.env, SPEAKO_TEST_EMAIL: email, SPEAKO_TEST_PASSWORD: password, SPEAKO_TEST_KEY: c.apiKey, SPEAKO_TEST_PROJECT: c.projectId } });
  assert.equal(app.status, 0, 'the app side failed');
  await account.sync();
  assert.deepEqual([...store.state().lessons].sort(), ['from-the-app', 'from-the-web']); assert.equal(store.data('lesson', 'fr|from-the-app').best, 95);
  console.log('website and app share the account');
} finally {
  await account.enter('login', { email, password }, () => true); await account.remove(); // deleting wants a recent sign-in
  console.log('test account deleted');
}
