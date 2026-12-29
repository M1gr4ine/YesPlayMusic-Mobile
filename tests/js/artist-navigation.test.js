const test = require('node:test');
const assert = require('node:assert/strict');
const { loadAppFunctions, fakeDocument } = require('./support/app-harness');

function player() {
  let resolve;
  const result = new Promise(done => { resolve = done; });
  const track = { id: '123', title: 'First', provider: 'netease', artist: 'Artist' };
  let snapshot;
  const app = loadAppFunctions([
    'openPlayerDetail', 'trackActionTarget', 'favoriteTrackKey', 'favoriteProvider', 'closePlayer', 'dismissSheet',
    'syncPlayerDetailButtons', 'setPlayerDetailLookup',
    'pollMediaState', 'normalizeMediaState', 'normalizeLyricTarget', 'mediaQueue', 'normalizeTrack',
    'artistNames', 'artistAliasNames', 'artistMembers', 'artistRefs'
  ], {
    $: fakeDocument(),
    state: { fullPlayer: true, playerDetailLookup: null, media: { track: null } },
    playerGeneration: 1,
    document: { hidden: false },
    nativeReady: () => true,
    window: { Native: { getState: () => JSON.stringify(snapshot) } },
    parseNativeObject: JSON.parse,
    lastProcessedMediaJson: null,
    pendingPlayerModes: null,
    mediaQueueCache: { version: -1, queue: [] },
    safeHttpsUrl: value => String(value || ''),
    applyPendingPlayerModes() {},
    animateMiniTrackHandoff() {},
    finishMiniTrackHandoff() {},
    fetchLyricsForCurrent() {},
    updatePlayerChrome() { app.syncPlayerDetailButtons(); },
    trackRefsFor: () => result,
    playerVolume: null,
    cancelSpring: () => ({ vx: 0, vy: 0 }),
    resetPlayerPanels() {},
    syncSystemChrome() {},
    springTo(sheet, x, y, vx, vy, onRest) { onRest(); },
    openArtist(id) { app.destination = ['artist', id]; },
    openAlbum(id) { app.destination = ['album', id]; },
    openTrackActions() { app.destination = ['sheet']; },
    showToast(message) { app.message = message; }
  });
  function poll(selected = track, source = 'netease') {
    snapshot = { track: selected, source, queue: [] };
    app.pollMediaState();
  }
  poll();
  return { app, resolve, poll };
}

for (const [kind, id] of [['artist', '42'], ['album', '99']]) {
  for (const transition of ['unchanged', 'source switch', 'A → B', 'A → B → A', 'reopen']) {
    test(`player ${kind} lookup follows the current player and track through ${transition}`, async () => {
      const { app, resolve, poll } = player();
      const pending = app.openPlayerDetail(kind);
      assert.equal(app.$('#player-artist').disabled, true);
      assert.equal(app.state.fullPlayer, true);
      assert.equal(app.destination, undefined);

      if (transition === 'source switch') poll(undefined, 'qq');
      if (transition.startsWith('A → B')) poll({ id: '456', title: 'Second', provider: 'netease', artist: 'Other' });
      if (transition === 'A → B → A') poll();
      if (transition === 'reopen') {
        app.closePlayer();
        app.state.fullPlayer = true;
        assert.equal(app.$('#player-artist').disabled, false);
        assert.equal(app.$('#player-album').disabled, false);
      }

      resolve({ artists: [{ id: '42', name: 'Artist' }], albumId: '99' });
      await pending;
      const shouldNavigate = transition === 'unchanged' || transition === 'source switch';
      assert.deepEqual(app.destination, shouldNavigate ? [kind, id] : undefined);
      assert.equal(app.state.fullPlayer, !shouldNavigate);
      assert.equal(app.state.playerDetailLookup, null);
    });
  }
}
