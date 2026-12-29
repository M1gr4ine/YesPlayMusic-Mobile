(function (root, factory) {
  const api = factory();
  if (typeof module === 'object' && module.exports) module.exports = api;
  if (root) root.YPMLyrics = api;
})(typeof globalThis !== 'undefined' ? globalThis : this, function () {
  'use strict';

  function timestampMs(value) {
    const match = String(value).match(/^(\d+):(\d{1,2})(?:[.:](\d{1,3}))?$/);
    if (!match) return null;
    const fraction = match[3] || '0';
    const millis = Number(fraction.padEnd(3, '0'));
    return (Number(match[1]) * 60 + Number(match[2])) * 1000 + millis;
  }

  function readLrc(text) {
    const entries = [];
    const source = String(text || '').replace(/\r/g, '');
    const offsetMatch = source.match(/^\[offset:([+-]?\d+)\]/im);
    const offset = offsetMatch ? Number(offsetMatch[1]) : 0;

    for (const rawLine of source.split('\n')) {
      const line = rawLine.trim();
      if (!line) continue;
      const stamps = [];
      const stampPattern = /\[(\d+:\d{1,2}(?:[.:]\d{1,3})?)\]/g;
      const lyric = line.replace(stampPattern, (_, stamp) => {
        stamps.push(timestampMs(stamp) + offset);
        return '';
      }).trim()
        .replace(/^(?:\[(?:ti|ar|al|au|by|offset|re|ve|length|tool):[^\]\r\n]*\]\s*)+/i, '').trim();
      if (!lyric) continue;
      for (const time of stamps) entries.push({ time: Math.max(0, time), text: lyric });
    }

    return entries.sort((a, b) => a.time - b.time);
  }

  const TRANSLATION_TOLERANCE_MS = 300;

  function nearestTime(sortedTimes, target, tolerance) {
    let low = 0;
    let high = sortedTimes.length - 1;
    let best = null;
    while (low <= high) {
      const middle = (low + high) >> 1;
      const time = sortedTimes[middle];
      if (best === null || Math.abs(time - target) < Math.abs(best - target)) best = time;
      if (time < target) low = middle + 1;
      else if (time > target) high = middle - 1;
      else return time;
    }
    return best !== null && Math.abs(best - target) <= tolerance ? best : null;
  }

  function parseLrc(lyrics, translatedLyrics) {
    const primary = readLrc(lyrics);
    const translated = readLrc(translatedLyrics);
    const byTime = new Map();
    for (const item of primary) {
      const line = byTime.get(item.time) || { time: item.time, text: '', translation: '' };
      line.text = line.text ? `${line.text}\n${item.text}` : item.text;
      byTime.set(item.time, line);
    }
    // readLrc is sorted and Map retains the first insertion order of equal timestamps.
    const times = Array.from(byTime.keys());
    for (const item of translated) {
      // QQ marks untranslated lines with "//".
      if (/^\/+$/.test(item.text)) continue;
      // Translation timestamps can drift a few milliseconds from the original line.
      const key = nearestTime(times, item.time, TRANSLATION_TOLERANCE_MS) ?? item.time;
      const line = byTime.get(key) || { time: key, text: '', translation: '' };
      line.translation = line.translation ? `${line.translation}\n${item.text}` : item.text;
      byTime.set(key, line);
    }
    return Array.from(byTime.values()).sort((a, b) => a.time - b.time);
  }

  function activeIndex(lines, positionMs) {
    if (!Array.isArray(lines)) return -1;
    const position = Math.max(0, Number(positionMs) || 0);
    let low = 0;
    let high = lines.length;
    while (low < high) {
      const middle = low + Math.floor((high - low) / 2);
      if (lines[middle].time <= position) low = middle + 1;
      else high = middle;
    }
    return low - 1;
  }

  return { parseLrc, activeIndex, timestampMs };
});
