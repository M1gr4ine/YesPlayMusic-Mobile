'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { parseLrc, activeIndex, timestampMs } = require('../../assets/lyrics.js');

test('parses one, two and three decimal timestamp digits', () => {
  assert.equal(timestampMs('01:02.3'), 62300);
  assert.equal(timestampMs('01:02.34'), 62340);
  assert.equal(timestampMs('01:02.345'), 62345);
  assert.equal(timestampMs('x'), null);
});

test('expands multiple timestamps and applies a signed offset', () => {
  const lines = parseLrc('[offset:-250]\n[00:01.00][00:02.00]同一句歌词\n[00:03.00]下一句');
  assert.deepEqual(lines, [
    { time: 750, text: '同一句歌词', translation: '' },
    { time: 1750, text: '同一句歌词', translation: '' },
    { time: 2750, text: '下一句', translation: '' }
  ]);
});

test('pairs translation lines without losing untimed metadata or blank lyrics', () => {
  const lines = parseLrc('[ar:歌手]\n[00:04.00]远处的灯\n[00:04.00]');
  assert.deepEqual(lines, [{ time: 4000, text: '远处的灯', translation: '' }]);
  const paired = parseLrc('[00:04.00]远处的灯', '[00:04.00]远方灯火');
  assert.deepEqual(paired, [{ time: 4000, text: '远处的灯', translation: '远方灯火' }]);
});

test('translation drift is inclusive at 300 ms and QQ placeholders never create lines', () => {
  for (const delta of [-301, -300, -1, 0, 1, 300, 301]) {
    const lines = parseLrc('[00:02]a\n[00:05]b', `[offset:${delta}]\n[00:02]//\n[00:05]B`);
    assert.equal(lines[0].translation, '');
    assert.equal(lines.length, Math.abs(delta) <= 300 ? 2 : 3);
    assert.equal(lines.find(line => line.translation === 'B').time, Math.abs(delta) <= 300 ? 5000 : 5000 + delta);
  }
});

test('filters known timed metadata while retaining sections and text after tags', () => {
  const primary = '[ti:Like Him]\n[ar:Artist]\n[00:00.00][ti:Like Him]\n'
    + '[00:01.00][Intro: spoken]\n[00:02.00][Verse 1]\n[00:03.00][Chorus]\n'
    + '[00:04.00][note: keep this]\n[00:05.00][AR:Artist][al:Album]Real lyric\n'
    + '[00:06.00][length:3:45][au:Writer][offset:5][re:App][ve:1][by:Editor]\n[00:07.00][tool:editor]\n'
    + '[00:08.00][00:09.00][Intro: repeat]';
  const translated = '[00:01.00][Intro: 翻译]\n[00:05.00][by:Editor]译文\n[00:06.00][ve:1]';
  assert.deepEqual(parseLrc(primary, translated), [
    { time: 1000, text: '[Intro: spoken]', translation: '[Intro: 翻译]' },
    { time: 2000, text: '[Verse 1]', translation: '' },
    { time: 3000, text: '[Chorus]', translation: '' },
    { time: 4000, text: '[note: keep this]', translation: '' },
    { time: 5000, text: 'Real lyric', translation: '译文' },
    { time: 8000, text: '[Intro: repeat]', translation: '' },
    { time: 9000, text: '[Intro: repeat]', translation: '' }
  ]);
});

test('seeking returns the predecessor in every sparse four-stamp timeline, including offset collisions', () => {
  for (let mask = 0; mask < 16; mask++) {
    for (const offset of [-2000, 0, 250]) {
      const stamps = [1, 2, 3, 4].filter(t => mask & (1 << (t - 1)));
      const source = stamps.reverse().map(t => `[00:0${t}]t${t}`).join('\n');
      const lines = parseLrc(`[offset:${offset}]\n${source}`);
      const times = [...new Set(stamps.map(t => Math.max(0, t * 1000 + offset)))].reverse();
      assert.deepEqual(lines.map(line => line.time), times);
      for (const position of [0, ...times.flatMap(t => [t - 1, t, t + 1])]) {
        const expected = times.filter(t => t <= Math.max(0, position)).length - 1;
        assert.equal(activeIndex(lines, position), expected, `${mask}, ${offset}, ${position}`);
      }
    }
  }
});
