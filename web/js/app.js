import * as E from './engine.js';
import { Store } from './store.js';
import { Account } from './account.js';
import { CloudAccount } from './cloud.js';
import { Stats, sessionEvent } from './stats.js';
import * as P from './platform.js';

const $ = s => document.querySelector(s), root = $('#app');
/** Elements from data. Text is always set as text, never as HTML. */
function h(tag, props, ...kids) {
  const e = document.createElement(tag);
  for (const [k, v] of Object.entries(props ?? {})) if (v !== undefined && v !== false && v !== null) k.startsWith('on') ? e.addEventListener(k.slice(2), v) : k in e && k !== 'list' && typeof v !== 'string' ? e[k] = v : e.setAttribute(k === 'cls' ? 'class' : k, v === true ? '' : v);
  e.append(...kids.flat(9).filter(x => x !== null && x !== undefined && x !== false));
  return e;
}
const show = (...kids) => { root.replaceChildren(...kids.flat(9).filter(Boolean)); scrollTo(0, 0); };
const say = text => { $('#live').textContent = text; };
const button = (text, onclick, cls = 'main', more) => h('button', { type: 'button', cls, onclick, ...more }, text);

/** Google's own badge, unchanged: its picture holds the free space Google asks for, and no other store button may be larger. */
const phoneApps = () => !P.onYouTube && h('div', { cls: 'row wrap stores' },
  h('a', { href: 'https://play.google.com/store/apps/details?id=com.dgs.learn.languages', target: '_blank', rel: 'noopener' }, h('img', { src: 'icons/google-play-badge.png', alt: 'Get it on Google Play', width: '186', height: '72' })),
  h('div', { cls: 'store' }, h('img', { src: 'icons/phone.svg', alt: '', width: '28', height: '28' }), h('span', null, h('small', null, 'Coming soon for'), ' ', h('b', null, 'iPhone'))));

let course, voices, store, account, stats;

// --- sound: the app's recordings; the browser's own voice where there is none ---
const player = new Audio();
function hush() { player.pause(); globalThis.speechSynthesis?.cancel(); }
function speak(text, slow) {
  hush();
  if (!P.canPlay()) return;
  const file = voices[text] ?? voices[text.toLowerCase()], level = Math.min(19, (E.nextStep(course, store.state())?.level ?? 20) - 1);
  const rate = (.65 + .2 * level / 19) * (slow ? .75 : 1); // narrationSpeed in AppViewModel.kt
  const device = () => { if (!globalThis.speechSynthesis) return; const u = new SpeechSynthesisUtterance(text); u.lang = 'fr-FR'; u.rate = rate; speechSynthesis.speak(u); };
  if (!file) return device();
  player.src = `voices/${file}.ogg`; player.preservesPitch = true; player.defaultPlaybackRate = player.playbackRate = rate;
  player.play().catch(e => { if (e.name === 'NotSupportedError') device(); }); // older iPhones can't play these recordings
}
const speaker = (text, slow) => button(slow ? '🐢' : '🔊', () => speak(text, slow), 'icon', { 'aria-label': slow ? 'Listen slowly' : 'Listen' });

// --- home ---
function home() {
  const s = store.state(), next = E.nextStep(course, s), today = store.today(), st = store.streak(), days = E.shownStreak(st, today), goal = store.goal(), min = store.minutes(today);
  const due = store.due().length, wrong = store.mistakes().length;
  const go = next && (next.lesson ? () => lesson(next.lesson) : () => test(course.levels.find(l => l.ordinal === next.level)));
  show(
    h('header', { cls: 'row' }, h('h1', { cls: 'grow' }, 'Speako'),
      h('span', { cls: 'chip', title: 'Day streak' }, `🔥 ${days}`), h('span', { cls: 'chip', title: 'Experience points' }, `${store.xp()} XP`),
      button('⚙', settings, 'icon', { 'aria-label': 'Settings and account' })),
    h('section', { cls: 'card' }, h('div', { cls: 'row' }, h('span', { cls: 'grow' }, `Today: ${min} of ${goal} min`), min >= goal && '✓'), bar(min / goal, 'Daily goal'),
      h('p', { cls: 'muted small' }, st.last === today ? "Today's streak is done." : days ? `One whole lesson today keeps your ${days}-day streak.` : 'Finish one whole lesson to start a streak.')),
    phoneApps(),
    stats.open ? askStats() : survey(s, next),
    (due > 0 || wrong > 0) && h('section', { cls: 'card' }, h('h2', null, 'Practise'), due > 0 && button(`Review ${due} due word${due > 1 ? 's' : ''} and sentences`, () => practise('review', store.due()), 'choice'),
      wrong > 0 && button(`Go over your mistakes (${wrong})`, () => practise('mistakes', store.mistakes().slice(0, 12)), 'choice')),
    course.levels.map(l => level(l, s, next)),
    go ? h('div', { cls: 'bottom' }, button(next.lesson ? `Continue: ${next.lesson.title}` : `Take the Level ${next.level} test`, go)) : h('p', { cls: 'center' }, 'You have finished every level here. More are on the way!'),
  );
}
const bar = (share, label) => { const p = Math.round(100 * Math.min(1, share || 0)); return h('div', { cls: 'bar', role: 'progressbar', 'aria-label': label, 'aria-valuemin': '0', 'aria-valuemax': '100', 'aria-valuenow': String(p) }, h('i', { style: `width:${p}%` })); };

