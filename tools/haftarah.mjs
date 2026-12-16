// Which haftarah each custom reads on a given Shabbos. Rules and data follow opentorah (Apache 2.0).
import {readFileSync} from 'node:fs';

const data = JSON.parse(readFileSync(new URL('./haftarot.json', import.meta.url), 'utf8'));
// Only these three minhagim are offered. The others still resolve through their parents.
const HEBREW = {Ashkenaz: 'אשכנז', Sefard: 'ספרד', Chabad: 'חב״ד'};
export const CUSTOMS = Object.keys(HEBREW).map((en) => ({en, he: HEBREW[en]}));
const parent = Object.fromEntries(data.customs.map((c) => [c.en, c.parent]));

// Hebrew calendar arithmetic. Months: Nisan=1 ... Tishrei=7, Tevet=10, Adar=12, Adar II=13.
const leap = (y) => (7 * y + 1) % 19 < 7;
function elapsed(y) {
  const months = Math.floor((235 * y - 234) / 19);
  const parts = 12084 + 13753 * months;
  const day = months * 29 + Math.floor(parts / 25920);
  return (3 * (day + 1)) % 7 < 3 ? day + 1 : day;
}
function newYear(y) {
  const [prev, now, next] = [elapsed(y - 1), elapsed(y), elapsed(y + 1)];
  return now + (next - now === 356 ? 2 : now - prev === 382 ? 1 : 0);
}
function monthLength(m, y) {
  const length = newYear(y + 1) - newYear(y);
  if ([2, 4, 6, 10, 13].includes(m)) return 29;
  if (m === 12 && !leap(y)) return 29;
  if (m === 8 && length % 10 !== 5) return 29;
  if (m === 9 && length % 10 === 3) return 29;
  return 30;
}
const monthOrder = (y) => [7, 8, 9, 10, 11, 12, ...(leap(y) ? [13] : []), 1, 2, 3, 4, 5, 6];
/** A serial day number for a Hebrew date. */
export function serial(day, month, year) {
  let n = newYear(year) + day - 1;
  for (const m of monthOrder(year)) {
    if (m === month) return n;
    n += monthLength(m, year);
  }
  throw new Error(`No month ${month} in ${year}`);
}
// 1 Tishrei 5787 was Saturday 12 September 2026.
const EPOCH = serial(1, 7, 5787);
export function hebrewDate(date) {
  const n = EPOCH + Math.round((Date.UTC(date.getFullYear(), date.getMonth(), date.getDate()) - Date.UTC(2026, 8, 12)) / 86400000);
  let year = date.getFullYear() + 3761;
  while (newYear(year) > n) year--;
  while (newYear(year + 1) <= n) year++;
  let day = n - newYear(year);
  for (const month of monthOrder(year)) {
    if (day < monthLength(month, year)) return {day: day + 1, month, year, n};
    day -= monthLength(month, year);
  }
  throw new Error('bad date');
}

const normal = (s) => s.toLowerCase().replace(/[^a-z]/g, '');
// Hebcal's parsha names, in Torah order (same order as the data).
const PARSHIYOT = ['Bereshit', 'Noach', 'Lech-Lecha', 'Vayera', 'Chayei Sara', 'Toldot', 'Vayetzei', 'Vayishlach',
  'Vayeshev', 'Miketz', 'Vayigash', 'Vayechi', 'Shemot', 'Vaera', 'Bo', 'Beshalach', 'Yitro', 'Mishpatim', 'Terumah',
  'Tetzaveh', 'Ki Tisa', 'Vayakhel', 'Pekudei', 'Vayikra', 'Tzav', 'Shmini', 'Tazria', 'Metzora', 'Achrei Mot',
  'Kedoshim', 'Emor', 'Behar', 'Bechukotai', 'Bamidbar', 'Nasso', "Beha'alotcha", "Sh'lach", 'Korach', 'Chukat',
  'Balak', 'Pinchas', 'Matot', 'Masei', 'Devarim', 'Vaetchanan', 'Eikev', "Re'eh", 'Shoftim', 'Ki Teitzei',
  'Ki Tavo', 'Nitzavim', 'Vayeilech', "Ha'azinu", 'Vezot Haberakhah'].map(normal);

function week(name) {
  const i = PARSHIYOT.indexOf(normal(name));
  if (i < 0) throw new Error(`Unknown parsha: ${name}`);
  return data.weeks[i];
}

