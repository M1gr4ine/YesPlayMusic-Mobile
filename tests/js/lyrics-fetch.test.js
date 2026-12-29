'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const lyricsModule = require('../../assets/lyrics.js');
const { loadAppFunctions } = require('./support/app-harness');

function createLyricsHarness(responder) {
  const requests = [];
  const timers = [];
  const state = {
    media: { track: null, queue: [], index: -1, playing: false, buffering: false, source: '', lyricsTargets: [], error: null },
    lyrics: [],
    lyricsLoading: false,
    lyricsIndex: -2,
    lyricsGeneration: 0
  };
  const lyricsSession = {
    trackIdentity: '',
    inFlight: false,
    resolvedKey: '',
    hasLines: false,
    hasTranslation: false,
    retriedError: false,
    tried: new Map(),
    retryTimer: 0
  };
  let rawStateJson = '';
  const app = loadAppFunctions([
    'artistNames', 'artistAliasNames', 'artistMembers', 'artistRefs', 'normalizeTrack', 'mediaQueue',
    'normalizeLyricTarget', 'normalizeMediaState', 'lyricsText', 'resolveLyricsTargets',
    'lyricsTimelinesCompatible', 'resetLyricsSession', 'requestLyricTarget',
    'fetchLyricsForCurrent', 'pollMediaState', 'favoriteTrackKey', 'favoriteProvider'
  ], {
    state,
    lyricsSession,
    lastProcessedMediaJson: null,
    pendingPlayerModes: null,
    mediaQueueCache: { version: -1, queue: [] },
    safeHttpsUrl: value => String(value || ''),
    nativeReady: () => true,
    parseNativeObject: (raw, fallback) => {
      try { return JSON.parse(raw); } catch (_) { return fallback; }
    },
    applyPendingPlayerModes: () => {},
    animateMiniTrackHandoff: () => null,
    finishMiniTrackHandoff: () => {},
    updatePlayerChrome: () => {},
    updateProgress: () => {},
    updateLyricsActive: () => {},
    loadRecentHistory: () => {},
    renderLyrics() {},
    document: { hidden: false },
    setTimeout: (fn, ms) => {
      const id = timers.length + 1;
      timers.push({ id, fn, ms, cleared: false });
      return id;
    },
    clearTimeout: id => {
      const entry = timers.find(t => t.id === id);
      if (entry) entry.cleared = true;
    },
    request: (method, args) => {
      requests.push({ method, args: JSON.parse(JSON.stringify(args)) });
      return responder(method, args, requests.length);
    },
    window: {
      YPMLyrics: lyricsModule,
      Native: {
        getState: () => rawStateJson
      }
    }
  });

  const poll = payload => {
    rawStateJson = JSON.stringify(payload);
    app.pollMediaState();
  };
  const flushMicrotasks = () => new Promise(resolve => setImmediate(resolve));

  return { app, state, requests, timers, poll, flushMicrotasks };
}

const netease = { provider: 'netease', id: '101' };
const qq = { provider: 'qq', id: 'SampleQQ' };
const crossSource = [[netease, qq], [qq, netease]];
const trackFor = target => ({ ...target, id: target.provider === 'qq' ? 'qq:' + target.id : target.id, title: 'Fixture' });
const lyricsResponse = (lyric, translation = '') => ({ code: 200, lrc: { lyric }, tlyric: { lyric: translation } });
const requestFor = ({ provider, id }) => provider === 'qq'
  ? { method: 'qqLyrics', args: { mid: id, qqMid: id, provider } }
  : { method: 'lyrics', args: { id, provider } };

test('a saved QQ mapping cannot supply alternate lyrics before this playback verifies it', async () => {
  for (const version of [undefined, 1, 2, 3]) {
    const ctx = createLyricsHarness(async () => lyricsResponse(''));
    ctx.poll({
      track: { ...trackFor(netease), qqMid: qq.id, qqMidVersion: version, mediaMid: 'StreamMid' },
      source: 'qq', lyricsTargets: [{ provider: 'qq', id: netease.id }, { provider: 'netease', id: qq.id }]
    });
    await ctx.flushMicrotasks();
    assert.deepEqual(ctx.requests, [requestFor(netease)]);
  }
});

