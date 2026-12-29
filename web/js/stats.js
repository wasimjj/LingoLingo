// Usage statistics (Google Analytics of the Firebase project). Nothing loads or is sent before the visitor says yes. The events are the app's (ui/Usage.kt):
// change both. Google marks each one as web or Android by itself, so the names carry no prefix.
const KEY = 'speako_statistics';
export class Stats {
  constructor(id, disk) { Object.assign(this, { id, disk, answer: id ? disk.getItem(KEY) : null, loaded: false }); if (this.on) this.load(); }
  get on() { return this.answer === 'yes'; }
  /** The question is open: there is a place to send to and no answer yet. */
  get open() { return !!this.id && !this.answer; }
  allow(yes) {
    this.answer = yes ? 'yes' : 'no'; this.disk.setItem(KEY, this.answer);
    globalThis[`ga-disable-${this.id}`] = !yes;
    if (yes) return this.load();
    for (const c of document.cookie.split('; ')) { const name = c.split('=')[0]; if (name.startsWith('_ga')) for (const domain of ['', `; domain=${location.hostname}`]) document.cookie = `${name}=; path=/; max-age=0${domain}`; } // forget this browser's number too; on a real address Google sets it for the domain
  }
  load() {
    if (this.loaded) return;
    this.loaded = true;
    const tag = globalThis.gtag = function () { (globalThis.dataLayer ??= []).push(arguments); };
    tag('consent', 'default', { analytics_storage: 'granted', ad_storage: 'denied', ad_user_data: 'denied', ad_personalization: 'denied' });
    tag('js', new Date());
    tag('config', this.id, { allow_google_signals: false, allow_ad_personalization_signals: false, ...(location.hostname === 'localhost' && { debug_mode: true }) });
    const s = document.createElement('script'); s.async = true; s.src = `https://www.googletagmanager.com/gtag/js?id=${this.id}`; document.head.append(s);
  }
  /** Only content ids and numbers: never an email address or anything typed. */
  send(event, data) { if (this.on) globalThis.gtag('event', event, data); }
}
const SOURCES = { lesson: 'Lesson', test: 'LevelTest', review: 'DailyReview', mistakes: 'Mistakes' };
/** One session as an event. [result]: what Store.finish returned; none for a session left unfinished. */
export function sessionEvent(act, session, result) {
  const level = act.lesson?.level ?? act.level?.ordinal;
  return [!result ? 'session_quit' : act.kind === 'test' ? (result.passed ? 'level_test_passed' : 'level_test_failed') : act.kind === 'lesson' && !result.partial ? 'lesson_completed' : 'session_done', {
    activity: SOURCES[act.kind], seconds: Math.floor(session.millis / 1000), ...(result ? { score: session.accuracy } : { answered: session.total }),
    ...(level && { level }), ...(act.lesson && { content_id: act.lesson.id, part: act.at + 1 }),
  }];
}
