// Progress as small records, the same ones the Android app keeps (data/records/ProgressRepo.kt), so both can share an account.
import { addDays, streak, review, lessonXp } from './engine.js';

export const localDay = (d = new Date()) => new Date(d.getTime() - d.getTimezoneOffset() * 60_000).toISOString().slice(0, 10);
const STREAK_LESSONS_FROM = '2026-12-09';
const uuid = () => crypto.randomUUID?.() ?? [...crypto.getRandomValues(new Uint8Array(16))].map(b => b.toString(16).padStart(2, '0')).join('');

// Progress that never goes backwards (server/multilingo_server/api/sync.py merge_data; data/records/Merge.kt). Keep the three in step.
const MAX = { lesson: ['n', 'best'], level_test: ['best'], scenario: ['best', 'stars', 'runs'], enrollment: ['start'] };
const OR = { lesson: ['checkpoint', 'migrated'], level_test: ['passed'] };
const LATEST = { lesson: ['last'] };
const APPEND_ONLY = new Set(['xp', 'time', 'spark', 'boost', 'boost_ext']);
export function merge(kind, old, now) {
  if (kind === 'achievement') return (old.at ?? '~') <= (now.at ?? '~') ? old : now;
  if (!MAX[kind]) return now;
  const out = { ...old, ...now }, both = (list, f) => (list ?? []).forEach(k => { if (k in old || k in now) out[k] = f(old[k], now[k]); });
  both(MAX[kind], (a, b) => Math.max(a ?? 0, b ?? 0));
  both(OR[kind], (a, b) => !!a || !!b);
  both(LATEST[kind], (a, b) => (a ?? '') > (b ?? '') ? a : b);
  return out;
}
const same = (a, b) => { const k = Object.keys(a); return k.length === Object.keys(b).length && k.every(x => String(a[x]) === String(b[x])); };

export class Store {
  /** [disk]: { load(): string|null, save(string) }, the browser's storage or YouTube's cloud save. */
  constructor(disk, course = 'fr', clock = Date.now, today = localDay) {
    Object.assign(this, { disk, course, clock, today, records: new Map(), cursor: 0, owner: null, onchange: () => {} });
  }
  async open() { this.read(await this.disk.load()); return this; }
  read(text) {
    if (!text) return;
    const o = JSON.parse(text); // damaged data stops here, before anything can overwrite it
    this.cursor = o.cursor ?? 0; this.owner = o.owner ?? null;
    this.records = new Map(o.records.map(([kind, key, data, ts, flags]) => [`${kind}\n${key}`, { kind, key, data, ts, deleted: !!(flags & 1), dirty: !!(flags & 2) }]));
  }
  /** Another tab saved: take over what is newer there. */
  absorb(text) {
    const other = new Store(this.disk); other.read(text);
    if (other.owner !== this.owner) { Object.assign(this, { records: other.records, cursor: other.cursor, owner: other.owner }); return; }
    for (const r of other.records.values()) this.apply(r, r.dirty);
    this.cursor = Math.min(this.cursor, other.cursor);
  }
  flush() {
    this.onchange();
    return this.disk.save(JSON.stringify({ v: 1, cursor: this.cursor, owner: this.owner, records: [...this.records.values()].map(r => [r.kind, r.key, r.data, r.ts, (r.deleted ? 1 : 0) | (r.dirty ? 2 : 0)]) }));
  }
  get(kind, key) { return this.records.get(`${kind}\n${key}`); }
  data(kind, key) { const r = this.get(kind, key); return r && !r.deleted ? r.data : null; }
  all(kind) { return [...this.records.values()].filter(r => r.kind === kind && !r.deleted); }
  put(kind, key, data, deleted = false) {
    const ts = Math.max(this.clock(), (this.get(kind, key)?.ts ?? 0) + 1);
    this.records.set(`${kind}\n${key}`, { kind, key, data, deleted, ts, dirty: true });
  }
  once(kind, key, data) { if (this.get(kind, key)) return false; this.put(kind, key, data); return true; }

