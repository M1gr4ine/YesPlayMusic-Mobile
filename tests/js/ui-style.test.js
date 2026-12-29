'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { loadAppFunctions } = require('./support/app-harness');

function createHarness(nativeSettings, systemDark) {
  const saved = [];
  const chromeCalls = [];
  const themeMeta = {
    content: '#f6f5f1',
    setAttribute(name, value) {
      if (name === 'content') this.content = value;
    }
  };
  const makeChoiceButton = (attr, value) => {
    const btn = {
      dataset: { [attr]: value },
      selected: false,
      ariaChecked: '',
      classList: {
        toggle(name, flag) {
          if (name === 'is-selected') btn.selected = !!flag;
        }
      },
      setAttribute(name, val) {
        if (name === 'aria-checked') btn.ariaChecked = val;
      }
    };
    return btn;
  };
  const themeButtons = [
    makeChoiceButton('themeChoice', 'system'),
    makeChoiceButton('themeChoice', 'light'),
    makeChoiceButton('themeChoice', 'dark')
  ];
  const uiButtons = [
    makeChoiceButton('uiChoice', 'classic'),
    makeChoiceButton('uiChoice', 'material3'),
    makeChoiceButton('uiChoice', 'immersive'),
    makeChoiceButton('uiChoice', 'swiss')
  ];
  const docEl = { dataset: {} };
  const state = {
    settings: { sourcePreference: 'auto', theme: 'system', uiStyle: 'classic', statusLyrics: true, lyricsTranslation: true, allowSimultaneousPlayback: true },
    searchProvider: 'netease',
    media: { track: null }
  };

  const app = loadAppFunctions(['readSettings', 'saveSettings', 'applyTheme', 'syncSystemChrome'], {
    state,
    document: { documentElement: docEl },
    $: selector => (selector === 'meta[name="theme-color"]' ? themeMeta : null),
    $$: selector => {
      if (selector.includes('data-theme-choice')) return themeButtons;
      if (selector.includes('data-ui-choice')) return uiButtons;
      return [];
    },
    parseNativeObject: (raw, fallback) => {
      try { return JSON.parse(raw); } catch (_) { return fallback; }
    },
    renderSettingsAccount: () => {},
    updateSourceLabels: () => {},
    showToast: () => {},
    window: {
      matchMedia: () => ({ matches: !!systemDark }),
      Native: {
        getSettings: () => JSON.stringify(nativeSettings),
        settings: json => saved.push(JSON.parse(json)),
        chrome: dark => chromeCalls.push(dark)
      }
    }
  });

  return { app, state, docEl, themeMeta, themeButtons, uiButtons, saved, chromeCalls };
}

function assertStyle(ctx, style, theme, color, dark) {
  assert.equal(ctx.state.settings.uiStyle, style);
  assert.deepEqual(ctx.docEl.dataset, { ui: style, theme });
  assert.equal(ctx.themeMeta.content, color);
  assert.equal(ctx.chromeCalls.at(-1), dark);
  for (const [buttons, key, value] of [[ctx.uiButtons, 'uiChoice', style], [ctx.themeButtons, 'themeChoice', theme]]) {
    assert.deepEqual(buttons.filter(button => button.selected).map(button => button.dataset[key]), [value]);
    assert.deepEqual(buttons.filter(button => button.ariaChecked === 'true').map(button => button.dataset[key]), [value]);
    assert.ok(buttons.every(button => button.ariaChecked === String(button.selected)));
  }
}

test('readSettings defaults to classic for missing or unknown styles', () => {
  for (const uiStyle of [undefined, 'unknown-style']) {
    const ctx = createHarness({ theme: 'light', uiStyle }, false);
    ctx.app.readSettings();
    assertStyle(ctx, 'classic', 'light', '#f6f5f1', false);
  }
});

for (const [style, light, dark] of [
  ['classic', '#f6f5f1', '#121211'],
  ['material3', '#fbf8ff', '#121318'],
  ['immersive', '#f8f5f1', '#111024'],
  ['swiss', '#f6f3eb', '#1c1a18']
]) {
  test(`${style} and theme can change and round trip independently`, () => {
    for (const [theme, systemDark, isDark] of [
      ['system', true, true], ['system', false, false], ['dark', false, true], ['light', true, false]
    ]) {
      const ctx = createHarness({ theme, uiStyle: 'classic' }, systemDark);
      ctx.app.readSettings();
      ctx.app.saveSettings({ uiStyle: style });
      assertStyle(ctx, style, theme, isDark ? dark : light, isDark);

      const savedTheme = isDark ? 'light' : 'dark';
      ctx.app.saveSettings({ theme: savedTheme });
      const restored = createHarness(ctx.saved.at(-1), systemDark);
      restored.app.readSettings();
      assertStyle(restored, style, savedTheme, isDark ? light : dark, !isDark);
      restored.app.saveSettings({ uiStyle: 'classic' });
      assertStyle(restored, 'classic', savedTheme, isDark ? '#f6f5f1' : '#121211', !isDark);
      assert.equal(restored.saved.at(-1).uiStyle, 'classic');
    }
  });
}
