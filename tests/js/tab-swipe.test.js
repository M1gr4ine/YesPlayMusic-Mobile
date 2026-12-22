'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { loadAppFunctions, fakeDocument } = require('./support/app-harness');

function previewHarness(tab = 'library') {
  const appNode = {
    children: [],
    append(node) { node.isConnected = true; this.children.push(node); }
  };
  const state = {
    tab, settings: { uiStyle: 'immersive' }, tabScrollTop: { listen: 115, library: 75, search: 213 },
    recentHistoryLoaded: true, libraryLoaded: true, account: null
  };
  const drawn = [];
  const removedIds = [];
  const positions = [];
  const content = { offsetTop: 82, offsetLeft: 0, clientHeight: 690 };
  const context = loadAppFunctions(['renderTabBody', 'positionTabPreview', 'setTabShade'], {
    state, tabOrder: ['listen', 'library', 'search'],
    element(tag, className) {
      const attributes = {};
      return {
        tag, className, attributes, dataset: {}, isConnected: false,
        classList: { toggle(name, value) { attributes[name] = value; } },
        style: { setProperty(name, value) { this[name] = value; } },
        setAttribute(name, value) { attributes[name] = value; },
        toggleAttribute(name, enabled) { if (enabled) attributes[name] = ''; else delete attributes[name]; },
        replaceChildren() { this.items = []; },
        hasAttribute(name) { return name in attributes; },
        querySelector(selector) { return selector === '.home-reel' && this.dataset.tab === 'listen' ? {} : null; },
        querySelectorAll() { return [{ removeAttribute(name) { removedIds.push(name); } }]; },
        remove() { this.removed = true; this.isConnected = false; }
      };
    },
    renderListen: node => drawn.push(['listen', node]),
    renderLibrary: node => drawn.push(['library', node]),
    renderSearch: node => drawn.push(['search', node]),
    setMotionPosition(node, x, y) { positions.push([node, x, y]); },
    $: selector => { assert.equal(selector, '#app'); return appNode; }
  });
  return { context, state, drawn, removedIds, positions, content, appNode };
}

test('swipe preview follows the drag without selecting the adjacent tab and restores its scroll', () => {
  const h = previewHarness('listen');
  const gesture = { width: 360 };
  h.context.positionTabPreview(gesture, h.content, -30);
  const preview = gesture.preview;
  assert.equal(h.state.tab, 'listen');
  assert.equal(preview.dataset.tab, 'library');
  assert.equal(preview.dataset.page, 'library');
  assert.equal(preview.scrollTop, 75);
  assert.equal(preview.inert, true);
  assert.equal(preview.attributes['aria-hidden'], 'true');
  assert.equal(preview.style.top, '82px');
  assert.equal(preview.style.height, '690px');
  assert.equal(preview.style['--shade-top'], '75px');
  assert.equal(preview.attributes['is-over-cover'], false);
  assert.equal(h.drawn[0][0], 'library');
  assert.deepEqual(h.removedIds, ['id']);
  assert.equal(h.positions.at(-1)[1], 330);

  h.context.positionTabPreview(gesture, h.content, -100);
  assert.equal(gesture.preview, preview);
  assert.equal(h.positions.at(-1)[1], 260);
  assert.equal(h.appNode.children.length, 1);
  assert.equal(h.state.tabScrollTop.library, 75);
  assert.equal(h.state.tab, 'listen');
});

test('reversing direction removes the old preview and positions the other adjacent page', () => {
  const h = previewHarness('library');
  const gesture = { width: 400 };
  h.context.positionTabPreview(gesture, h.content, -50);
  const right = gesture.preview;
  assert.equal(right.dataset.tab, 'search');
  assert.equal(right.scrollTop, 213);
  assert.equal(h.positions.at(-1)[1], 350);
  h.context.positionTabPreview(gesture, h.content, 65);
  assert.equal(right.removed, true);
  assert.equal(gesture.preview.dataset.tab, 'listen');
  assert.equal(gesture.preview.scrollTop, 115);
  assert.equal(gesture.preview.style['--shade-top'], '115px');
  assert.equal(gesture.preview.attributes['is-over-cover'], false);
  assert.equal(h.positions.at(-1)[1], -335);
  assert.equal(h.state.tab, 'library');
  h.context.positionTabPreview(gesture, h.content, 0);
  assert.equal(gesture.preview, null);
  assert.equal(h.state.tab, 'library');
});