  /** One change from elsewhere, by the rules of RecordSync.kt: newer wins, progress is merged, events are never replaced. */
  apply(c, dirty = false) {
    const id = `${c.kind}\n${c.key}`, local = this.records.get(id), remote = c.data ?? {};
    if (local && !local.deleted && !c.deleted && (MAX[c.kind] || c.kind === 'achievement')) {
      const m = c.ts >= local.ts ? merge(c.kind, local.data, remote) : merge(c.kind, remote, local.data);
      const ahead = !same(m, remote); // better values here than there: they still have to be sent
      this.records.set(id, { ...local, data: m, ts: Math.max(local.ts, c.ts), dirty: dirty || ahead });
      return;
    }
    if (local && (APPEND_ONLY.has(c.kind) || local.ts > c.ts || (local.ts === c.ts && !local.dirty))) {
      if (APPEND_ONLY.has(c.kind) && !dirty) local.dirty = false;
      return;
    }
    this.records.set(id, { kind: c.kind, key: c.key, data: remote, deleted: !!c.deleted, ts: c.ts, dirty });
  }

  // --- what the screens show ---
  state() {
    const mine = kind => this.all(kind).filter(r => r.key.startsWith(this.course + '|'));
    return { lessons: new Set(mine('lesson').map(r => r.key.split('|')[1])), tests: new Set(mine('level_test').filter(r => r.data.passed).map(r => +r.key.split('|')[1])), start: this.data('enrollment', this.course)?.start ?? 1,
      opened: new Set(this.all('pref').filter(r => r.key.startsWith(`open|${this.course}|`)).map(r => r.key.split('|')[2])) };
  }
  streak() {
    const days = this.all('xp').filter(r => r.data.source === 'Lesson' || r.data.day < STREAK_LESSONS_FROM).map(r => r.data.day);
    return streak(days, this.all('spark').filter(r => r.data.reason === 'freeze').map(r => r.data.day));
  }
  xp(day) { return this.all('xp').filter(r => !day || r.data.day === day).reduce((n, r) => n + (r.data.xp ?? 0), 0); }
  minutes(day) { return Math.floor(this.all('time').filter(r => r.data.day === day).reduce((n, r) => n + r.data.ms, 0) / 60_000); }
  goal() { const g = this.data('pref', 'goal_time'); return !g ? 0 : g.next > 0 && g.from && this.today() >= g.from ? g.next : g.min; }
  due(limit = 15) {
    const t = this.today();
    return this.all('srs').filter(r => r.key.startsWith(this.course + '|') && r.data.due <= t).sort((a, b) => a.data.due < b.data.due ? -1 : a.data.due > b.data.due ? 1 : a.data.ease - b.data.ease).slice(0, limit).map(r => r.key.split('|')[1]);
  }
  mistakes() { return this.all('mistake').filter(r => r.key.startsWith(this.course + '|')).sort((a, b) => a.data.last < b.data.last ? 1 : a.data.last > b.data.last ? -1 : b.data.count - a.data.count).map(r => r.key.split('|')[1]); }
  words() { return this.all('srs').filter(r => r.data.learned || r.data.reps >= 2).length; }

  // --- writes ---
  start(level, minutes) {
    const real = this.clock; this.clock = () => 1; // defaults, not choices: anything the account already has is newer and wins
    this.put('enrollment', this.course, { explain: 'en', start: level, active: true });
    if (!this.data('pref', 'goal_time')) this.put('pref', 'goal_time', { min: minutes, next: 0, from: '' });
    const p = this.data('pref', 'profile') ?? {};
    this.put('pref', 'profile', { name: '', ...p, onboarded: true, active_course: this.course });
    this.clock = real;
  }
  setGoal(minutes) { // a change counts from tomorrow, as in the app
    const now = this.goal(), t = this.today();
    this.put('pref', 'goal_time', now === 0 || now === minutes ? { min: minutes, next: 0, from: '' } : { min: now, next: minutes, from: addDays(t, 1) });
  }
  partKey(lesson, of, i) { return `part|${this.course}|${lesson}|${of}|${i}`; }
  partsDone(lesson, of) { return Array.from({ length: of }, (_, i) => this.data('pref', this.partKey(lesson, of, i))); }

