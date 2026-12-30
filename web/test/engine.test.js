// node --test web/test   (after tools/web/build.py, which makes the content)
import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';
import * as E from '../js/engine.js';
import { Store } from '../js/store.js';
import { Stats, sessionEvent } from '../js/stats.js';

const dir = new URL('../build/site/content/', import.meta.url), read = f => JSON.parse(readFileSync(new URL(f, dir)));
const course = E.makeCourse(readdirSync(dir).filter(f => /^s\d/.test(f)).sort().map(read));
const memory = () => ({ text: null, load() { return this.text; }, save(t) { this.text = t; } });
/** The answer that must count as right. */
const right = ex => ex.type === 'match' ? [] : ex.accepted ? (ex.type === 'type' ? ex.accepted[0] : E.tokenize(ex.accepted[0])) : ex.correct;

test('answers are checked as in the app', () => {
  const ok = (given, accepted, note) => { const g = E.check(given, [].concat(accepted)); assert.equal(g.correct, true, `${given} / ${accepted}`); assert.equal(g.note, note, given); };
  const no = (given, accepted) => assert.equal(E.check(given, [].concat(accepted)).correct, false, `${given} / ${accepted}`);
  ok('cafe', 'café', 'accents'); ok('bonjourr', 'bonjour', 'typo'); ok('  HELLO!! ', 'hello'); ok("I'm Karim", 'I am Karim'); ok('21', 'vingt et un'); ok('twenty-one', '21');
  ok("I'm sure it's true", 'I am sure that it is true'); ok('17', 'dix-sept');
  no('', 'hello'); no('cat', 'hat'); no('I have 3 brothers', 'I have two brothers'); no('constructor', 'hello');
});

test('every lesson part and level test can be answered right, and nothing is left out', () => {
  assert.ok(course.lessons.length > 100);
  const make = E.generator(course);
  for (const k of course.lessons) {
    const parts = E.lessonParts(k);
    assert.deepEqual(parts.flatMap(p => p.words).sort((a, b) => a - b), [...k.words.keys()], k.id);
    assert.deepEqual(parts.flatMap(p => p.sentences).sort((a, b) => a - b), [...k.sentences.keys()], k.id);
  }
  for (const k of course.lessons.filter((_, i) => i % 7 === 0)) {
    const parts = E.lessonParts(k);
    parts.forEach((_, at) => sound(make.lesson(k, parts, at), k.id));
  }
  for (const l of course.levels.filter((_, i) => i % 4 === 0)) sound(make.test(l), 'test ' + l.ordinal);
});
function sound(exercises, where) {
  assert.ok(exercises.length > 0, where);
  for (const ex of exercises) {
    assert.equal(E.grade(ex, right(ex)).correct, true, `${where} ${JSON.stringify(ex)}`);
    if (ex.options) assert.equal(new Set(ex.options.map(o => o.text.toLowerCase())).size, ex.options.length, `${where} ${JSON.stringify(ex)}`);
  }
}

test('a wrong answer comes back, twice at most, and only the first try counts', () => {
  const ex = { type: 'type', items: ['a'], accepted: ['hello'] }, s = new E.Session([ex, { ...ex, items: ['b'] }]);
  s.submit('x'); s.advance(); s.submit('hello'); s.advance();
  for (let i = 0; i < 2; i++) { assert.ok(s.current); s.submit('x'); s.advance(); }
  assert.equal(s.current, undefined); assert.equal(s.accuracy, 50); assert.deepEqual([...s.missed], ['a']); assert.deepEqual([...s.good], ['b']);
});

test('streak: freezes, a lost streak, bought freezes', () => {
  const days = (from, n) => Array.from({ length: n }, (_, i) => E.addDays(from, i));
  assert.equal(E.streak(days('2026-12-10', 7)).freezes, 1);
  assert.equal(E.streak([...days('2026-12-10', 7), '2026-12-18']).current, 8);
  assert.equal(E.streak([...days('2026-12-10', 3), '2026-12-14']).current, 1);
  assert.equal(E.streak([...days('2026-12-10', 3), '2026-12-14'], ['2026-12-12']).current, 4);
  assert.equal(E.shownStreak(E.streak(days('2026-12-10', 3)), '2026-12-14'), 0);
  assert.equal(E.shownStreak(E.streak(days('2026-12-10', 3)), '2026-12-13'), 3);
});

