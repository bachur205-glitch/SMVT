// Strips Sefaria's markup from verse text.
export function clean(s, keepBold = false) {
  let t = String(s)
    .replace(/<sup[^>]*>.*?<\/sup>/g, '')
    .replace(/<i class="footnote">(?:<i>.*?<\/i>|.)*?<\/i>/g, '')
    .replace(/<span class="mam-spi-[^"]*">.*?<\/span>/g, ' ')
    .replace(/<br\s*\/?>/g, ' ')
    .replace(/&(nbsp|thinsp|ensp|emsp);/g, ' ');
  t = keepBold ? t.replace(/<(?!\/?b>)[^>]*>/g, '') : t.replace(/<[^>]*>/g, '');
  return t.replace(/\{[פס]\}/g, '').replace(/\s+/g, ' ').trim();
}

/** One chapter as [[mikra, targum, [rashi...]], ...]. */
export function verses(book, chapter, mikra, targum = [], rashi = []) {
  return mikra.map((verse, v) => {
    const t = targum[v];
    if (!verse || !t || !t.length) throw new Error(`Missing text at ${book} ${chapter}:${v + 1}`);
    const comments = [rashi[v] ?? []].flat(3).filter(Boolean);
    return [clean(verse), clean([t].flat().join(' ')), comments.map((x) => clean(x, true))];
  });
}
