// The course engine: same rules as the Android app (app/src/main/java/com/multilingo/app/domain). Keep both in step.
// Pure functions, no browser APIs, so web/test/engine.test.js can run them in Node.

// --- answers (AnswerChecker.kt) ---
const PUNCT = /[.,!?¿¡;:"“”«»()\[\]…۔؟،؛]/g;
const EDGE = /^[.,!?¿¡;:"“”«»()…۔؟،؛]+|[.,!?¿¡;:"“”«»()…۔؟،؛]+$/g;
export const normalize = s => s.toLowerCase().replace(/[’‘]/g, "'").replace(PUNCT, ' ').replace(/\s+/g, ' ').trim();
export const tokenize = s => s.split(/\s+/).map(t => t.replace(EDGE, '')).filter(Boolean);

const FULL = new Map(Object.entries({
  "i'm": 'i am', "you're": 'you are', "we're": 'we are', "they're": 'they are', "i've": 'i have', "you've": 'you have', "we've": 'we have',
  "they've": 'they have', "i'll": 'i will', "you'll": 'you will', "he'll": 'he will', "she'll": 'she will', "it'll": 'it will', "we'll": 'we will',
  "they'll": 'they will', "isn't": 'is not', "aren't": 'are not', "wasn't": 'was not', "weren't": 'were not', "don't": 'do not', "doesn't": 'does not',
  "didn't": 'did not', "haven't": 'have not', "hasn't": 'has not', "can't": 'cannot', 'can not': 'cannot', "won't": 'will not', "wouldn't": 'would not',
  "shouldn't": 'should not', "couldn't": 'could not',
  ...Object.fromEntries(['he', 'she', 'it', 'that', 'what', 'where', 'who', 'there', 'here', 'how'].map(w => [`${w}'s`, `${w} is`])),
}));
const CONTRACTION = new RegExp(`(?<![\\p{L}'])(${[...FULL.keys()].join('|')})(?![\\p{L}'])`, 'gu');
const canonical = s => normalize(s).replace(CONTRACTION, m => FULL.get(m)).replace(/(?<=\S) that (?=\S)/g, ' ');

const UNITS = { zero: 0, one: 1, two: 2, three: 3, four: 4, five: 5, six: 6, seven: 7, eight: 8, nine: 9, 'zéro': 0, un: 1, une: 1, deux: 2, trois: 3, quatre: 4, cinq: 5, sept: 7, huit: 8, neuf: 9 };
const TEENS = { ten: 10, eleven: 11, twelve: 12, thirteen: 13, fourteen: 14, fifteen: 15, sixteen: 16, seventeen: 17, eighteen: 18, nineteen: 19, dix: 10, onze: 11, douze: 12, treize: 13, quatorze: 14, quinze: 15, seize: 16 };
const TENS = { twenty: 20, thirty: 30, forty: 40, fifty: 50, sixty: 60, vingt: 20, trente: 30, quarante: 40, cinquante: 50, soixante: 60 };
const AMBIGUOUS = new Set(['one', 'un', 'une', 'neuf']);
const own = (o, k) => k !== undefined && Object.hasOwn(o, k) ? o[k] : undefined;
const isNumber = t => own(UNITS, t) !== undefined || own(TEENS, t) !== undefined || own(TENS, t) !== undefined || t === 'et';

export function numbers(s) {
  const w = s.split(' ').flatMap(t => { const p = t.split('-'); return p.length > 1 && p.every(isNumber) ? p : [t]; });
  const out = [];
  for (let i = 0; i < w.length;) {
    const t = w[i], ten = own(TENS, t) ?? (t === 'dix' ? 10 : undefined);
    const and = w[i + 1] === 'et' || w[i + 1] === 'and';
    const unit = own(UNITS, w[i + (and ? 2 : 1)]);
    if (ten !== undefined && unit > 0 && (ten > 10 || unit >= 7) && (!and || unit === 1) && (t !== 'dix' || !and)) { out.push(String(ten + unit)); i += and ? 3 : 2; }
    else {
      const n = own(TEENS, t) ?? own(TENS, t) ?? (!AMBIGUOUS.has(t) || w.length === 1 ? own(UNITS, t) : undefined);
      out.push(n === undefined ? t : String(n)); i++;
    }
  }
  return out.join(' ');
}

const plain = s => s.replaceAll('ß', 'ss').replaceAll('œ', 'oe').replaceAll('æ', 'ae').normalize('NFD').replace(/\p{Mn}+/gu, '');

export function levenshtein(a, b) {
  let prev = Array.from({ length: b.length + 1 }, (_, i) => i);
  for (let i = 1; i <= a.length; i++) {
    const cur = [i];
    for (let j = 1; j <= b.length; j++) cur[j] = Math.min(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1));
    prev = cur;
  }
  return prev[b.length];
}

