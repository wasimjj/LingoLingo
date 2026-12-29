// The optional account on Firebase's free plan, until there is a server of our own (account.js).
// Every sync adds one entry { at, c: "[changes]" } to the learner's log. The changes have the server's format, so they can move there as they are.
// shortcut: a log only grows, and a new device reads all of it; join old entries into one when a log passes about 1000.
import { Account } from './account.js';
import { Store } from './store.js';

const LOGIN = 'https://identitytoolkit.googleapis.com/v1/accounts:', DATA = 'https://firestore.googleapis.com/v1/';
const PAGE = 100, ENTRY = 150_000;
const OVERLAP = 60_000; // read the last minute again: entries can become visible slightly out of order, and applying one twice changes nothing
const SAY = {
  EMAIL_EXISTS: 'This email already has an account. Sign in instead.', INVALID_LOGIN_CREDENTIALS: 'Wrong email or password.', EMAIL_NOT_FOUND: 'Wrong email or password.', INVALID_PASSWORD: 'Wrong email or password.',
  INVALID_EMAIL: "This email address isn't valid.", WEAK_PASSWORD: 'Choose a longer password.', USER_DISABLED: 'This account is switched off.', TOO_MANY_ATTEMPTS_TRY_LATER: 'Too many attempts. Wait a few minutes and try again.',
  CREDENTIAL_TOO_OLD_LOGIN_AGAIN: 'To finish deleting, sign out, sign in again and press Delete account once more.', RESOURCE_EXHAUSTED: 'Syncing is resting until tomorrow. Your progress is safe in this browser.',
};

export class CloudAccount extends Account {
  /** [config]: { key, project, google? } of the Firebase web app. The key is public by design; deploy/firestore.rules protect the data. */
  constructor(config, store, disk) { super(config.project, store, disk); this.config = config; this.docs = `projects/${config.project}/databases/(default)/documents`; }

  async call(method, url, body, bearer) {
    let r;
    try { r = await fetch(url, { method, headers: { 'Content-Type': 'application/json', ...(bearer && { Authorization: 'Bearer ' + bearer }) }, body: JSON.stringify(body) }); }
    catch { throw Object.assign(new Error("The server can't be reached. Your progress is safe in this browser."), { offline: true }); }
    const o = await r.json().catch(() => ({}));
    if (r.ok) return o;
    const e = (Array.isArray(o) ? o[0] : o)?.error ?? {}, code = String(e.message ?? '').split(' ')[0];
    throw Object.assign(new Error(SAY[code] ?? SAY[e.status] ?? 'Something went wrong. Try again later.'), { status: r.status, code });
  }
  login(what, body) { return this.call('POST', `${LOGIN}${what}?key=${this.config.key}`, body); }

  async auth(kind, { email, password, credential }) {
    const o = kind === 'google' ? await this.login('signInWithIdp', { postBody: `id_token=${credential}&providerId=google.com`, requestUri: location.origin, returnSecureToken: true })
      : await this.login(kind === 'register' ? 'signUp' : 'signInWithPassword', { email, password, returnSecureToken: true });
    if (!o.idToken) throw new Error('This email already has an account with a password. Sign in with the password.');
    return { account: o.localId, email: o.email, access: o.idToken, refresh: o.refreshToken };
  }
  async renew(refresh) {
    try {
      const o = await this.call('POST', `https://securetoken.googleapis.com/v1/token?key=${this.config.key}`, { grant_type: 'refresh_token', refresh_token: refresh });
      return { ...this.session, access: o.id_token, refresh: o.refresh_token };
    } catch (e) { if (e.status === 400) e.status = 401; throw e; } // withdrawn or deleted: sign in again
  }
  release() {} // nothing to end on the server
  forgot(email) { return this.login('sendOobCode', { requestType: 'PASSWORD_RESET', email }); }

  /** The log's entries from [since] on, oldest first, page by page. */
  async *entries(since, fields) {
    for (let last = null; ;) {
      const rows = await this.authed('POST', `${DATA}${this.docs}/u/${this.session.account}:runQuery`, { structuredQuery: {
        select: { fields: fields.map(fieldPath => ({ fieldPath })) }, from: [{ collectionId: 'log' }],
        where: { fieldFilter: { field: { fieldPath: 'at' }, op: 'GREATER_THAN_OR_EQUAL', value: { timestampValue: new Date(since).toISOString() } } },
        orderBy: [{ field: { fieldPath: 'at' } }, { field: { fieldPath: '__name__' } }], limit: PAGE,
        ...(last && { startAt: { before: false, values: [last.fields.at, { referenceValue: last.name }] } }),
      } });
      const page = rows.flatMap(r => r.document ?? []);
      if (page.length) yield page;
      if (page.length < PAGE) return;
      last = page.at(-1);
    }
  }
  commit(writes) { return this.authed('POST', `${DATA}${this.docs}:commit`, { writes }); }

  async run() {
    const { store } = this, there = new Store(null);
    let newest = store.cursor;
    for await (const page of this.entries(Math.max(0, store.cursor - OVERLAP), ['at', 'c'])) for (const d of page) {
      JSON.parse(d.fields.c.stringValue).forEach(c => there.apply(c)); // first all entries together, then against ours
      newest = Math.max(newest, Date.parse(d.fields.at.timestampValue));
    }
    for (const r of there.records.values()) store.apply(r);
    store.cursor = newest;
    await store.flush();
    for (let out; (out = [...store.records.values()].filter(r => r.dirty)).length;) {
      const rows = [];
      for (let size = 0, i = 0; i < out.length; i++) {
        const { kind, key, data, deleted, ts } = out[i], text = JSON.stringify({ kind, key, data, deleted, ts });
        if (rows.length && size + text.length > ENTRY) break;
        rows.push(text); size += text.length + 1;
      }
      const sent = out.slice(0, rows.length), at = sent.map(r => r.ts);
      await this.commit([{ update: { name: `${this.docs}/u/${this.session.account}/log/${crypto.randomUUID()}`, fields: { c: { stringValue: `[${rows}]` } } }, updateTransforms: [{ fieldPath: 'at', setToServerValue: 'REQUEST_TIME' }], currentDocument: { exists: false } }]);
      sent.forEach((r, i) => { const now = store.get(r.kind, r.key); if (now?.ts === at[i]) now.dirty = false; }); // changed meanwhile: goes with the next one
      await store.flush();
    }
  }

  async erase() {
    const { auth_time } = JSON.parse(atob(this.session.access.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')));
    if (Date.now() / 1000 - auth_time > 240) throw new Error(SAY.CREDENTIAL_TOO_OLD_LOGIN_AGAIN); // Firebase wants a sign-in from the last 5 minutes: ask before anything is deleted
    for await (const page of this.entries(0, ['at'])) await this.commit(page.map(d => ({ delete: d.name })));
    const token = this.session.access;
    await this.login('delete', { idToken: token });
  }
}
