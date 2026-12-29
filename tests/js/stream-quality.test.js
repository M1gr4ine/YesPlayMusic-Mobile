'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { loadAppFunctions, fakeDocument } = require('./support/app-harness');

test('full player shows the current stream quality and clears it on fallback without affecting the mini player', () => {
  const $ = fakeDocument();
  const state = { settings: { sourcePreference: 'auto' } };
  const app = loadAppFunctions([
    'normalizeMediaState', 'normalizeTrack', 'artistNames', 'artistMembers', 'artistAliasNames',
    'artistRefs', 'safeHttpsUrl', 'mediaQueue', 'sourceLabel', 'updateSourceLabels'
  ], { state, $ });
  const snapshot = { track: { id: '23', title: 'Track' }, queue: [], source: 'netease' };
  const render = raw => {
    state.media = app.normalizeMediaState(raw);
    app.updateSourceLabels();
  };
  render(snapshot);
  const sourceOnly = $('#mini-source').textContent;
  assert.ok(sourceOnly);

  render({ ...snapshot, quality: 'FLAC' });
  assert.match($('#player-source').textContent, /\bFLAC\b/);
  assert.equal($('#player-source-top').textContent, $('#player-source').textContent);
  assert.equal($('#mini-source').textContent, sourceOnly);

  render({ ...snapshot, source: 'qq', quality: 'FLAC' });
  assert.match($('#player-source-top').textContent, /QQ.*FLAC/);
  assert.equal($('#player-source').textContent, $('#player-source-top').textContent);

  render({ ...snapshot, source: 'qq', quality: '320 kbps MP3' });
  assert.match($('#player-source-top').textContent, /QQ.*320k/);
  assert.match($('#player-source-top').attributes['aria-label'], /320 kbps MP3/);
  assert.equal(state.media.track.id, snapshot.track.id);

  render(snapshot);
  assert.equal($('#player-source').textContent, sourceOnly);
  assert.equal($('#player-source').title, sourceOnly);
  assert.equal($('#player-source-top').textContent, sourceOnly);
});