export function check(input, accepted) {
  const wrong = { correct: false, answer: accepted[0] };
  const words = canonical(input);
  if (!words) return wrong;
  const given = numbers(words);
  let hit = accepted.find(a => numbers(canonical(a)) === given);
  if (hit) return { correct: true, answer: hit };
  hit = accepted.find(a => plain(numbers(canonical(a))) === plain(given));
  if (hit) return { correct: true, answer: hit, note: 'accents' };
  const digits = s => (s.match(/[0-9]+/g) ?? []).join();
  let best = null, distance = Infinity; // a typo may never change a number
  for (const a of accepted) {
    const n = plain(numbers(canonical(a)));
    const d = !digits(given) ? levenshtein(plain(canonical(a)), plain(words)) : digits(n) === digits(given) ? levenshtein(n, plain(given)) : Infinity;
    if (d < distance) { distance = d; best = a; }
  }
  const allowed = !best ? -1 : best.length >= 12 ? 2 : best.length >= 5 ? 1 : 0;
  return distance <= allowed ? { correct: true, answer: best, note: 'typo' } : wrong;
}

export function grade(ex, answer) {
  if (ex.type === 'match') return { correct: answer.length === 0, answer: '' }; // the ids that were paired wrongly
  if (ex.type === 'type') return check(answer, ex.accepted);
  if (ex.type === 'build' || ex.type === 'listen') {
    const given = normalize(answer.join(' '));
    const hit = ex.accepted.find(a => normalize(a) === given);
    return { correct: !!hit, answer: hit ?? ex.accepted[0] };
  }
  return { correct: answer === ex.correct, answer: ex.full ?? ex.options[ex.correct].text };
}

// --- the course ---
const ARTICLES = ['the ', 'a ', 'an ']; // explanations are in English
const withoutArticle = list => [...new Set(list.flatMap(a => { const x = ARTICLES.find(p => a.toLowerCase().startsWith(p)); return x ? [a, a.slice(x.length)] : [a]; }))];

/** From content packs (tools/web/build.py) to levels with playable lessons. */
export function makeCourse(packs) {
  const vocab = Object.assign({}, ...packs.map(p => p.vocab)), sentences = Object.assign({}, ...packs.map(p => p.sentences));
  const grammar = Object.assign({}, ...packs.map(p => p.grammar));
  const word = id => { const v = vocab[id]; return v?.gloss?.length ? { id, target: v.text, native: v.gloss[0], emoji: v.emoji || null, accepted: withoutArticle(v.gloss), ipa: v.ipa } : null; };
  const sentence = id => { const s = sentences[id]; return s?.tr ? { id, target: s.text, native: s.tr, acceptedNative: [s.tr, ...(s.tr_alt ?? [])], acceptedTarget: [s.text, ...(s.alt ?? [])], from: s.how ? s.from : null } : null; };
  const levels = packs.flatMap(p => p.levels).sort((a, b) => a.ordinal - b.ordinal).map(l => ({
    ...l, units: l.units.map(u => ({
      ...u, lessons: u.lessons.map(k => ({ id: k.id, kind: k.kind ?? 'learn', title: k.title ?? u.title, level: l.ordinal, words: k.vocab.map(word).filter(Boolean), sentences: k.sentences.map(sentence).filter(Boolean) })),
    })),
  }));
  const lessons = levels.flatMap(l => l.units.flatMap(u => u.lessons));
  const items = new Map(), newWords = new Map(), seen = new Set();
  for (const k of lessons) {
    let n = 0;
    for (const w of k.words) { if (!items.has(w.id)) items.set(w.id, w); if (!seen.has(w.id)) { seen.add(w.id); n++; } }
    for (const s of k.sentences) if (!items.has(s.id)) items.set(s.id, s);
    newWords.set(k.id, n);
  }
  const words = lessons.flatMap(k => k.words), allSentences = lessons.flatMap(k => k.sentences);
  const meanings = new Map();
  for (const w of words) { const k = normalize(w.target); meanings.set(k, new Set([...(meanings.get(k) ?? []), ...w.accepted.map(normalize)])); }
  return { levels, lessons, items, newWords, words, sentences: allSentences, grammar, meanings, lesson: id => lessons.find(k => k.id === id) };
}

