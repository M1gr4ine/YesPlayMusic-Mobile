'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { loadAppFunctions, fakeDocument } = require('./support/app-harness');

test('cover swipes ignore small movement and change tracks for deliberate swipes or flicks', () => {
  const { coverSwipeCommand } = loadAppFunctions(['coverSwipeCommand'], {});
  assert.equal(coverSwipeCommand(20, 360, 900), '');
  assert.equal(coverSwipeCommand(40, 360, 500), '');
  assert.equal(coverSwipeCommand(-80, 360, 0), 'next');
  assert.equal(coverSwipeCommand(80, 360, 0), 'previous');
  assert.equal(coverSwipeCommand(-30, 360, -700), 'next');
  assert.equal(coverSwipeCommand(30, 360, 700), 'previous');
  assert.equal(coverSwipeCommand(30, 360, -700), '');
});

test('native snapshots preserve and clamp player volume with an older-snapshot default', () => {
  const { normalizeMediaState } = loadAppFunctions(['normalizeMediaState'], {
    normalizeTrack: value => value || null,
    normalizeLyricTarget: value => value,
    mediaQueue: () => []
  });
  assert.equal(normalizeMediaState({ volume: 0.35 }).volume, 0.35);
  assert.equal(normalizeMediaState({ volume: 0 }).volume, 0);
  assert.equal(normalizeMediaState({ volume: -0.25 }).volume, 0);
  assert.equal(normalizeMediaState({ volume: 1.5 }).volume, 1);
  assert.equal(normalizeMediaState({}).volume, 1);
  assert.equal(normalizeMediaState({ volume: null }).volume, 1);
});

test('deck panel controls expand, switch panels and collapse the selected panel', () => {
  const state = { settings: { uiStyle: 'immersive' }, playerExpanded: false, playerView: 'lyrics' };
  const calls = [];
  const app = loadAppFunctions(['hasPlayerDeck', 'showPlayerPanel'], {
    state,
    setPlayerView(view, options) { calls.push(['view', view, options?.instant]); state.playerView = view; },
    collapsePlayerPanels() { calls.push(['collapse']); state.playerExpanded = false; },
    playerExpandedTop: () => 380,
    settlePlayerOverview(top) { calls.push(['expand', top]); state.playerExpanded = true; }
  });
  app.showPlayerPanel('lyrics');
  assert.deepEqual(calls, [['view', 'lyrics', true], ['expand', 380]]);
  calls.length = 0;
  app.showPlayerPanel('queue');
  assert.deepEqual(calls, [['view', 'queue', false]]);
  calls.length = 0;
  app.showPlayerPanel('queue');
  assert.deepEqual(calls, [['collapse']]);
  calls.length = 0;
  state.settings.uiStyle = 'classic';
  app.showPlayerPanel('lyrics');
  assert.deepEqual(calls, [['view', 'lyrics', undefined]]);
});

test('immersive caption follows current lyric and translation setting, including empty states', () => {
  const state = { settings: { uiStyle: 'immersive', lyricsTranslation: true }, media: { track: { id: '1' } },
    lyrics: [{ text: '第一句', translation: 'First line' }, { text: '第二句', translation: 'Second line' }], lyricsLoading: false };
  const caption = { firstElementChild: { textContent: '' }, lastElementChild: { textContent: '' } };
  const app = loadAppFunctions(['updateDeckCaption'], { state, $: () => caption });
  app.updateDeckCaption(0);
  assert.equal(caption.firstElementChild.textContent, '第一句');
  assert.equal(caption.lastElementChild.textContent, 'First line');
  app.updateDeckCaption(1);
  assert.equal(caption.firstElementChild.textContent, '第二句');
  assert.equal(caption.lastElementChild.textContent, 'Second line');
  state.settings.lyricsTranslation = false;
  app.updateDeckCaption(1);
  assert.equal(caption.lastElementChild.textContent, '');
  app.updateDeckCaption(-1);
  assert.equal(caption.firstElementChild.textContent, '前奏');
  state.lyrics = []; state.lyricsLoading = true;
  app.updateDeckCaption(-1);
  assert.equal(caption.firstElementChild.textContent, '正在获取歌词…');
  state.lyricsLoading = false;
  app.updateDeckCaption(-1);
  assert.equal(caption.firstElementChild.textContent, '暂无可同步的歌词');
});