for (const [catalog, alternate] of crossSource) {
  test(`lyrics keep catalog identity through a ${catalog.provider} to ${alternate.provider} stream handoff`, async () => {
    for (const primaryHasLyrics of [false, true]) {
      for (const alternateArrivesLate of [false, true]) {
        const payload = lyricsResponse('[00:03]Fixture line', '[00:03]测试行');
        const ctx = createLyricsHarness(async (_, __, count) =>
          primaryHasLyrics || count > 1 ? payload : lyricsResponse(''));
        const track = trackFor(catalog);
        ctx.poll({
          track, source: alternate.provider, buffering: true,
          lyricsTargets: alternateArrivesLate ? [catalog] : [catalog, alternate]
        });
        await ctx.flushMicrotasks();
        assert.deepEqual(ctx.requests, (primaryHasLyrics || alternateArrivesLate ? [catalog] : [catalog, alternate]).map(requestFor));

        ctx.poll({
          track: { ...track, qqMid: qq.id, qqMidVersion: 3 },
          source: alternate.provider, playing: true, lyricsTargets: [catalog, alternate, alternate]
        });
        await ctx.flushMicrotasks();
        assert.deepEqual(ctx.requests, (primaryHasLyrics ? [catalog] : [catalog, alternate]).map(requestFor));
        assert.equal(ctx.state.lyrics[0].translation, '测试行');
      }
    }
  });

  test(`a ${catalog.provider} lyric stays visible until a compatible ${alternate.provider} translation arrives`, async () => {
    for (const compatible of [false, true]) {
      let finishTranslation;
      const ctx = createLyricsHarness((_, __, count) => count === 1
        ? Promise.resolve(lyricsResponse('[00:03]First line\n[00:30]Second line'))
        : new Promise(resolve => { finishTranslation = resolve; }));
      ctx.poll({ track: trackFor(catalog), source: alternate.provider, lyricsTargets: [catalog, alternate] });
      await ctx.flushMicrotasks();
      assert.deepEqual(ctx.requests, [catalog, alternate].map(requestFor));
      const originals = ctx.state.lyrics;
      assert.equal(originals[0].text, 'First line');
      assert.equal(originals[0].translation, '');

      const end = compatible ? '00:30.20' : '01:30.20';
      finishTranslation(lyricsResponse(`[00:03.10]First line\n[${end}]Second line`, `[00:03.10]第一行\n[${end}]第二行`));
      await ctx.flushMicrotasks();
      if (compatible) assert.equal(ctx.state.lyrics[0].translation, '第一行');
      else assert.equal(ctx.state.lyrics, originals);
    }
  });
}

test('only the latest playback generation may publish lyrics across every A → B → A completion order', async () => {
  const middle = { provider: 'netease', id: '202' };
  for (const order of ['012', '021', '102', '120', '201', '210']) {
    const pending = [];
    const ctx = createLyricsHarness(() => new Promise(resolve => pending.push(resolve)));
    for (const target of [netease, middle, netease]) ctx.poll({ track: trackFor(target) });
    assert.deepEqual(ctx.requests, [netease, middle, netease].map(requestFor));

    let freshArrived = false;
    for (const i of order) {
      pending[i](lyricsResponse(`[00:01]Response ${i}`));
      await ctx.flushMicrotasks();
      freshArrived ||= i === '2';
      assert.equal(ctx.state.lyrics[0]?.text, freshArrived ? 'Response 2' : undefined, order);
    }
  }
});

