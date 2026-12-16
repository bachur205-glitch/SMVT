// Runs on GitHub Actions: downloads the text from Sefaria and builds the weekly schedule with Hebcal.
// Any missing or mismatched data stops the build.
import {writeFileSync, mkdirSync} from 'node:fs';
import {HebrewCalendar, HDate} from '@hebcal/core';
import {getLeyningForParsha} from '@hebcal/leyning';
import {clean, verses} from './clean.mjs';
import {CUSTOMS, find, haftarah} from './haftarah.mjs';
import haftarot from './haftarot.json' with {type: 'json'};

const OUT = 'app/src/main/assets';
const BOOKS = ['Genesis', 'Exodus', 'Leviticus', 'Numbers', 'Deuteronomy'];
const INDEX = 'https://raw.githubusercontent.com/Sefaria/Sefaria-Export/master/books.json';

async function getJson(url) {
  for (let attempt = 1; ; attempt++) {
    try {
      const r = await fetch(url);
      if (!r.ok) throw new Error(`HTTP ${r.status}`);
      return await r.json();
    } catch (e) {
      if (attempt === 4) throw new Error(`${url}: ${e.message}`);
      await new Promise((done) => setTimeout(done, attempt * 3000));
    }
  }
}

const index = await getJson(INDEX);
const entries = Array.isArray(index) ? index : index.books;

async function text(title, preferred) {
  const found = entries.filter((e) => e.title === title && e.language === 'Hebrew');
  const pick = preferred.map((re) => found.find((e) => re.test(e.versionTitle))).find(Boolean);
  if (!pick) throw new Error(`No Hebrew version of ${title}. Found: ${found.map((e) => e.versionTitle)}`);
  console.log(`${title}: ${pick.versionTitle}`);
  return (await getJson(pick.json_url.replaceAll(' ', '%20'))).text;
}

mkdirSync(`${OUT}/text`, {recursive: true});
const counts = {};
for (const book of BOOKS) {
  const mikra = await text(book, [/^Tanach with Ta'amei Hamikra$/i, /Miqra according to the Masorah/i, /^merged$/i]);
  const targum = await text(`Onkelos ${book}`, [/^merged$/i, /./]);
  const rashi = await text(`Rashi on ${book}`, [/^merged$/i, /./]);
  const out = {};
  counts[book] = [];
  mikra.forEach((chapter, c) => {
    out[c + 1] = verses(book, c + 1, chapter, targum[c], rashi[c]);
    counts[book].push(chapter.length);
  });
  writeFileSync(`${OUT}/text/${book}.json`, JSON.stringify(out));
}

// Every prophet that the offered minhagim read from.
const prophets = new Set();
for (const group of [...haftarot.weeks.map((w) => w.r), ...Object.values(haftarot.special)]) {
  for (const c of CUSTOMS) for (const [book] of find(group, c.en) ?? []) prophets.add(book);
}
for (const book of prophets) {
  const chapters = await text(book, [/^Tanach with Ta'amei Hamikra$/i, /Miqra according to the Masorah/i, /^merged$/i]);
  const out = {};
  chapters.forEach((chapter, c) => { out[c + 1] = chapter.map((v) => clean(v)); });
  counts[book] = chapters.map((chapter) => chapter.length);
  writeFileSync(`${OUT}/text/${book}.json`, JSON.stringify(out));
}

/** Adds the haftarah of every custom, storing each distinct reading once. */
function addHaftarah(week, parshiyot, date) {
  const {note, readings} = haftarah(parshiyot, date);
  const distinct = [];
  week.hc = readings.map((spans) => {
    for (const [book, from, to] of spans) {
      for (const ref of [from, to]) {
        const [c, v] = ref.split(':').map(Number);
        if (!(v >= 1 && v <= counts[book]?.[c - 1])) throw new Error(`Haftarah: bad reference ${book} ${ref}`);
      }
    }
    const key = JSON.stringify(spans);
    if (!distinct.includes(key)) distinct.push(key);
    return distinct.indexOf(key);
  });
  week.h = distinct.map((k) => JSON.parse(k));
  if (note) week.n = note;
  return week;
}

const iso = (d) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;

function entry(date, he, book, ranges) {
  if (ranges.length !== 7) throw new Error(`${he}: expected 7 aliyot`);
  for (const ref of ranges.flat()) {
    const [c, v] = ref.split(':').map(Number);
    if (!(v >= 1 && v <= counts[book]?.[c - 1])) throw new Error(`${he}: bad reference ${book} ${ref}`);
  }
  return {d: iso(date), he, b: book, a: ranges};
}

function schedule(il) {
  const start = new Date(2026, 8, 1);
  const end = new Date(2046, 11, 31);
  const out = [];
  for (const ev of HebrewCalendar.calendar({start, end, il, sedrot: true, noHolidays: true})) {
    if (!ev.getDesc().startsWith('Parashat')) continue;
    const reading = getLeyningForParsha(ev.parsha);
    const aliyot = [1, 2, 3, 4, 5, 6, 7].map((n) => reading.fullkriyah[n]);
    const he = clean(ev.render('he-x-NoNikud')).replace(/^פרשת\s+/, '');
    const date = ev.getDate().greg();
    out.push(addHaftarah(entry(date, he, aliyot[0].k, aliyot.map((x) => [x.b, x.e])), ev.parsha, date));
  }
  // V'Zot HaBracha has no Shabbat of its own: show it until Hoshana Rabbah ends.
  const bracha = [['33:1', '33:7'], ['33:8', '33:12'], ['33:13', '33:17'], ['33:18', '33:21'],
    ['33:22', '33:26'], ['33:27', '33:29'], ['34:1', '34:12']];
  for (let year = 5787; year <= 5806; year++) {
    const date = new HDate(21, 'Tishrei', year).greg();
    out.push(addHaftarah(entry(date, 'וזאת הברכה', 'Deuteronomy', bracha), ['Vezot Haberakhah'], date));
  }
  return out.sort((a, b) => a.d.localeCompare(b.d));
}

const data = {customs: CUSTOMS.map((c) => ({en: c.en, he: c.he})), diaspora: schedule(false), il: schedule(true)};
if (data.diaspora.length < 900) throw new Error(`Schedule too short: ${data.diaspora.length}`);
writeFileSync(`${OUT}/schedule.json`, JSON.stringify(data));
console.log(`Schedule: ${data.diaspora.length} diaspora, ${data.il.length} Israel readings`);
