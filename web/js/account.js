// Optional account: the same server and rules as the Android app (net/ApiClient.kt, data/records/RecordSync.kt).
export class Account {
  constructor(base, store, disk) { Object.assign(this, { base, store, disk, session: null, busy: null }); if (base) this.load(); }
  load() { this.session = JSON.parse(this.disk.getItem('speako_session') ?? 'null'); }

  async call(method, path, body, bearer) {
    let r;
    try {
      r = await fetch(this.base + path, { method, headers: { ...(body && { 'Content-Type': 'application/json' }), ...(bearer && { Authorization: 'Bearer ' + bearer }) }, body: body && JSON.stringify(body) });
    } catch { throw Object.assign(new Error("The server can't be reached. Your progress is safe in this browser."), { offline: true }); }
    const o = await r.json().catch(() => ({}));
    if (r.ok) return o;
    const d = typeof o.detail === 'string' ? o.detail : o.detail?.[0]?.msg?.replace('Value error, ', '');
    throw Object.assign(new Error(d ?? (r.status === 429 ? 'Too many attempts. Wait a minute and try again.' : 'Something went wrong. Try again later.')), { status: r.status });
  }
  // What depends on the server; cloud.js has its own.
  toSession(o) { return { account: o.account.id, email: o.account.email, profile: o.account.profiles[0].id, access: o.access_token, refresh: o.refresh_token }; }
  async auth(kind, body) { return this.toSession(await this.call('POST', '/v1/auth/' + kind, body)); }
  async renew(refresh) { return this.toSession(await this.call('POST', '/v1/auth/refresh', { refresh_token: refresh })); }
  release(refresh) { this.call('POST', '/v1/auth/logout', { refresh_token: refresh }).catch(() => {}); }
  erase() { return this.authed('DELETE', '/v1/me'); }

  keep(session) {
    this.session = session;
    this.session ? this.disk.setItem('speako_session', JSON.stringify(this.session)) : this.disk.removeItem('speako_session');
  }
  async authed(method, path, body) {
    try { return await this.call(method, path, body, this.session.access); } catch (e) {
      if (e.status !== 401) throw e;
      // Tabs share one session, and a refresh token works once: only one tab refreshes, the others take its result.
      const used = this.session.access, renew = async () => {
        const now = JSON.parse(this.disk.getItem('speako_session') ?? 'null');
        if (now && now.access !== used) { this.session = now; return; }
        try { this.keep(await this.renew(this.session.refresh)); }
        catch (x) { if (x.status === 401) { this.keep(null); throw new Error('Please sign in again. Your progress is safe in this browser.'); } throw x; }
      };
      await (navigator.locks ? navigator.locks.request('speako_refresh', renew) : renew());
      return this.call(method, path, body, this.session.access);
    }
  }
  /** Signs in or registers. Progress made here before joins the account. [replace]: asked when this browser holds someone else's. */
  async enter(kind, body, replace) {
    const s = await this.auth(kind, body);
    if (this.store.owner && this.store.owner !== s.account) {
      if (!replace()) { this.release(s.refresh); return; }
      this.store.records.clear();
    }
    this.keep(s);
    this.store.owner = s.account; this.store.cursor = 0;
    for (const r of this.store.records.values()) r.dirty = true;
    await this.store.flush();
    await this.sync();
  }
  /** Sends what changed here, takes what changed elsewhere. One at a time. */
  sync() {
    this.load(); // another tab may have signed out or in
    if (!this.session || this.store.owner !== this.session.account) return Promise.resolve();
    return this.busy ??= this.run().finally(() => { this.busy = null; });
  }
  async run() {
    for (let round = 0; round < 20 && this.session; round++) {
      const out = [...this.store.records.values()].filter(r => r.dirty).slice(0, 500), sent = out.map(r => r.ts);
      const o = await this.authed('POST', `/v1/profiles/${this.session.profile}/sync`, { since: this.store.cursor, changes: out.map(({ kind, key, data, deleted, ts }) => ({ kind, key, data, deleted, ts })) });
      out.forEach((r, i) => { const now = this.store.get(r.kind, r.key); if (now?.ts === sent[i]) now.dirty = false; }); // changed meanwhile: goes with the next round
      o.changes.forEach(c => this.store.apply(c));
      this.store.cursor = o.seq;
      await this.store.flush();
      if (!o.more && ![...this.store.records.values()].some(r => r.dirty)) return;
    }
  }
  /** Leaves nothing behind on a shared computer. Fails, changing nothing, while there is progress the account does not have. */
  async leave() {
    await this.sync();
    const { refresh } = this.session ?? {};
    this.keep(null);
    this.store.records.clear(); this.store.cursor = 0; this.store.owner = null;
    await this.store.flush();
    if (refresh) this.release(refresh);
  }
  /** Deletes the account and everything stored for it. The progress in this browser stays. */
  async remove() {
    await this.erase();
    this.keep(null);
    this.store.owner = null; this.store.cursor = 0;
    await this.store.flush();
  }
}