/** Two words that can mean the same. Offered together, one of two right answers would be marked wrong. */
const rivals = (c, a, b) => { const m = c.meanings.get(normalize(a.target)), o = c.meanings.get(normalize(b.target)); return [...m].some(x => o.has(x)); };

/** The same for single words of sentences: by the word that is their whole text, or all of it after an article. */
function rivalTiles(c, a, b, native) {
  c.tiles ??= { t: tileIndex(c.words, w => [w.target]), n: tileIndex(c.words, w => w.accepted) };
  const by = native ? c.tiles.n : c.tiles.t, one = by.get(normalize(a)) ?? [], two = by.get(normalize(b)) ?? [];
  return one.some(x => two.some(y => native ? normalize(x.target) === normalize(y.target) : rivals(c, x, y)));
}
function tileIndex(words, texts) {
  const m = new Map();
  for (const w of words) for (const t of texts(w)) { const k = tokenize(normalize(t)); if (k.length === 1 || k.length === 2) m.set(k.at(-1), [...(m.get(k.at(-1)) ?? []), w]); }
  return m;
}

// --- lesson parts (LessonParts.kt): the same cuts as the app, so a part finished there counts here ---
const teaches = kind => ['learn', 'practice', 'speaking'].includes(kind);
export function lessonParts(lesson) {
  const longest = w => tokenize(normalize(w.target)).reduce((a, b) => b.length > a.length ? b : a, '');
  const keys = lesson.words.map(longest);
  const after = lesson.sentences.map(s => { const t = new Set(tokenize(normalize(s.target))); return keys.findLastIndex(k => t.has(k)); });
  const order = [], follow = w => after.forEach((a, i) => { if (a === w) order.push(['s', i]); });
  lesson.words.forEach((_, w) => { order.push(['w', w]); follow(w); });
  follow(-1);
  for (let n = 1; ; n++) {
    let at = 0;
    const parts = Array.from({ length: n }, (_, p) => {
      const chunk = order.slice(at, at += Math.floor(order.length / n) + (p < order.length % n ? 1 : 0));
      return { words: chunk.filter(x => x[0] === 'w').map(x => x[1]), sentences: chunk.filter(x => x[0] === 's').map(x => x[1]) };
    });
    const count = (p, i) => lesson.kind === 'speaking' ? 2 * p.sentences.length + p.words.length
      : p.words.length + (matchWords(parts, i).length ? 1 : 0) + (teaches(lesson.kind) ? 2 : 1) * p.sentences.length + Math.min(2, p.words.length);
    const fits = parts.every((p, i) => (!teaches(lesson.kind) || p.words.length + p.sentences.length <= Math.min(15, 5 + lesson.level)) && count(p, i) <= Math.min(18, 12 + lesson.level));
    if (fits || n >= order.length) return parts;
  }
}
function matchWords(parts, i) {
  if (!parts[i].words.length && i < parts.length - 1) return [];
  const w = [...parts[i].words, ...parts.slice(0, i).flatMap(p => p.words).reverse()].slice(0, 5);
  return w.length >= 3 ? w : [];
}