  /** Everything a finished session changes. [act]: { kind: 'lesson'|'test'|'review'|'mistakes', … }. Returns what to celebrate. */
  finish(act, session, course) {
    const day = this.today(), c = this.course, before = this.streak(), was = this.state(), sources = { lesson: 'Lesson', test: 'LevelTest', review: 'DailyReview', mistakes: 'Mistakes' };
    const source = sources[act.kind];
    if (session.millis > 0) this.put('time', uuid(), { ms: session.millis, day, source });
    const own = act.kind === 'lesson' && new Set([...act.part.words.map(i => act.lesson.words[i].id), ...act.part.sentences.map(i => act.lesson.sentences[i].id)]);
    const out = { xp: 0, partial: false, again: [] };
    for (const id of new Set([...session.missed, ...session.good])) {
      const key = `${c}|${id}`, missed = session.missed.has(id);
      if (missed) {
        const count = (this.data('mistake', key)?.count ?? 0) + 1;
        this.put('mistake', key, { count, last: day, skill: id.includes('.s.') ? 'sentences' : 'vocabulary' });
        if (count > 1) out.again.push([id, count]);
      }
      else if (this.data('mistake', key)) this.put('mistake', key, {}, true);
      if (!own || own.has(id)) this.put('srs', key, review(this.data('srs', key), !missed, session.good.has(id), day));
    }
    out.accuracy = session.accuracy;
    let sparks = 0;
    const earn = (key, n, reason) => { if (this.once('spark', key, { n, reason, day })) sparks += n; };
    const event = (key, xp, extra) => this.put('xp', key, { xp, day, source, course: c, ...extra });
    if (act.kind === 'lesson') {
      const { lesson, at, of } = act;
      if (!this.data('pref', this.partKey(lesson.id, of, at))) this.put('pref', this.partKey(lesson.id, of, at), { correct: session.right, total: session.total, ms: session.millis });
      const done = this.partsDone(lesson.id, of);
      if (done.some(p => !p)) out.partial = true;
      else {
        const total = done.reduce((n, p) => n + p.total, 0), acc = out.accuracy = total ? Math.floor(done.reduce((n, p) => n + p.correct, 0) * 100 / total) : 100;
        const key = `${c}|${lesson.id}`, old = this.data('lesson', key), first = !old;
        this.put('lesson', key, { ...old, ...(lesson.kind === 'checkpoint' && { checkpoint: true }), n: (old?.n ?? 0) + 1, best: Math.max(old?.best ?? 0, acc), last: day });
        done.forEach((_, i) => this.put('pref', this.partKey(lesson.id, of, i), {}, true));
        const xpKey = `lesson|${key}`;
        if (first && !this.get('xp', xpKey)) { out.xp = lessonXp(course.newWords.get(lesson.id) ?? 0, total, lesson.level, lesson.kind); event(xpKey, out.xp, { acc }); earn(xpKey, 5 + (acc === 100 ? 2 : 0), 'lesson'); }
        else event(uuid(), 0);
        for (const u of course.levels.flatMap(l => l.units)) if (u.lessons.some(k => k.id === lesson.id) && !was.lessons.has(lesson.id) && u.lessons.every(k => k.id === lesson.id || was.lessons.has(k.id))) { out.unit = u.title; earn(`unit|${c}|${u.id}`, 15, 'unit'); }
      }
    } else if (act.kind === 'test') {
      out.mark = act.level.test.pass_mark ?? 80; out.passed = out.accuracy >= out.mark;
      const key = `${c}|${act.level.ordinal}`, first = out.passed && !was.tests.has(act.level.ordinal);
      if (out.passed) this.put('level_test', key, { passed: true, best: Math.max(this.data('level_test', key)?.best ?? 0, out.accuracy) });
      if (first) { out.xp = 100; earn(`level|${key}`, 50, 'level'); }
      event(uuid(), out.xp);
    } else { out.xp = 5; event(uuid(), 5); }
    const goal = this.goal(), after = this.streak();
    if (!out.partial && goal > 0 && this.minutes(day) >= goal) { out.goal = true; earn(`goal|${day}`, [[45, 30], [30, 25], [20, 20], [15, 15], [10, 10], [5, 5]].find(g => g[0] <= goal)?.[1] ?? 0, 'goal'); }
    for (const [days, n] of [[7, 20], [30, 50], [100, 100]]) if (after.current >= days) earn(`streak|${days}`, n, 'streak');
    return { ...out, sparks, streak: after.current, extended: after.last === day && before.last !== day };
  }
}