function level(l, s, next) {
  const open = E.levelOpen(course, l.ordinal, s), all = l.units.flatMap(u => u.lessons), done = all.filter(k => s.lessons.has(k.id)).length, passed = s.tests.has(l.ordinal);
  return h('details', { open: next?.level === l.ordinal },
    h('summary', null, `${passed ? '✓ ' : open ? '' : '🔒 '}Level ${l.ordinal}: ${l.title}`, h('div', { cls: 'muted small' }, passed ? 'Completed' : `${l.cefr ?? ''} · ${done} of ${all.length} lessons`)),
    h('div', { cls: 'stack' }, l.units.map(u => [
      h('h3', { cls: 'small muted' }, u.title),
      u.lessons.map((k, i) => {
        const state = E.lessonState(course, k, s), now = next?.lesson === k, parts = E.lessonParts(k), n = state === 'done' ? 0 : store.partsDone(k.id, parts.length).filter(Boolean).length;
        return h('button', { type: 'button', cls: 'lesson' + (now ? ' now' : ''), disabled: state === 'locked', onclick: () => lesson(k) },
          h('span', { cls: 'dot' + (state === 'done' ? ' done' : '') }, state === 'done' ? '✓' : String(i + 1)), h('span', { cls: 'grow' }, k.title), n > 0 && h('span', { cls: 'small' }, `${n}/${parts.length}`), state === 'done' && h('span', { cls: 'hidden-text' }, 'done'));
      }),
      grammar(u),
    ]), button(passed ? 'Take the level test again' : done < all.length ? 'Know this already? Take the level test' : 'Take the level test', () => test(l), 'choice')));
}
const grammar = u => (u.tip || u.grammar?.length > 0) && button('💡 Tips and grammar', () => dialog(u.title, u.tip && h('p', null, clean(u.tip)), (u.grammar ?? []).map(id => course.grammar[id]).filter(Boolean).map(g =>
  h('div', { cls: 'stack' }, h('h3', null, g.title), clean(g.body || g.summary || '').split('\n').filter(x => x.trim()).map(x => h('p', null, x))))), 'quiet small');