// --- exercises (ExerciseGenerator.kt, without speaking and crosswords) ---
export function shuffle(list, random = Math.random) {
  const a = [...list];
  for (let i = a.length - 1; i > 0; i--) { const j = Math.floor(random() * (i + 1)); [a[i], a[j]] = [a[j], a[i]]; }
  return a;
}
const distinct = (list, key) => { const s = new Set(); return list.filter(x => { const k = key(x); return s.has(k) ? false : s.add(k); }); };

export function generator(c, random = Math.random) {
  const mix = l => shuffle(l, random);
  const take = (list, n, ok) => { const out = []; for (const x of list) { if (out.length === n) break; if (ok(x)) out.push(x); } return out; };

  function picture(w) {
    const pool = distinct(c.words.filter(o => o.emoji && o.emoji !== w.emoji && normalize(o.target) !== normalize(w.target)), o => o.emoji);
    const others = take(mix(pool), 3, o => !rivals(c, o, w));
    if (others.length < 2) return choose(w, true);
    const opts = mix([...others, w]);
    return { type: 'picture', items: [w.id], prompt: w.native, options: opts.map(o => ({ text: o.target, emoji: o.emoji })), correct: opts.indexOf(w) };
  }
  function choose(w, fromTarget, lesson) {
    const usable = o => normalize(o.target) !== normalize(w.target) && normalize(o.native) !== normalize(w.native);
    const text = o => fromTarget ? o.native : o.target;
    const pool = distinct([...mix((lesson?.words ?? []).filter(usable)), ...mix(c.words.filter(usable))], o => text(o).toLowerCase());
    const opts = mix([...take(pool, 3, o => !rivals(c, o, w)), w]);
    return { type: 'choose', items: [w.id], prompt: fromTarget ? w.target : w.native, say: fromTarget, options: opts.map(o => ({ text: text(o) })), correct: opts.indexOf(w) };
  }
  function match(words) {
    const pairs = distinct(distinct(words, w => w.native.toLowerCase()), w => w.target.toLowerCase()).reduce((kept, w) => kept.some(k => rivals(c, k, w)) ? kept : [...kept, w], []);
    return pairs.length < 2 ? [] : [{ type: 'match', items: pairs.map(w => w.id), pairs: pairs.map(w => ({ id: w.id, target: w.target, native: w.native })), left: mix(pairs.keys()), right: mix(pairs.keys()), once: true }];
  }
  function tiles(s, text, native, n) {
    const tokens = tokenize(text), lower = new Set(tokens.map(t => t.toLowerCase()));
    const pool = distinct(c.sentences.filter(o => o !== s).flatMap(o => tokenize(native ? o.native : o.target)).filter(t => !lower.has(t.toLowerCase())), t => t.toLowerCase());
    return mix([...tokens, ...take(mix(pool), n(tokens.length), d => !tokens.some(t => rivalTiles(c, t, d, native)))]);
  }
  const build = s => ({ type: 'build', items: [s.id], prompt: s.from ?? s.native, rewrite: !!s.from, bank: tiles(s, s.target, false, n => n <= 3 ? 3 : 4), accepted: s.acceptedTarget });
  const plainBuild = s => build({ ...s, from: null });
  const type = x => ({ type: 'type', items: [x.id], prompt: x.target, accepted: x.acceptedNative ?? x.accepted });
  const listen = s => ({ type: 'listen', items: [s.id], prompt: s.target, bank: tiles(s, s.target, false, () => 3), accepted: s.acceptedTarget });
  function blank(s) {
    const raw = s.target.split(' ');
    const ok = [...raw.keys()].filter(i => (tokenize(raw[i])[0] ?? '').length >= 3);
    if (!ok.length) return null;
    const at = ok.reduce((a, b) => raw[b].length > raw[a].length ? b : a), answer = tokenize(raw[at])[0], cut = raw[at].indexOf(answer);
    c.blanks ??= distinct([...c.sentences.flatMap(o => tokenize(o.target)), ...c.words.flatMap(w => tokenize(w.target))].filter(t => t.length >= 3), t => t.toLowerCase());
    const others = take(mix(c.blanks), 2, t => normalize(t) !== normalize(answer) && !rivalTiles(c, t, answer, false));
    if (others.length < 2) return null;
    const opts = mix([...others, answer]);
    return { type: 'blank', items: [s.id], before: [...raw.slice(0, at), raw[at].slice(0, cut)].join(' '), after: [raw[at].slice(cut + answer.length), ...raw.slice(at + 1)].join(' '),
      hint: s.native, options: opts.map(t => ({ text: t })), correct: opts.indexOf(answer), full: s.target };
  }

  return {
    lesson(lesson, parts, at) {
      const words = parts[at].words.map(i => lesson.words[i]), part = parts[at];
      // The web version has no speech recognition: speaking lessons are listened to, built and understood instead.
      if (lesson.kind === 'speaking') return [...part.sentences.flatMap(i => i % 2 ? [plainBuild(lesson.sentences[i])] : [listen(lesson.sentences[i])]), ...words.map(w => choose(w, false, lesson))];
      const practice = match(matchWords(parts, at).map(i => lesson.words[i]));
      for (const i of part.sentences) {
        const s = lesson.sentences[i];
        const by = (n, a, b, z) => n === 0 ? a() : n === 1 ? listen(s) : n === 2 ? blank(s) ?? type(s) : z();
        if (!teaches(lesson.kind)) practice.push(lesson.kind === 'listening' && i % 3 !== 2 ? listen(s) : s.from ? build(s) : by(i % 4, () => plainBuild(s), null, () => type(s)));
        else practice.push(plainBuild(s), s.from ? build(s) : by(i % 3, () => type(s)));
      }
      practice.push(...mix(words).slice(0, 2).map(w => choose(w, false, lesson)));
      return [...words.map(w => w.emoji ? picture(w) : choose(w, true, lesson)), ...mix(practice)];
    },
    items(ids) {
      const chosen = mix([...new Set(ids)].map(id => c.items.get(id)).filter(Boolean)), words = chosen.filter(x => !x.acceptedTarget);
      const pick = n => Math.floor(random() * n);
      return mix([...(words.length >= 4 ? match(words.slice(0, 5)) : []), ...chosen.map(x => x.acceptedTarget
        ? [() => plainBuild(x), () => type(x), () => listen(x), () => blank(x) ?? plainBuild(x)][pick(4)]()
        : [() => choose(x, false), () => type(x), () => choose(x, true)][pick(3)]())]);
    },
    test(level) {
      const ids = l => mix(l.filter(id => c.items.has(id))), words = ids(level.test.vocab ?? []), sent = ids(level.test.sentences ?? []);
      const s = sent.slice(0, Math.max(10, 20 - words.length));
      return this.items([...s, ...words.slice(0, 20 - s.length)]);
    },
  };
}