test('a lesson pays once, unlocks the next, and survives a reload', async () => {
  const disk = memory(), store = await new Store(disk).open(), k = course.lessons[0], parts = E.lessonParts(k);
  store.start(1, 5);
  const play = () => parts.map((part, at) => { const s = new E.Session(E.generator(course).lesson(k, parts, at)); while (s.current) { s.submit(right(s.current)); s.advance(); } return store.finish({ kind: 'lesson', lesson: k, part, at, of: parts.length }, s, course); }).at(-1);
  assert.equal(E.lessonState(course, course.lessons[1], store.state()), 'locked');
  const first = play();
  assert.equal(first.accuracy, 100); assert.ok(first.xp >= 25); assert.equal(first.extended, true);
  assert.equal(E.lessonState(course, course.lessons[1], store.state()), 'open');
  assert.equal(play().xp, 0);
  await store.flush();
  const again = await new Store(disk).open();
  assert.equal(again.xp(), first.xp); assert.deepEqual(again.state(), store.state()); assert.equal(again.streak().current, 1);
});

test('merging never loses progress, and events are never replaced', () => {
  const s = new Store(memory(), 'fr', () => 100);
  s.put('lesson', 'fr|a', { n: 1, best: 90, last: '2026-12-20' });
  s.apply({ kind: 'lesson', key: 'fr|a', data: { n: 3, best: 70, last: '2026-12-10' }, ts: 200 });
  assert.deepEqual(s.data('lesson', 'fr|a'), { n: 3, best: 90, last: '2026-12-20' }); assert.equal(s.get('lesson', 'fr|a').dirty, true);
  s.put('xp', 'k', { xp: 30 }); s.apply({ kind: 'xp', key: 'k', data: { xp: 0 }, ts: 900 });
  assert.equal(s.xp(), 30);
  s.put('mistake', 'fr|m', { count: 1 }); s.apply({ kind: 'mistake', key: 'fr|m', data: {}, deleted: true, ts: 900 });
  assert.equal(s.mistakes().length, 0);
});

test('defaults from a first start never beat what an account already has', () => {
  const s = new Store(memory(), 'fr', () => 5000);
  s.start(1, 10);
  s.apply({ kind: 'pref', key: 'goal_time', data: { min: 30, next: 0, from: '' }, ts: 200 });
  s.apply({ kind: 'enrollment', key: 'fr', data: { explain: 'ur', start: 5, active: true }, ts: 200 });
  assert.equal(s.goal(), 30); assert.equal(s.data('enrollment', 'fr').explain, 'ur'); assert.equal(s.data('enrollment', 'fr').start, 5);
  s.setGoal(15); assert.ok(s.get('pref', 'goal_time').ts >= 5000); // a real choice counts
});

test('statistics: the same events as the app, and nothing without a yes', () => {
  const k = course.lessons[0], act = { kind: 'lesson', lesson: k, at: 1 }, s = { millis: 61_500, accuracy: 80, total: 7 };
  const base = { activity: 'Lesson', seconds: 61, level: 1, content_id: k.id, part: 2 };
  assert.deepEqual(sessionEvent(act, s, { partial: false }), ['lesson_completed', { ...base, score: 80 }]);
  assert.equal(sessionEvent(act, s, { partial: true })[0], 'session_done');
  assert.deepEqual(sessionEvent(act, s), ['session_quit', { ...base, answered: 7 }]);
  assert.deepEqual(sessionEvent({ kind: 'test', level: course.levels[1] }, s, { passed: false }), ['level_test_failed', { activity: 'LevelTest', seconds: 61, score: 80, level: 2 }]);
  const kept = new Map(), disk = { getItem: x => kept.get(x) ?? null, setItem: (x, v) => kept.set(x, v) }, stats = new Stats('G-TEST', disk);
  globalThis.gtag = () => assert.fail('sent without a yes');
  assert.equal(stats.open, true); stats.send('x', {});
  globalThis.document = { cookie: '' };
  stats.allow(false); stats.send('x', {}); assert.equal(stats.open, false); assert.equal(new Stats('G-TEST', disk).on, false);
  assert.equal(new Stats(undefined, null).open, false);
});

test('a lesson opened by a test in the app is open here too', () => {
  const s = new Store(memory(), 'fr', () => 5000), ids = course.levels[0].units.flatMap(u => u.lessons), at = i => E.lessonState(course, ids[i], s.state());
  s.start(1, 10); assert.equal(at(5), 'locked');
  s.apply({ kind: 'pref', key: `open|fr|${ids[5].id}`, data: { passed: true }, ts: 200 });
  assert.equal(at(5), 'open'); assert.equal(at(2), 'open'); assert.equal(at(6), 'locked');
  assert.equal(E.nextStep(course, s.state()).lesson.id, ids[5].id);
});