test('returning to the unscrolled home uses a cover shade, without changing the live header', () => {
  const h = previewHarness('library');
  h.state.tabScrollTop.listen = 0;
  const gesture = { width: 390 };
  h.context.positionTabPreview(gesture, h.content, 185);
  assert.equal(h.appNode.children.length, 1);
  assert.equal(gesture.preview.attributes['is-over-cover'], true);
  assert.equal(gesture.preview.style['--shade-top'], '0px');
  assert.equal(h.state.tab, 'library');
  assert.equal(h.positions[0][1], -205);
});

test('a drag at a boundary never creates a nonexistent page', () => {
  const h = previewHarness('listen');
  const gesture = { width: 360 };
  h.context.positionTabPreview(gesture, h.content, 60);
  assert.equal(gesture.preview, undefined);
  assert.equal(h.appNode.children.length, 0);
  assert.equal(h.state.tab, 'listen');
});

test('header and system chrome follow whether the actual home reel is visible', () => {
  const $ = fakeDocument();
  const appNode = $('#app');
  let changes = 0;
  const app = loadAppFunctions(['syncTabHeader'], { $, syncSystemChrome: () => { changes++; } });
  const content = {
    scrollTop: 0, reel: true,
    hasAttribute(name) { assert.equal(name, 'data-reel'); return this.reel; }
  };
  app.syncTabHeader(content);
  assert.equal(appNode.classList.contains('has-home-reel'), true);
  assert.equal(changes, 1);
  content.scrollTop = 40; app.syncTabHeader(content);
  assert.equal(appNode.classList.contains('has-home-reel'), true);
  assert.equal(changes, 1);
  content.scrollTop = 41; app.syncTabHeader(content);
  assert.equal(appNode.classList.contains('has-home-reel'), false);
  assert.equal(changes, 2);
  content.scrollTop = 0; content.reel = false; app.syncTabHeader(content);
  assert.equal(appNode.classList.contains('has-home-reel'), false);
  assert.equal(changes, 2);
  content.reel = true; app.syncTabHeader(content);
  assert.equal(appNode.classList.contains('has-home-reel'), true);
  assert.equal(changes, 3);
});

test('late library data cannot revive a preview after the gesture is cancelled', async () => {
  const h = previewHarness('listen');
  h.state.recentHistoryLoaded = false;
  let finish;
  const pending = new Promise(resolve => { finish = resolve; });
  h.context.loadRecentHistory = () => pending;
  h.context.loadLibrary = async () => {};
  const gesture = { width: 390 };
  h.context.tabGesture = gesture;
  h.context.positionTabPreview(gesture, h.content, -180);
  assert.equal(h.drawn.length, 1);
  h.context.tabGesture = null;
  finish();
  await new Promise(resolve => setImmediate(resolve));
  assert.equal(h.drawn.length, 1);
  assert.equal(h.state.tab, 'listen');
});

test('immersive swipes move the page stage while the header stays outside it', () => {
  const $ = fakeDocument();
  const state = { settings: { uiStyle: 'immersive' } };
  const app = loadAppFunctions(['tabMotionLayer'], { state, $ });
  const body = $('#tab-content');
  assert.equal(app.tabMotionLayer(body), $('#tab-stage'));
  for (const style of ['classic', 'material3', 'swiss']) {
    state.settings.uiStyle = style;
    assert.equal(app.tabMotionLayer(body), body);
  }
});