test('one retry per track recovers transient errors and bounds persistent errors', async () => {
  for (const persistent of [false, true]) {
    const ctx = createLyricsHarness(async (_, __, count) => {
      if (count === 1 || persistent) throw new Error('network error');
      return lyricsResponse('[00:05]Recovered');
    });
    const snapshot = { track: trackFor(netease), playing: true };
    ctx.poll(snapshot);
    await ctx.flushMicrotasks();
    assert.equal(ctx.state.lyrics.length, 0);
    assert.equal(ctx.timers.length, 1);
    for (const position of [300, 600, 900]) ctx.poll({ ...snapshot, position });
    assert.equal(ctx.requests.length, 1);
    assert.equal(ctx.timers.length, 1);
    ctx.timers[0].fn();
    await ctx.flushMicrotasks();
    assert.equal(ctx.requests.length, 2);
    assert.equal(ctx.timers.length, 1);
    assert.equal(ctx.state.lyrics[0]?.text, persistent ? undefined : 'Recovered');
  }
});

test('mini player submits the current lyric and session identity to its subtitle controller', () => {
  const updates = [];
  const state = {
    media: { track: { id: '2640855415', provider: 'netease', title: 'Like Him', artist: 'Tyler, The Creator' }, playing: true, buffering: false, position: 4000, duration: 278000 },
    lyrics: [{ time: 3000, text: 'Fixture line', translation: '测试行' }]
  };
  const app = loadAppFunctions(['updateMiniSubtitle'], {
    state,
    miniLyricsController: null,
    lyricsSession: { trackIdentity: 'netease:2640855415', resolvedKey: 'netease:2640855415' },
    $: selector => (selector === '#mini-subtitle' ? { textContent: '' } : null),
    standbyActive: () => false,
    mediaPosition: () => 4000,
    window: {
      YPMLyrics: lyricsModule,
      YPMMiniLyrics: { create: () => ({ update: payload => updates.push(payload) }) }
    }
  });
  app.updateMiniSubtitle(0);
  assert.equal(updates.length, 1);
  assert.equal(updates[0].text, 'Fixture line');
  assert.ok(updates[0].key.includes('netease:2640855415'));
});

test('retry timer cleared by newly arrived target does not burn bounded retry budget', async () => {
  let ncmCalls = 0;
  let qqCalls = 0;
  const ctx = createLyricsHarness(async (method) => {
    if (method === 'lyrics') {
      ncmCalls += 1;
      if (ncmCalls === 1) throw new Error('temp error');
      return { code: 200, lrc: { lyric: '[00:04.00]Recovered NetEase' }, tlyric: { lyric: '' } };
    }
    if (method === 'qqLyrics') {
      qqCalls += 1;
      return { code: 200, lrc: { lyric: '' }, tlyric: { lyric: '' } };
    }
    throw new Error('unexpected');
  });

  ctx.poll({ track: { id: '2640855415', provider: 'netease', title: 'Like Him', artist: 'Tyler, The Creator' }, source: 'netease', playing: false, buffering: true, queue: [] });
  await ctx.flushMicrotasks();
  assert.equal(ctx.timers.length, 1);
  assert.equal(ctx.timers[0].cleared, false);

  // Verified QQ target arrives before timer fires -> cancels timer 1, tries QQ (empty), then still schedules retry!
  ctx.poll({
    track: { id: '2640855415', provider: 'netease', title: 'Like Him', artist: 'Tyler, The Creator' },
    source: 'qq', playing: true, buffering: false,
    lyricsTargets: [{ provider: 'netease', id: '2640855415' }, { provider: 'qq', id: '001iCu2X0UNowl' }],
    queue: []
  });
  await ctx.flushMicrotasks();
  assert.equal(qqCalls, 1);
  assert.equal(ctx.timers[0].cleared, true);
  assert.equal(ctx.timers.length, 2);
  ctx.timers[1].fn();
  await ctx.flushMicrotasks();
  assert.equal(ctx.state.lyrics.length, 1);
  assert.equal(ctx.state.lyrics[0].text, 'Recovered NetEase');
});