const clean = md => md.replace(/\*\*|__|`/g, '').replace(/^#+\s*/gm, '').replace(/^\s*[-*]\s+/gm, '• ').replace(/^\|?[\s:|-]+\|?$/gm, '').replace(/\s*\|\s*/g, '   ');

function dialog(title, ...body) {
  const d = h('dialog', { 'aria-label': title }, h('div', { cls: 'stack' }, h('h2', null, title), body, button('Close', () => d.close(), 'quiet')));
  d.addEventListener('close', () => d.remove());
  document.body.append(d); d.showModal(); return d;
}

/** Asked once, on Home; the switch is in Settings. */
const askStats = () => h('section', { cls: 'card' }, h('h2', null, 'Help improve Speako?'), h('p', { cls: 'small' }, 'May we collect statistics about how lessons go? This covers time spent, scores, lessons left unfinished, words often missed, survey answers, and basic details such as browser and country. Never your email or anything you type. Google (Firebase) processes them for us and stores a random number in this browser. Say yes only if you are 16 or older.'),
  button('Yes, share statistics', () => { stats.allow(true); home(); }, 'choice'), button("No, don't share", () => { stats.allow(false); home(); }, 'choice'));

// --- three questions about the level (domain/Survey.kt). Only with statistics on: without them the answers would go nowhere. ---
const QUESTIONS = [['like', n => `Do you like Level ${n}?`, ['Not at all', 'Not much', "It's okay", 'I like it', 'I love it']],
  ['difficulty', n => `How hard is Level ${n}?`, ['Much too easy', 'A bit easy', 'Just right', 'A bit hard', 'Much too hard']],
  ['recommend', () => 'Would you tell a friend about Speako?', ['Definitely not', 'Probably not', 'Maybe', 'Probably', 'Definitely']]];
function survey(s, next) {
  const l = course.levels.find(x => x.ordinal === next?.level), asked = store.all('pref').filter(r => r.key.startsWith('survey|')), key = `survey|${store.course}|${l?.ordinal}`, mine = store.data('pref', key) ?? {};
  if (!stats.on || !l || mine.done || (asked.length >= 3 && !store.data('pref', key)) || !l.units[0].lessons.every(k => s.lessons.has(k.id))) return null;
  const at = QUESTIONS.findIndex(q => !(q[0] in mine)), [id, text, answers] = QUESTIONS[at];
  const keep = more => {
    if (more[id]) stats.send('survey_answer', { level: l.ordinal, question: id, answer: more[id] });
    store.put('pref', key, { ...mine, ...more }); store.flush(); home();
  };
  return h('section', { cls: 'card' }, h('p', { cls: 'small muted' }, `Question ${at + 1} of ${QUESTIONS.length}`), h('h2', null, text(l.ordinal)),
    answers.map((a, i) => button(a, () => keep({ [id]: i + 1, done: at === QUESTIONS.length - 1 }), 'choice')), button('No, thanks', () => keep({ done: true }), 'quiet'));
}

// --- sessions ---
function lesson(k) {
  const parts = E.lessonParts(k), done = store.partsDone(k.id, parts.length), at = Math.max(0, done.findIndex(p => !p));
  run({ kind: 'lesson', lesson: k, part: parts[at], at, of: parts.length }, E.generator(course).lesson(k, parts, at));
}
const test = l => run({ kind: 'test', level: l }, E.generator(course).test(l));
const practise = (kind, ids) => run({ kind }, E.generator(course).items(ids));

function run(act, exercises) {
  if (!exercises.length) return home();
  const s = new E.Session(exercises);
  const step = () => s.current ? exercise(act, s, step) : finish(act, s);
  step();
}

const DO = { picture: 'Choose the right word', choose: 'Choose the meaning', match: 'Match the pairs', build: 'Translate', type: 'Write it in English', listen: 'What do you hear?', blank: 'Fill in the missing word' };

function exercise(act, s, step) {
  const ex = s.current, fr = { lang: 'fr' };
  let value = null;
  const action = button('Check', () => submit(value), 'main', { disabled: true });
  const foot = h('div', { cls: 'bottom stack' }, action);
  const pick = v => { value = v; action.disabled = v === null || v.length === 0; };
  const area = views[ex.type](ex, pick, v => submit(v));
  const heading = ex.type === 'choose' && !ex.say ? 'How do you say this in French?' : ex.rewrite ? 'Say it another way' : DO[ex.type];
  const french = ex.say || ex.type === 'type' || ex.rewrite;

  function submit(v) {
    if (s.graded) return;
    const g = s.submit(v);
    area.querySelectorAll('button,input').forEach(b => { b.disabled = true; });
    area.classList.add('graded');
    if (ex.options) area.querySelectorAll('.choice').forEach((b, i) => b.classList.add(...(i === ex.correct ? ['right'] : i === v ? ['wrong'] : [])));
    const note = g.note === 'accents' ? `Watch the accents: ${g.answer}` : g.note === 'typo' ? `Almost, check the spelling: ${g.answer}` : !g.correct && g.answer ? `Correct answer: ${g.answer}` : ex.type === 'match' && !g.correct ? 'Some pairs were mixed up.' : '';
    const title = g.correct ? 'Correct!' : 'Not quite';
    const learnt = ['build', 'listen', 'blank'].includes(ex.type) && (ex.full ?? ex.accepted[0]);
    const onward = button('Continue', () => { hush(); s.advance(); step(); });
    foot.replaceChildren(h('div', { cls: 'verdict' + (g.correct ? '' : ' no') }, h('strong', null, title), note && h('div', null, note)), onward);
    say(`${title} ${note}`);
    if (learnt) speak(learnt); else if (ex.type === 'picture' || (ex.type === 'choose' && !ex.say)) speak(ex.options[ex.correct].text);
    onward.focus();
  }
  show(
    h('header', { cls: 'row' }, button('✕', () => { hush(); if (s.total === 0 || confirm('Leave this session? Its answers will be lost.')) { stats.send(...sessionEvent(act, s)); home(); } }, 'icon', { 'aria-label': 'Leave' }), bar(s.progress, 'Progress')),
    h('h1', null, heading),
    ex.type === 'listen' ? h('div', { cls: 'row' }, speaker(ex.prompt), speaker(ex.prompt, true), button("Can't listen now", () => { s.skip(); s.advance(); step(); }, 'quiet'))
      : ex.prompt && h('div', { cls: 'row' }, french && speaker(ex.prompt), h('p', { cls: 'learn', ...(french && fr) }, ex.prompt)),
    area, h('div', { cls: 'grow' }), foot);
  if (ex.type === 'listen' || french) speak(ex.prompt);
  (area.querySelector('input') ?? area.querySelector('button'))?.focus({ preventScroll: true });
}

const options = (ex, pick, cls, lang) => {
  const all = ex.options.map((o, i) => button([o.emoji && h('b', { 'aria-hidden': 'true' }, o.emoji), o.text], () => { all.forEach((b, j) => b.setAttribute('aria-pressed', String(i === j))); if (lang) speak(o.text); pick(i); }, 'choice', { 'aria-pressed': 'false', ...(lang && { lang }) }));
  return h('div', { cls, role: 'group' }, all);
};
const views = {
  picture: (ex, pick) => options(ex, pick, 'pictures', 'fr'),
  choose: (ex, pick) => options(ex, pick, 'stack', ex.say ? null : 'fr'),
  blank: (ex, pick) => h('div', { cls: 'stack' }, h('p', { cls: 'learn', lang: 'fr' }, `${ex.before} ____ ${ex.after}`.trim()), h('p', { cls: 'muted' }, ex.hint), options(ex, pick, 'stack', 'fr')),
  type: (ex, pick, submit) => h('form', { onsubmit: e => { e.preventDefault(); const v = e.target.elements[0].value; if (v.trim()) submit(v); } },
    h('input', { 'aria-label': 'Your translation', autocomplete: 'off', autocapitalize: 'off', spellcheck: 'false', maxlength: '300', oninput: e => pick(e.target.value.trim() ? e.target.value : null) })),
  build: tilesView, listen: tilesView,
  match: (ex, _, submit) => {
    const wrong = new Set(); let left = ex.pairs.length, first = null;
    const side = (order, key) => order.map(i => {
      const b = button(ex.pairs[i][key], () => {
        if (key === 'target') speak(ex.pairs[i].target);
        if (!first || first.key === key) { first?.b.classList.remove('chosen'); first = first?.b === b ? null : { key, i, b }; first?.b.classList.add('chosen'); return; }
        first.b.classList.remove('chosen');
        if (first.i === i) { for (const x of [b, first.b]) { x.disabled = true; x.classList.add('right'); } if (!--left) submit([...wrong]); }
        else { wrong.add(ex.pairs[i].id).add(ex.pairs[first.i].id); b.classList.add('wrong'); setTimeout(() => b.classList.remove('wrong'), 600); say('Not a pair'); }
        first = null;
      }, 'choice', key === 'target' ? { lang: 'fr' } : {});
      return b;
    });
    return h('div', { cls: 'pairs' }, h('div', { cls: 'stack' }, side(ex.left, 'target')), h('div', { cls: 'stack' }, side(ex.right, 'native')));
  },
};
function tilesView(ex, pick) {
  const chosen = [], line = h('div', { cls: 'row wrap answer', role: 'group', 'aria-label': 'Your answer', lang: 'fr' });
  const draw = () => { line.replaceChildren(...chosen.map((c, at) => button(c.t, () => { chosen.splice(at, 1); c.b.disabled = false; draw(); }, 'tile', { 'aria-label': `Remove ${c.t}` }))); pick(chosen.length ? chosen.map(c => c.t) : null); };
  const bank = h('div', { cls: 'row wrap', role: 'group', 'aria-label': 'Words to choose', lang: 'fr' }, ex.bank.map(t => { const b = button(t, () => { b.disabled = true; chosen.push({ t, b }); speak(t); draw(); }, 'tile'); return b; }));
  return h('div', { cls: 'stack' }, line, bank);
}

async function finish(act, s) {
  const r = store.finish(act, s, course);
  r.again.forEach(([content_id, times]) => stats.send('missed_again', { content_id, times }));
  stats.send(...sessionEvent(act, s, r));
  try { await store.flush(); } catch { alert("This browser can't save your progress. Its storage may be full or switched off."); }
  P.score(store.xp());
  sync();
  const title = r.partial ? `Part ${act.at + 1} of ${act.of} done` : act.kind === 'test' ? (r.passed ? `Level ${act.level.ordinal} passed!` : 'Not this time') : act.kind === 'lesson' ? 'Lesson complete!' : 'Practice complete!';
  const next = E.nextStep(course, store.state());
  show(h('div', { cls: 'grow' }), h('div', { cls: 'card center pop', role: 'status' }, h('div', { cls: 'big' }, r.passed === false ? '💪' : r.partial ? '👍' : '🎉'), h('h1', null, title),
    h('p', null, `${r.accuracy}% right the first time`), r.passed === false && h('p', { cls: 'muted' }, `You need ${r.mark}%. You can try again as often as you like.`),
    r.xp > 0 && h('p', null, `+${r.xp} XP`), r.sparks > 0 && account.session && h('p', null, `+${r.sparks} Sparks, to spend in the Android app`), r.unit && h('p', null, `Unit finished: ${r.unit}`),
    r.extended && h('p', null, `🔥 ${r.streak}-day streak`)),
  h('div', { cls: 'grow' }), h('div', { cls: 'bottom stack' }, r.partial ? button(`Continue with part ${act.at + 2}`, () => lesson(act.lesson)) : next?.lesson && act.kind === 'lesson' && button(`Next: ${next.lesson.title}`, () => lesson(next.lesson)), button('Home', home, r.partial || act.kind === 'lesson' ? 'quiet' : 'main')));
}

// --- first start, settings, account ---
function welcome() {
  let from = 1, minutes = 10;
  const group = (label, list, now, set) => { const all = list.map(([v, t]) => button(t, () => { set(v); all.forEach((b, i) => b.setAttribute('aria-pressed', String(list[i][0] === v))); }, 'choice', { 'aria-pressed': String(v === now) })); return h('section', { cls: 'card', role: 'group', 'aria-label': label }, h('h2', null, label), all); };
  const starts = [[1, "I'm new to French"], [5, 'I know some basics (Level 5)'], [9, 'I can have simple conversations (Level 9)']].filter(([v]) => course.levels.some(l => l.ordinal === v));
  show(h('div', { cls: 'center stack' }, h('img', { src: 'icons/icon-192.png', alt: '', width: '96', height: '96', style: 'margin:auto;border-radius:22px' }), h('h1', null, 'Learn French with Speako'), h('p', { cls: 'muted' }, 'Short lessons, spoken aloud. Free.')),
    group('Where do you start?', starts, 1, v => { from = v; }), group('How long each day?', [5, 10, 15, 20, 30].map(m => [m, `${m} minutes`]), 10, v => { minutes = v; }),
    button('Start', async () => { store.start(from, minutes); await store.flush(); home(); }), account.base && button('I already have an account', settings, 'quiet'), phoneApps());
}

function settings() {
  const goals = h('div', { cls: 'row wrap' }, [5, 10, 15, 20, 30].map(m => button(`${m} min`, () => { store.setGoal(m); store.flush(); sync(); d.close(); again(); }, 'choice', { style: 'width:auto', 'aria-pressed': String((store.data('pref', 'goal_time')?.next || store.goal()) === m) })));
  const again = () => started() ? home() : welcome();
  const d = dialog('Settings', started() && [h('h3', null, 'Daily goal'), goals, h('p', { cls: 'muted small' }, 'A new goal counts from tomorrow.')], account.base && accountForm(() => { d.close(); again(); }),
    stats.id && h('label', { cls: 'row' }, h('input', { type: 'checkbox', checked: stats.on, onchange: e => stats.allow(e.target.checked) }), 'Share usage statistics'),
    phoneApps(),
    P.onYouTube && h('p', { cls: 'muted small' }, 'YouTube keeps this progress. It is separate from the Speako app.'),
    h('p', { cls: 'muted small' }, 'Lessons are written with the help of AI and are still being checked by people. The voices are AI voices.'),
    !P.onYouTube && h('p', { cls: 'small' }, h('a', { href: 'https://speakoapp.web.app/privacy', target: '_blank', rel: 'noopener' }, 'Privacy policy')),
    !P.onYouTube && h('p', { cls: 'muted small' }, 'Google Play and the Google Play logo are trademarks of Google LLC.'));
}
function accountForm(done) {
  const problem = h('p', { cls: 'error', role: 'alert' });
  const busy = f => async e => { e?.preventDefault?.(); problem.textContent = ''; try { await f(); done(); } catch (x) { problem.textContent = x.message; } };
  if (account.session) return h('div', { cls: 'stack' }, h('h3', null, 'Account'), h('p', null, account.session.email), button('Sync now', busy(() => account.sync()), 'choice'),
    button('Delete account', busy(async () => { if (confirm('Delete your account and the progress stored for it? This cannot be undone. The progress in this browser stays.')) await account.remove(); }), 'quiet'),
    button('Sign out', busy(async () => { if (confirm('Sign out? Your progress stays in your account and is removed from this browser.')) await account.leave(); }), 'quiet'), problem);
  const f = h('form', { cls: 'stack' }, h('input', { name: 'email', type: 'email', placeholder: 'Email', 'aria-label': 'Email', autocomplete: 'username', required: true }), h('input', { name: 'password', type: 'password', placeholder: 'Password (10 characters or more)', 'aria-label': 'Password', autocomplete: 'current-password', minlength: '10', required: true }));
  const send = kind => busy(async () => {
    if (!f.reportValidity()) throw new Error('Enter your email and password.');
    const body = { email: f.elements.email.value, password: f.elements.password.value };
    await account.enter(kind, kind === 'register' ? { ...body, display_name: body.email.split('@')[0].slice(0, 60), native_lang: 'en' } : body, replace);
  });
  const google = account.config?.google && h('div', { cls: 'center' });
  if (google) googleButton(google, credential => busy(() => account.enter('google', { credential }, replace))());
  f.addEventListener('submit', send('login'));
  f.append(h('button', { cls: 'main' }, 'Sign in'), button('Create an account', send('register'), 'quiet'),
    account.forgot && button('Forgot password?', async () => { try { if (!f.elements.email.reportValidity()) return; await account.forgot(f.elements.email.value); problem.textContent = 'If this email has an account, a link to choose a new password is on its way.'; } catch (x) { problem.textContent = x.message; } }, 'quiet'));
  return h('div', { cls: 'stack' }, h('h3', null, 'Your progress on every device'), h('p', { cls: 'muted small' }, 'With a free account you continue on any device. Progress made here is added to it.'), google, f, problem);
}
const replace = () => confirm('This browser holds the progress of another account. Remove it here and continue?');
/** Google's own button. Its script loads only when someone opens the sign-in form; without it, email still works. */
function googleButton(place, done) {
  const draw = () => { const { google } = globalThis; google.accounts.id.initialize({ client_id: account.config.google, callback: r => done(r.credential) }); google.accounts.id.renderButton(place, { theme: 'outline', size: 'large', text: 'continue_with', locale: 'en' }); };
  if (globalThis.google?.accounts) return draw();
  document.head.append(h('script', { src: 'https://accounts.google.com/gsi/client', async: true, onload: draw }));
}
const started = () => !!store.data('enrollment', store.course);
/** In the background; a problem shows in Settings when the learner syncs by hand. */
const sync = () => { if (account.session) return account.sync().catch(() => {}); };

// --- start ---
async function main() {
  P.shown();
  const json = async f => { const r = await fetch(f); if (!r.ok) throw new Error(f); return r.json(); };
  try {
    const list = await json('content/index.json');
    const [v, ...packs] = await Promise.all([json('content/voices.json'), ...list.packs.map(p => json(`content/${p}`))]);
    voices = v; course = E.makeCourse(packs);
    store = await new Store(P.disk).open();
    stats = new Stats(list.firebase?.stats, list.firebase ? localStorage : null);
    account = list.firebase ? new CloudAccount(list.firebase, store, localStorage) : new Account(list.api, store, list.api ? localStorage : null);
  } catch (e) {
    console.error(e);
    return show(h('div', { cls: 'card' }, h('h1', null, "Speako couldn't start"), h('p', null, 'Check your connection and try again. Your progress is not affected.'), button('Try again', () => location.reload())));
  }
  P.onSilence(hush);
  P.onOtherTab(text => store.absorb(text));
  await sync();
  started() ? home() : welcome();
  P.ready();
  if (!P.onYouTube && 'serviceWorker' in navigator) navigator.serviceWorker.register('sw.js').catch(() => {});
}
main();