// --- a session (LessonSession.kt) ---
const MAX_GAP = 60_000;
export class Session {
  constructor(exercises, clock = Date.now) {
    Object.assign(this, { queue: exercises.map(ex => ({ ex, tries: 0 })), clock, last: clock(), millis: 0, done: 0, right: 0, total: 0, missed: new Set(), good: new Set(), graded: null });
  }
  get current() { return this.queue[0]?.ex; }
  get progress() { return this.done / (this.done + this.queue.length || 1); }
  submit(answer) {
    if (this.graded) return this.graded;
    const { ex, tries } = this.queue[0], g = grade(ex, answer), now = this.clock();
    this.millis += Math.min(Math.max(0, now - this.last), MAX_GAP); this.last = now;
    if (!tries) { this.total++; if (g.correct) this.right++; }
    const bad = ex.type === 'match' ? answer : g.correct ? [] : ex.items;
    bad.forEach(id => this.missed.add(id));
    ex.items.filter(id => !bad.includes(id)).forEach(id => this.good.add(id));
    return this.graded = g;
  }
  /** "Can't listen now": not counted for or against. */
  skip() { this.graded = { correct: true, skipped: true }; }
  advance() {
    const e = this.queue.shift();
    if (!this.graded.correct && !e.ex.once && e.tries < 2) this.queue.push({ ex: e.ex, tries: e.tries + 1 }); else this.done++;
    this.graded = null;
  }
  get accuracy() { return this.total ? Math.floor(this.right * 100 / this.total) : 100; }
}

