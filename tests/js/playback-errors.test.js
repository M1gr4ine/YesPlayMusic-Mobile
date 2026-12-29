'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { loadAppFunctions, fakeDocument } = require('./support/app-harness');

test('playTracks preserves valid order and the next selectable index for every four-entry queue', () => {
  const sent = [];
  const toasts = [];
  let opened = 0;
  const app = loadAppFunctions(['artistNames', 'artistAliasNames', 'artistMembers', 'artistRefs', 'normalizeTrack', 'playTracks'], {
    safeHttpsUrl: value => String(value || ''),
    nativeReady: () => true,
    window: { Native: { command: payload => sent.push(JSON.parse(payload)) } },
    openPlayer: () => { opened++; },
    showToast: message => toasts.push(message)
  });

  const indices = [0, 1, 2, 3];
  for (let validMask = 0; validMask < 16; validMask++) {
    const validIndices = indices.filter(i => validMask & (1 << i));
    const tracks = indices.map(i => ({
      id: String(100 + i), title: validIndices.includes(i) ? `Track ${i}` : ''
    }));
    for (const clicked of indices) {
      sent.length = toasts.length = opened = 0;
      app.playTracks(tracks, clicked);
      const label = `valid mask ${validMask}, clicked ${clicked}`;
      if (!validIndices.length) {
        assert.equal(sent.length, 0, label);
        assert.equal(opened, 0, label);
        assert.equal(toasts.length, 1, label);
        continue;
      }
      assert.equal(opened, 1, label);
      assert.equal(sent.length, 1, label);
      assert.equal(sent[0].type, 'play', label);
      assert.deepEqual(sent[0].queue.map(item => item.id), validIndices.map(i => String(100 + i)), label);
      const expected = validIndices.find(i => i >= clicked) ?? validIndices[0];
      assert.equal(sent[0].queue[sent[0].index].id, String(100 + expected), label);
    }
  }
});

test('normalizeMediaState preserves structured error codes and playbackErrorMessage distinguishes causes', () => {
  const app = loadAppFunctions(['artistNames', 'artistAliasNames', 'artistMembers', 'artistRefs', 'normalizeTrack', 'mediaQueue', 'normalizeLyricTarget', 'normalizeMediaState', 'playbackErrorMessage'], {
    safeHttpsUrl: value => String(value || ''),
    mediaQueueCache: { version: -1, queue: [] },
    window: { Native: {} }
  });

  for (const [error, code, message] of [
    ['match_not_found', 'match_not_found', /未找到同一版本/],
    ['qq_auth_expired', 'qq_auth_expired', /QQ 音乐登录状态已失效/],
    [true, 'stream_unavailable', /无法播放/]
  ]) {
    const snapshot = app.normalizeMediaState({ error, queue: [] });
    assert.equal(snapshot.error, code);
    assert.match(app.playbackErrorMessage(snapshot.error, 'auto'), message);
  }
});

test('buffering offers pause only while playback is intended and no error is present', () => {
  const app = loadAppFunctions(['playToggleState'], {});
  assert.equal(app.playToggleState({ playing: true, buffering: false }), true);
  for (const buffering of [false, true]) {
    for (const [playWhenReady, error, shouldOfferPause] of [
      [true, null, true], [undefined, null, true], [false, null, false], [true, 'network_error', false]
    ]) {
      assert.equal(app.playToggleState({ playing: false, buffering, playWhenReady, error }), buffering && shouldOfferPause);
    }
  }
});

test('a repeated playback error dismisses once and the next distinct error can be shown', () => {
  for (const reducedMotion of [false, true]) {
    const $ = fakeDocument();
    const timers = new Map();
    let nextId = 0;
    const app = loadAppFunctions(['setMessage', 'clearErrorMessage', 'hideGlobalMessage', 'stopGlobalMessageTimers'], {
      $, window: { matchMedia: () => ({ matches: reducedMotion }) },
      activeGlobalErrorKey: '', globalMessageDismissTimer: 0, globalMessageFoldTimer: 0,
      setTimeout(fn, ms) { timers.set(++nextId, { fn, ms }); return nextId; },
      clearTimeout(id) { timers.delete(id); }
    });
    const advance = delay => {
      const [id, timer] = [...timers.entries()].find(([, pending]) => pending.ms === delay);
      timers.delete(id);
      timer.fn();
    };
    const banner = $('#global-message');
    for (let poll = 0; poll < 5; poll++) app.setMessage('Track unavailable', true, 'track-a');
    assert.equal(timers.size, 1);
    assert.equal(banner.hidden, false);
    advance(4000);
    if (!reducedMotion) {
      assert.equal(banner.classList.contains('is-collapsing'), true);
      advance(190);
    }
    assert.equal(banner.hidden, true);
    app.setMessage('Track unavailable', true, 'track-a');
    assert.equal(banner.hidden, true);
    assert.equal(timers.size, 0);
    app.setMessage('Track unavailable', true, 'track-b');
    assert.equal(banner.hidden, false);
    app.clearErrorMessage();
    assert.equal(banner.hidden, true);
    assert.equal(timers.size, 0);
  }
});
