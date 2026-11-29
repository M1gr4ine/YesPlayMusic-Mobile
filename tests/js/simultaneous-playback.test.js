'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { loadAppFunctions, fakeDocument } = require('./support/app-harness');

function createHarness(nativeSettings) {
  const saved = [];
  const $ = fakeDocument();
  const state = {
    settings: {
      sourcePreference: 'auto',
      theme: 'system',
      uiStyle: 'classic',
      statusLyrics: true,
      lyricsTranslation: true,
      allowSimultaneousPlayback: true
    },
    searchProvider: 'netease',
    account: null,
    qqStatus: null,
    authMutation: '',
    media: { track: null }
  };

  const app = loadAppFunctions(['readSettings', 'saveSettings', 'renderSettingsAccount'], {
    state,
    lastAvatarSignature: '',
    document: { createElement: () => ({}) },
    $,
    $$: () => [],
    displayName: () => '',
    safeHttpsUrl: () => '',
    setIcon: () => {},
    applyTheme: () => {},
    updateSourceLabels: () => {},
    showToast: () => {},
    parseNativeObject: (raw, fallback) => {
      try { return JSON.parse(raw); } catch (_) { return fallback; }
    },
    window: {
      Native: {
        getSettings: () => JSON.stringify(nativeSettings),
        settings: json => saved.push(JSON.parse(json))
      }
    }
  });

  return { app, state, $, saved };
}

test('readSettings defaults allowSimultaneousPlayback to true when omitted or non-boolean', () => {
  const omitted = createHarness({ theme: 'system', statusLyrics: true });
  omitted.app.readSettings();
  omitted.app.renderSettingsAccount();
  assert.equal(omitted.state.settings.allowSimultaneousPlayback, true);
  assert.equal(omitted.$('#allow-simultaneous-playback').attributes['aria-checked'], 'true');

  const invalid = createHarness({ allowSimultaneousPlayback: 'no' });
  invalid.app.readSettings();
  assert.equal(invalid.state.settings.allowSimultaneousPlayback, true);
});

test('readSettings honors persisted false and saveSettings toggles allowSimultaneousPlayback cleanly', () => {
  const ctx = createHarness({ allowSimultaneousPlayback: false, statusLyrics: false });
  ctx.app.readSettings();
  ctx.app.renderSettingsAccount();
  assert.equal(ctx.state.settings.allowSimultaneousPlayback, false);
  assert.equal(ctx.$('#allow-simultaneous-playback').attributes['aria-checked'], 'false');
  assert.equal(ctx.$('#status-lyrics').attributes['aria-checked'], 'false');

  ctx.app.saveSettings({ allowSimultaneousPlayback: true });
  assert.equal(ctx.state.settings.allowSimultaneousPlayback, true);
  assert.equal(ctx.$('#allow-simultaneous-playback').attributes['aria-checked'], 'true');
  assert.equal(ctx.saved.at(-1).allowSimultaneousPlayback, true);
  assert.equal(ctx.saved.at(-1).statusLyrics, false);

  ctx.app.saveSettings({ allowSimultaneousPlayback: false });
  assert.equal(ctx.state.settings.allowSimultaneousPlayback, false);
  assert.equal(ctx.$('#allow-simultaneous-playback').attributes['aria-checked'], 'false');
  assert.equal(ctx.saved.at(-1).allowSimultaneousPlayback, false);
});
