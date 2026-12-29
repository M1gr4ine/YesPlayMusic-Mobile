'use strict';

// Optional offline benchmark. Run with Node and Playwright, passing an assets directory per build.
const { chromium } = require('playwright');
const { readFileSync } = require('node:fs');
const { resolve } = require('node:path');
const { pathToFileURL } = require('node:url');
const assert = require('node:assert/strict');

async function benchmark(browser, root, motion) {
  const page = await browser.newPage({ viewport: { width: 390, height: 844 }, reducedMotion: motion ? 'no-preference' : 'reduce' });
  const errors = [];
  page.on('pageerror', error => errors.push(error.message));
  const app = readFileSync(resolve(root, 'app.js'), 'utf8');
  await page.route('**/*', route => {
    const url = route.request().url();
    if (!url.startsWith('file:')) return route.abort();
    if (!url.endsWith('/app.js')) return route.continue();
    // Expose just the initial fixture setup in this isolated page. Events run the shipped handlers.
    const body = app.replace(/\}\)\(\);\s*$/, 'window.fixture = {state, renderTab, renderLyrics, updatePlayerChrome, updateLyricsActive, favoriteTrackKey};\n})();');
    return route.fulfill({ contentType: 'text/javascript', body });
  });
  await page.goto(pathToFileURL(resolve(root, 'index.html')).href);
  const result = motion ? await measureMotion(page) : await page.evaluate(() => {
    const { state, renderTab } = window.fixture;
    const tracks = Array.from({ length: 500 }, (_, i) => ({
      id: String(i + 1), title: '合成曲目 ' + i, artist: '歌手 ' + i, provider: 'netease', duration: 180000
    }));
    Object.assign(state, { tab: 'library', account: { userId: '123' }, playlistKind: 'playlist', playlistId: '456',
      playlist: { id: '456', name: '合成歌单', creatorUserId: '123', subscribed: false, specialType: 0, tracks } });
    renderTab();
    const root = document.querySelector('#tab-content');
    const button = text => [...root.querySelectorAll('button')].find(node => node.textContent === text);
    function measure(step) {
      const samples = [];
      for (let batch = 0; batch < 9; batch++) {
        const start = performance.now();
        for (let i = 0; i < 4; i++) {
          step(i % 2);
          void root.offsetHeight; // Include synchronous layout but not painting or display latency.
        }
        if (batch >= 2) samples.push((performance.now() - start) / 4);
      }
      return samples.sort((a, b) => a - b)[3];
    }
    button('移除歌曲').click();
    const checkbox = () => root.querySelectorAll('.playlist-editor-track input')[250];
    const selectMs = measure(() => checkbox().click());
    if (checkbox().checked || !button('检查所选歌曲').disabled) throw Error('Selection failed to reset');
    checkbox().click();
    button('检查所选歌曲').click();
    const selected = root.querySelector('.playlist-editor-review-list li').textContent;
    button('取消编辑').click();
    button('放弃更改').click();
    button('调整顺序').click();
    const row = i => root.querySelectorAll('.playlist-editor-order-row')[i];
    const move = down => row(250 - down).querySelectorAll('button')[down].click();
    const reorderMs = measure(move);
    if (!button('保存顺序').disabled) throw Error('Order failed to reset');
    move(0);
    const moved = row(249).querySelector('strong').textContent;
    return { selectMs, reorderMs, selected, moved };
  });
  assert.deepEqual(errors, []);
  await page.close();
  if (motion) return { assets: root, ...result };
  assert.equal(result.selected, '合成曲目 250 · 歌手 250');
  assert.equal(result.moved, '合成曲目 250');
  return { assets: root, selectMs: result.selectMs, reorderMs: result.reorderMs };
}

// RAF intervals include host scheduling. Keep the cold observation separate from repeats.
async function measureMotion(page) {
  await page.evaluate(() => {
    const b = window.fixture, s = b.state;
    const queue = Array.from({ length: 500 }, (_, i) => ({
      id: String(i + 1), provider: 'netease', title: '合成曲目 ' + i, artist: '歌手', duration: 180000
    }));
    Object.assign(s.media, { queue, index: 0, track: queue[0], duration: 180000, position: 1000, playing: false });
    s.favorite.key = b.favoriteTrackKey(queue[0]);
    s.lyrics = Array.from({ length: 200 }, (_, i) => ({
      time: (i + 1) * 300, text: '合成歌词 ' + i, translation: '翻译 ' + i
    }));
    s.lyricsIndex = -2;
    s.homeLoaded = s.libraryLoaded = s.recentHistoryLoaded = true;
    b.renderTab();
    b.updatePlayerChrome();
    b.renderLyrics();
  });
  assert.equal(await page.locator('#lyrics-lines .lyric-line').count(), 200);
  const cdp = await page.context().newCDPSession(page);
  await cdp.send('Performance.enable');
  const metrics = async () => Object.fromEntries((await cdp.send('Performance.getMetrics')).metrics.map(m => [m.name, m.value]));
  const samples = [];
  for (let round = 0; round < 3; round++) {
    for (const action of ['open', 'lyrics', 'close', 'tab']) {
      if (action === 'tab') {
        await page.locator('button[data-tab="listen"]').click();
        await page.waitForTimeout(900);
      }
      const before = await metrics();
      const result = await page.evaluate(async action => {
        const b = window.fixture;
        const frame = () => new Promise(requestAnimationFrame);
        let last = await frame();
        const start = last, intervals = [];
        if (action === 'lyrics') {
          let i = 0;
          const timer = setInterval(() => {
            b.state.media.position = (10 + i++) * 300;
            b.updateLyricsActive();
            if (i === 4) clearInterval(timer);
          }, 300);
        } else {
          document.querySelector({ open: '#mini-open', close: '#player-collapse', tab: 'button[data-tab="library"]' }[action]).click();
        }
        while (last - start < (action === 'lyrics' ? 1500 : 1200)) {
          const now = await frame();
          intervals.push(now - last);
          last = now;
        }
        if (b.state.fullPlayer !== ['open', 'lyrics'].includes(action) || (action === 'tab' && b.state.tab !== 'library')) {
          throw Error('Unexpected state after ' + action);
        }
        intervals.sort((a, b) => a - b);
        return { count: intervals.length, p95Ms: intervals[Math.floor(intervals.length * .95)],
          maxMs: intervals.at(-1), over24: intervals.filter(t => t > 24).length, over50: intervals.filter(t => t > 50).length };
      }, action);
      const after = await metrics();
      samples.push({ round, action, ...result, layouts: after.LayoutCount - before.LayoutCount,
        layoutMs: (after.LayoutDuration - before.LayoutDuration) * 1000 });
    }
  }
  return { samples };
}

(async () => {
  const browser = await chromium.launch({ executablePath: process.env.CHROME_PATH });
  try {
    const motion = process.argv.includes('--motion');
    const roots = process.argv.slice(2).filter(arg => arg !== '--motion');
    for (const root of roots.length ? roots : ['assets']) {
      console.log(JSON.stringify(await benchmark(browser, root, motion), null, 2));
    }
  } finally {
    await browser.close();
  }
})();