test('edition heading and queue number track real song metadata and handle empty queue', () => {
  const $ = fakeDocument();
  const state = { media: { index: 0 } };
  const app = loadAppFunctions(['updateDeckTrack', 'updateDeckNumber'], { state, $ });
  app.updateDeckTrack({ title: '第一首', artist: '歌手', album: '专辑' });
  assert.equal($('#edition-title').textContent, '专辑');
  assert.equal($('#deck-track').textContent, '第一首 · 歌手');
  app.updateDeckNumber();
  assert.equal($('#edition-number').textContent, '01');
  assert.equal($('#edition-code').textContent, 'YPM–01');
  state.media.index = 101; app.updateDeckNumber();
  assert.equal($('#edition-number').textContent, '102');
  assert.equal($('#edition-code').textContent, 'YPM–102');
  state.media.index = -1; app.updateDeckNumber();
  assert.equal($('#edition-number').textContent, '—');
  app.updateDeckTrack(null);
  assert.equal($('#edition-title').textContent, 'YesPlayMusic');
  assert.equal($('#deck-track').textContent, '');
});

test('immersive player sets readable system chrome in light theme and restores it on close', () => {
  const calls = [];
  const state = { fullPlayer: false, settings: { theme: 'light', uiStyle: 'immersive' } };
  const $ = fakeDocument();
  const app = loadAppFunctions(['syncSystemChrome'], {
    state, $,
    window: { matchMedia: () => ({ matches: false }), Native: { chrome: dark => calls.push(dark) } }
  });
  app.syncSystemChrome();
  state.fullPlayer = true; app.syncSystemChrome();
  state.fullPlayer = false; app.syncSystemChrome();
  assert.deepEqual(calls, [false, true, false]);
  $('#app').classList.add('has-home-reel');
  app.syncSystemChrome();
  assert.equal(calls.at(-1), true);
  $('#app').classList.remove('has-home-reel');
  app.syncSystemChrome();
  assert.equal(calls.at(-1), false);
  state.settings.uiStyle = 'swiss'; state.fullPlayer = true; app.syncSystemChrome();
  assert.equal(calls.at(-1), false);
  state.settings.theme = 'dark'; app.syncSystemChrome();
  assert.equal(calls.at(-1), true);
});

test('home recommendations open the chosen playlist or play the actual daily queue', () => {
  const songs = [{ title: '回声', artist: '夏屿', artwork: 'cover-1' }, { title: '晴日' }];
  const playlist = { id: '1001', name: '日落', count: 14, creator: '小青', artwork: 'cover-2' };
  const state = { settings: { uiStyle: 'immersive' }, home: { songs } };
  const actions = [];
  const app = loadAppFunctions(['renderHomeFeature'], {
    state,
    renderFeature: (data, subtitle, click) => ({ data, subtitle, click }),
    openPlaylist: id => actions.push(['open', id]),
    playTracks: (tracks, index) => actions.push(['play', tracks, index])
  });
  const card = app.renderHomeFeature(playlist, 1);
  assert.equal(card.data.title, playlist.name);
  assert.equal(card.data.artwork, playlist.artwork);
  assert.equal(card.subtitle, '14 首歌曲 · 小青');
  card.click();
  const daily = app.renderHomeFeature(null, 2);
  assert.equal(daily.data.title, songs[0].title);
  assert.equal(daily.data.artwork, songs[0].artwork);
  daily.click();
  state.settings.uiStyle = 'swiss';
  const swiss = app.renderHomeFeature(null, 0);
  assert.equal(swiss.data.title, '每日推荐');
  swiss.click();
  assert.deepEqual(actions, [['open', playlist.id], ['play', songs, 0], ['play', songs, 0]]);
});
