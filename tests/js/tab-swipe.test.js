'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { loadAppFunctions, fakeDocument } = require('./support/app-harness');

test('native keyboard visibility controls page chrome even when focus or viewport would disagree', () => {
  for (const viewportHeight of [500, 800]) {
    const $ = fakeDocument();
    let blurs = 0;
    const document = { activeElement: {
      id: 'search-input',
      matches: selector => selector.startsWith('input,'),
      blur() { blurs++; document.activeElement = null; }
    } };
    const app = loadAppFunctions(['setNativeKeyboardState', 'updateKeyboard', 'keyboardViewportSnapshot', 'playlistEditorTextField'], {
      $, document, window: { innerHeight: 800, visualViewport: { height: viewportHeight } },
      nativeKeyboardVisible: null, nativeKeyboardInsetDp: 0,
      lastNonKeyboardViewport: null, playlistEditorViewportBeforeIme: null,
      schedulePlaylistEditorFieldVisibility() {}
    });
    app.updateKeyboard();
    assert.equal($('#app').classList.contains('keyboard-open'), true);
    app.setNativeKeyboardState(true, 300);
    assert.equal($('#app').classList.contains('keyboard-open'), true);
    assert.equal(blurs, 0);
    app.setNativeKeyboardState(false, 0);
    assert.equal($('#app').classList.contains('keyboard-open'), false);
    assert.equal(blurs, 1);
  }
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

function swipeEvents(initialTab = 'library') {
  const $node = fakeDocument();
  const tabs = ['listen', 'library', 'search'];
  const width = 400;
  const animations = [];
  const transforms = [];
  const renders = [];
  const handlers = new Map();
  const state = { tab: initialTab, settings: { uiStyle: 'classic' }, account: null, library: [] };
  const stage = $node('#tab-stage'), surface = $node('#app'), viewport = $node('#tab-viewport');
  const detail = $node('#detail-pane');
  const pane = (key, scrollTop) => {
    const parent = $node(`#${key}-pane`), root = $node(`#${key}-root`);
    Object.assign(root, {
      id: key === initialTab ? 'tab-content' : '', scrollTop, parentElement: parent,
      closest: () => null,
      querySelector: name => name === '.home-reel' && key === 'listen' ? {} : null,
      hasAttribute: name => name in root.attributes,
      toggleAttribute(name, shown) { if (shown) root.setAttribute(name, ''); else root.removeAttribute(name); },
      removeAttribute(name) { if (name === 'id') root.id = ''; else delete root.attributes[name]; }
    });
    parent.firstElementChild = root;
    parent.inert = key !== initialTab;
    if (parent.inert) parent.setAttribute('aria-hidden', 'true');
    return parent;
  };
  const panes = [pane('listen', 115), pane('library', 75), pane('search', 213)];
  detail.firstElementChild = $node('#detail-root');
  viewport.contains = root => panes.some(item => item.firstElementChild === root);
  Object.assign(surface, { addEventListener: (name, fn) => handlers.set(name, fn), setPointerCapture() {} });
  let elapsed = 0;
  let renderedX;
  let transform = `translate3d(${-100 * tabs.indexOf(initialTab)}%,0,0)`;
  const x = () => renderedX ?? Number.parseFloat(transform.slice('translate3d('.length)) * (transform.includes('%') ? width / 100 : 1);
  Object.defineProperty(stage.style, 'transform', {
    get: () => transform,
    set(value) { transform = value; transforms.push(value); }
  });
  Object.assign(stage, {
    children: panes.slice(), clientWidth: width,
    animate() {
      const animation = { currentTime: 0, cancel() { renderedX = undefined; } };
      animations.push(animation);
      return animation;
    }
  });
  const active = () => panes.map(item => item.firstElementChild).find(root => root.id === 'tab-content');
  const app = loadAppFunctions([
    'installTabSwipe', 'resetTabPosition', 'settleTab', 'changeTab', 'selectTabPage',
    'refreshTabPages', 'renderTabBody', 'syncTabHeader', 'cancelSpring', 'springTo',
    'springSample', 'tabSpringVelocity', 'sampleGesture', 'gestureVelocity', 'projectedTravel', 'setMotionPosition'
  ], {
    $: selector => selector === '#tab-content' ? active() : $node(selector),
    $$: () => [], state, tabOrder: tabs, tabViews: new Map(), tabGesture: null,
    tabTitles: { listen: ['Listen', 'Listen'], library: ['Library', 'Library'], search: ['Search', 'Search'] },
    nativeKeyboardVisible: false, tabTransitionGeneration: 0, tabTransitionInFlight: false,
    springAnimations: new WeakMap(), motionPosition: () => ({ x: x(), y: 0, vx: 0, vy: 0 }),
    window: { addEventListener() {}, matchMedia: () => ({ matches: false }) },
    document: { activeElement: null }, performance: { now: () => elapsed }, setTimeout() {},
    loadHome() {}, loadLibrary() {}, loadRecentHistory() {},
    renderListen: root => renders.push(root), renderLibrary: root => renders.push(root), renderSearch: root => renders.push(root),
    syncSystemChrome() {}
  });
  app.refreshTabPages();
  app.installTabSwipe();
  renders.length = 0;
  function send(type, dx = 0, dy = 0, pointerId = 1) {
    if (type === 'pointerup') elapsed += 150;
    elapsed += 16;
    let prevented = false;
    handlers.get(type)({
      button: 0, pointerId, target: active(), clientX: 190 + dx, clientY: 300 + dy,
      preventDefault() { prevented = true; }
    });
    return prevented;
  }
  function placeAnimationAt(value) { renderedX = value; }
  return { app, active, stage, panes, state, send, animations, transforms, renders, x, placeAnimationAt };
}

test('taps, pending cancellation and vertical drags leave the tab track untouched', () => {
  for (const [dx, dy, end] of [
    [0, 0, 'pointerup'], [3, -3, 'pointercancel'], [16, 16, 'pointercancel'],
    [0, 40, 'pointerup'], [12, -40, 'pointerup'], [-20, 80, 'pointercancel']
  ]) {
    const h = swipeEvents();
    h.send('pointerdown');
    if (dx || dy) assert.equal(h.send('pointermove', dx, dy), false);
    h.send(end, dx, dy);
    const label = `dx=${dx}, dy=${dy}, ${end}`;
    assert.equal(h.state.tab, 'library', label);
    assert.equal(h.x(), -400, label);
    assert.equal(h.transforms.length, 0, label);
    assert.equal(h.animations.length, 0, label);
    assert.equal(h.renders.length, 0, label);
  }
});

test('either horizontal direction selects the existing adjacent pane without rebuilding it', () => {
  for (const [dx, destination, index] of [[-130, 'search', 2], [130, 'listen', 0]]) {
    const h = swipeEvents();
    h.send('pointerdown');
    assert.equal(h.send('pointermove', dx, 4), true);
    assert.equal(h.x(), -400 + dx);
    assert.equal(h.state.tab, 'library');
    h.send('pointerup', dx, 4);
    assert.equal(h.state.tab, destination);
    assert.deepEqual(h.panes.map(pane => pane.inert), [0, 1, 2].map(i => i !== index));
    assert.deepEqual(h.panes.map(pane => pane.attributes['aria-hidden']), [0, 1, 2].map(i => i === index ? undefined : 'true'));
    assert.equal(h.active(), h.panes[index].firstElementChild);
    assert.equal(h.animations.length, 1);
    h.animations[0].onfinish();
    assert.equal(h.x(), -400 * index || 0);
    assert.deepEqual(h.stage.children, h.panes);
    assert.deepEqual(h.panes.map(pane => pane.firstElementChild.scrollTop), [115, 75, 213]);
    assert.equal(h.renders.length, 0);
  }
});

test('reversing a drag keeps one track and cancelling returns to the original pane', () => {
  const h = swipeEvents();
  h.send('pointerdown');
  for (const dx of [-60, 68, 0, -49]) {
    h.send('pointermove', dx);
    assert.equal(h.x(), -400 + dx);
    assert.equal(h.state.tab, 'library');
  }
  h.send('pointercancel', -49);
  assert.equal(h.animations.length, 1);
  h.animations[0].onfinish();
  assert.equal(h.x(), -400);
  assert.equal(h.active(), h.panes[1].firstElementChild);
  assert.equal(h.renders.length, 0);
});

test('a drag beyond either end rebounds without changing selection', () => {
  for (const [tab, dx, home] of [['listen', 130, 0], ['search', -130, -800]]) {
    const h = swipeEvents(tab);
    h.send('pointerdown');
    h.send('pointermove', dx);
    assert.ok(Math.abs(h.x() - home) < Math.abs(dx));
    h.send('pointerup', dx);
    h.animations[0].onfinish();
    assert.equal(h.state.tab, tab);
    assert.equal(h.x(), home);
  }
});

test('a second swipe continues from the moving track and ignores the old animation completion', () => {
  const h = swipeEvents('listen');
  h.send('pointerdown');
  h.send('pointermove', -140);
  h.send('pointerup', -140);
  assert.equal(h.state.tab, 'library');
  const first = h.animations[0];
  const finishFirst = first.onfinish;
  first.currentTime = 70;
  h.placeAnimationAt(-245);

  h.send('pointerdown', 0, 0, 2);
  h.send('pointermove', -20, 0, 2);
  assert.equal(h.x(), -265);
  h.send('pointermove', -135, 0, 2);
  h.send('pointerup', -135, 0, 2);
  assert.equal(h.state.tab, 'search');
  finishFirst();
  assert.equal(h.x(), -380);
  assert.equal(h.state.tab, 'search');
  h.animations[1].onfinish();
  assert.equal(h.x(), -800);
  assert.equal(h.active(), h.panes[2].firstElementChild);
});

test('late library data waits until the drag settles and redraws only the library', () => {
  const h = swipeEvents('listen');
  h.send('pointerdown');
  h.send('pointermove', -70);
  h.state.library = [{ id: '123' }];
  h.app.refreshTabPages();
  assert.equal(h.renders.length, 0);
  h.send('pointercancel', -70);
  h.animations[0].onfinish();
  assert.deepEqual(h.renders, [h.panes[1].firstElementChild]);
  assert.equal(h.state.tab, 'listen');
});


test('a late pointer event cannot reverse a queue sheet dismissed by Back', () => {
  for (const end of ['pointerup', 'pointercancel', 'lostpointercapture']) {
    const $ = fakeDocument();
    const handle = $('#queue-sheet-handle'), overlay = $('#queue-overlay'), scrim = $('#queue-scrim');
    const listeners = {};
    handle.addEventListener = (type, fn) => { listeners[type] = fn; };
    handle.closest = () => null;
    overlay.classList.add('is-open');
    overlay.matches = () => !overlay.classList.contains('is-closing');
    let animation;
    const app = loadAppFunctions(['installSheetDrag', 'closeQueueSheet', 'dismissSheet', 'sampleGesture',
      'gestureVelocity', 'setMotionPosition'], {
      $, state: { queueSheetOpen: true }, queueSheetGeneration: 1,
      window: { innerHeight: 800 }, performance: { now: () => 0 },
      cancelSpring: () => ({ y: 0, vx: 0, vy: 0 }),
      springTo(sheet, x, y, vx, vy, finish) { animation = { y, finish }; }
    });
    app.installSheetDrag(handle, 'queue', () => app.queueSheetGeneration, app.closeQueueSheet);
    const pointer = { pointerId: 1, clientX: 0, clientY: 0, target: handle, preventDefault() {} };
    listeners.pointerdown(pointer);
    listeners.pointermove({ ...pointer, clientY: 50 });
    assert.equal(scrim.style.transition, 'none');
    app.closeQueueSheet();
    listeners[end](pointer);
    assert.equal(animation.y, 800, end);
    animation.finish();
    assert.equal(app.state.queueSheetOpen, false);
    assert.equal(overlay.attributes['aria-hidden'], 'true');
    assert.equal(scrim.style.transition, '');
  }
});