// --- unlocking (Progression.kt) ---
export const startLevel = s => Math.max(s.start, Math.max(0, ...s.tests) + 1);
export const levelOpen = (c, n, s) => n <= startLevel(s) || !c.levels.some(l => l.ordinal === n - 1);
export function lessonState(c, lesson, s) {
  if (s.lessons.has(lesson.id)) return 'done';
  if (!levelOpen(c, lesson.level, s)) return 'locked';
  if (lesson.level < startLevel(s)) return 'open';
  const ids = c.levels.find(l => l.ordinal === lesson.level).units.flatMap(u => u.lessons.map(k => k.id)), i = ids.indexOf(lesson.id);
  return i === 0 || s.lessons.has(ids[i - 1]) || ids.slice(i).some(id => s.opened?.has(id)) ? 'open' : 'locked';
}
export function nextStep(c, s) {
  const l = c.levels.find(x => x.ordinal >= startLevel(s));
  if (!l) return l;
  const lessons = l.units.flatMap(u => u.lessons), from = Math.max(0, lessons.findLastIndex(k => s.opened?.has(k.id)));
  return { level: l.ordinal, lesson: lessons.slice(from).find(k => !s.lessons.has(k.id)) ?? null };
}

// --- streak, XP, reviews (Streak.kt, Economy.kt, Srs.kt) ---
export const addDays = (day, n) => { const d = new Date(day + 'T12:00:00Z'); d.setUTCDate(d.getUTCDate() + n); return d.toISOString().slice(0, 10); };
export const daysBetween = (a, b) => Math.round((Date.parse(b + 'T12:00:00Z') - Date.parse(a + 'T12:00:00Z')) / 86_400_000);

export function streak(days, bought = []) {
  let s = { current: 0, longest: 0, last: null, freezes: 0 }, i = 0;
  const add = () => { s.freezes = Math.min(2, s.freezes + 1); i++; };
  const buy = [...bought].sort();
  for (const d of [...new Set(days)].sort()) {
    while (i < buy.length && buy[i] < d) add();
    const missed = s.last ? daysBetween(s.last, d) - 1 : 0;
    const kept = s.last && missed <= s.freezes;
    if (kept) s.freezes -= missed;
    s.current = kept ? s.current + 1 : 1;
    if (s.current % 7 === 0 && s.freezes < 2) s.freezes++;
    s.longest = Math.max(s.longest, s.current); s.last = d;
  }
  while (i < buy.length) add();
  return s;
}
export const shownStreak = (s, today) => s.last && daysBetween(s.last, today) - 1 <= s.freezes ? s.current : 0;

export const lessonXp = (newWords, exercises, level, kind) => 25 + Math.min(20, 2 * newWords) + Math.min(10, Math.max(0, exercises - 12)) + 2 * (level - 1) + (kind === 'speaking' ? 5 : 0) + (kind === 'checkpoint' ? 10 : 0);

/** [card] as saved, or null for a new item; [right]: known at the first try. Returns the data to save. */
export function review(card, right, eventually, today) {
  const old = card ?? { interval: 0, ease: 2.5, reps: 0, lapses: 0 };
  const recall = right ? 'good' : eventually ? 'hard' : 'again';
  const ease = Math.max(1.3, old.ease + { good: 0, hard: -0.15, again: -0.2 }[recall]);
  const interval = Math.min(365, recall === 'again' ? 1 : recall === 'hard' ? Math.max(1, Math.trunc(old.interval * 1.2))
    : old.reps === 0 ? 1 : old.reps === 1 ? 3 : Math.max(old.interval + 1, Math.trunc(old.interval * ease)));
  const reps = recall === 'again' ? 0 : old.reps + 1;
  return { interval, ease, reps, lapses: old.lapses + (recall === 'again' && old.reps > 0 ? 1 : 0), due: addDays(today, interval), learned: reps >= 2 || !!old.learned || old.reps >= 2, last: today };
}