/** A custom without its own entry follows its parent. */
export function find(readings, custom) {
  for (let c = custom; c; c = parent[c]) if (readings[c]) return readings[c];
  return null;
}
const under = (custom, root) => {
  for (let c = custom; c; c = parent[c]) if (c === root) return true;
  return false;
};

/** @returns {{note: string, readings: Array<Array<[string,string,string]>>}} one reading per CUSTOMS entry */
export function haftarah(parshiyot, date) {
  const first = week(parshiyot[0]);
  const second = parshiyot[1] && week(parshiyot[1]);
  const {day, month, year, n} = hebrewDate(date);
  const notes = [];

  let pick = (c) => {
    const w = !second || first.precedence.some((root) => under(c, root)) ? first : second;
    return [...find(w.r, c)];
  };
  const replaceAll = (readings) => { pick = (c) => [...find(readings, c)]; };

  const shabbosBefore = (d) => d - (((d - EPOCH) % 7 + 7) % 7 || 7);
  const onOrBefore = (d) => shabbosBefore(d + 1);
  const adar = leap(year) ? 13 : 12;
  const chanukah = n - serial(25, 9, year) + 1;
  const hachodesh = onOrBefore(serial(1, 1, year));

  // Corrections to the weekly reading.
  if (month === 6 && day === 14 && normal(parshiyot[0]) === normal('Ki Teitzei')) {
    const before = pick;
    pick = (c) => (c === 'Chabad' ? [...before(c), ...find(week("Re'eh").r, c)] : before(c));
  }
  if (month === 7 && day >= 3 && day <= 8) { replaceAll(week('Vayeilech').r); notes.push('שבת שובה'); }
  if (normal(parshiyot[0]) === 'pinchas' && n > serial(17, 4, year)) replaceAll(week('Matot').r);
  if (chanukah >= 1 && chanukah <= 8) {
    replaceAll(data.special[chanukah < 8 ? 'Chanukah1' : 'Chanukah2']);
    notes.push('שבת חנוכה');
  }

  let special = true;
  if (n === onOrBefore(serial(1, adar, year))) { replaceAll(data.special.ParshasShekalim); notes.push('שקלים'); }
  else if (n === shabbosBefore(serial(14, adar, year))) { replaceAll(data.special.ParshasZachor); notes.push('זכור'); }
  else if (n === shabbosBefore(hachodesh)) { replaceAll(data.special.ParshasParah); notes.push('פרה'); }
  else if (n === hachodesh) { replaceAll(data.special.ParshasHachodesh); notes.push('החודש'); }
  else if (n === shabbosBefore(serial(15, 1, year))) {
    const before = pick;
    const erevPesach = day === 14;
    // Chabad reads it only when Shabbos HaGadol is Erev Pesach.
    pick = (c) => (c === 'Chabad' && !erevPesach ? before(c) : [...find(data.special.ShabbosHagodol, c)]);
    notes.push('שבת הגדול');
  } else special = false;

  const add = (readings, before) => (c) => [...before(c), ...(find(readings, c) || [])];
  const monthDays = monthLength(month, year);
  const isRoshChodesh = day === 1 || day === 30;
  const order = monthOrder(year);
  const nextMonth = order[(order.indexOf(month) + 1) % order.length];
  const roshChodeshOf = day === 1 ? month : day === 30 ? nextMonth : 0;
  const tomorrowOf = day === monthDays || (day === 29 && monthDays === 30) ? nextMonth : 0;

  if (isRoshChodesh && roshChodeshOf !== 7) {
    const replace = !special && roshChodeshOf !== 10 && roshChodeshOf !== 5;
    const before = pick;
    pick = (c) => (replace && (roshChodeshOf !== 6 || c === 'Chabad')
      ? [...find(data.special.RoshChodesh, c)]
      : add(data.special['RoshChodesh+'], before)(c));
    notes.push('ראש חודש');
  }
  if (tomorrowOf && tomorrowOf !== 7) {
    const replace = !special && !isRoshChodesh && ![10, 5, 6].includes(tomorrowOf);
    const before = pick;
    pick = (c) => (replace && c !== 'Fes'
      ? [...find(data.special.ErevRoshChodesh, c)]
      : add(data.special['ErevRoshChodesh+'], before)(c));
    if (replace) notes.push('מחר חודש');
  }
  return {note: notes.join(' · '), readings: CUSTOMS.map((c) => pick(c.en))};
}
