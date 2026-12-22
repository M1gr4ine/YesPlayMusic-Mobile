'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { loadAppFunctions, fakeDocument } = require('./support/app-harness');

const FAVORITE_FUNCTIONS = [
  'apiRequestSucceeded', 'favoriteProvider', 'favoriteTrackKey', 'favoriteRequest', 'favoriteTargetFor',
  'favoriteMessage', 'favoriteRequestIsCurrent', 'updateFavoriteButtons', 'animateFavorite', 'lastKnownLiked',
  'invalidateFavoriteStatus', 'loadFavoriteStatus', 'toggleFavorite', 'trackActionsCurrent',
  'loadTrackActionFavorite', 'writeFavorite', 'toggleTrackActionFavorite'
];

const qqTrack = { id: 'qq:002mdBXj3BYeJz', qqMid: '002mdBXj3BYeJz', provider: 'qq', title: '花', artist: '藤井风', duration: 246000 };
const neteaseTrack = { id: '681234', provider: 'netease', title: '花', artist: '藤井風', duration: 246000 };

function defaultResponse(method, args) {
  if (method === 'matchTrack') return { code: 200, matched: true, id: '918273', title: '花', artist: '藤井風' };
  if (method === 'likeStatus') return { code: 200, loggedIn: true, liked: false };
  if (method === 'setLiked') return { code: 200, loggedIn: true, liked: !!args.liked };
  return { code: 200 };
}

function createFavorites(handler = defaultResponse) {
  const calls = [];
  const toasts = [];
  const app = loadAppFunctions(FAVORITE_FUNCTIONS, {
    $: fakeDocument(),
    state: { media: { track: null }, settings: { uiStyle: 'classic' }, authMutation: '', favoriteGeneration: 0, favorite: { key: '' } },
    trackActions: null,
    request(method, args) {
      calls.push({ method, args });
      try { return Promise.resolve(handler(method, args || {})); } catch (error) { return Promise.reject(error); }
    },
    showToast(message) { toasts.push(String(message)); },
    renderTrackActions() {},
    closeTrackActions() { app.trackActions = null; },
    promptProviderLogin() {}
  });
  const methods = () => calls.map(call => call.method);
  const heartLiked = () => app.$('#mini-like').classList.contains('is-liked');
  return { app, calls, toasts, methods, heartLiked };
}

async function play(favorites, track) {
  favorites.app.state.media.track = track;
  await favorites.app.loadFavoriteStatus(track);
}

test('a NetEase catalog song is favorited by its own ID even when QQ supplies the stream', async () => {
  const favorites = createFavorites();
  await play(favorites, neteaseTrack);
  await favorites.app.toggleFavorite();
  assert.deepEqual(favorites.methods(), ['likeStatus', 'setLiked']);
  assert.deepEqual(favorites.calls.map(call => call.args.id), ['681234', '681234']);
  assert.equal(favorites.heartLiked(), true);
});

test('the full player and mini hearts only change after a confirmed write', async () => {
  let finish;
  const favorites = createFavorites((method, args) => method === 'setLiked'
    ? new Promise(resolve => { finish = resolve; }) : defaultResponse(method, args));
  const { app } = favorites;
  app.state.fullPlayer = true;
  await play(favorites, neteaseTrack);
  const full = app.$('#player-like');
  const mini = app.$('#mini-like');
  const rejected = app.toggleFavorite();
  assert.ok(full.disabled && mini.disabled);
  assert.equal(full.attributes['aria-pressed'], 'false');
  finish({ code: 500, loggedIn: true, liked: true });
  await rejected;
  assert.equal(full.classList.contains('favorite-pop'), false);
  assert.equal(full.attributes['aria-pressed'], 'false');
  assert.equal(mini.attributes['aria-pressed'], 'false');
  const confirmed = app.toggleFavorite();
  finish({ code: 200, loggedIn: true, liked: true });
  await confirmed;
  assert.equal(full.classList.contains('favorite-pop'), true);
  assert.equal(full.attributes['aria-pressed'], 'true');
  assert.equal(mini.attributes['aria-pressed'], 'true');
  assert.equal(full.disabled, false);
});

test('a QQ catalog song is favorited through its matched NetEase ID, forwarding artist aliases', async () => {
  const favorites = createFavorites();
  const track = Object.assign({}, qqTrack, { artistAliases: ['Fujii Kaze'],
    artistMembers: [{ name: '藤井风', aliases: ['Fujii Kaze'] }] });
  await play(favorites, track);
  await favorites.app.toggleFavorite();
  assert.deepEqual(favorites.methods(), ['matchTrack', 'likeStatus', 'setLiked']);
  assert.deepEqual(favorites.calls[0].args.artistAliases, ['Fujii Kaze']);
  assert.deepEqual(favorites.calls[0].args.artistMembers, track.artistMembers);
  assert.equal(favorites.calls[2].args.id, '918273');
  assert.equal(favorites.calls[2].args.liked, true);
});

test('an unmatched QQ song is never written and explains why', async () => {
  const favorites = createFavorites((method, args) =>
    method === 'matchTrack' ? { code: 200, matched: false } : defaultResponse(method, args));
  await play(favorites, qqTrack);
  await favorites.app.toggleFavorite();
  assert.equal(favorites.app.state.favorite.available, false);
  assert.ok(favorites.toasts.some(message => message.includes('无法收藏')));
  assert.deepEqual(favorites.methods(), ['matchTrack']);
});

test('a slow match for the previous song cannot overwrite the current song status', async () => {
  let releaseMatch;
  const favorites = createFavorites((method, args) =>
    method === 'matchTrack' ? new Promise(resolve => { releaseMatch = resolve; }) : defaultResponse(method, args));
  favorites.app.state.media.track = qqTrack;
  const staleLoad = favorites.app.loadFavoriteStatus(qqTrack);
  await play(favorites, neteaseTrack);
  releaseMatch({ code: 200, matched: true, id: '918273' });
  await staleLoad;
  assert.equal(favorites.app.state.favorite.key, favorites.app.favoriteTrackKey(neteaseTrack));
  assert.equal(favorites.calls.some(call => call.args.id === '918273'), false);
});

test('reloading the same song keeps the red heart instead of blinking it off', async () => {
  let statusCalls = 0;
  let releaseStatus;
  const favorites = createFavorites((method, args) => {
    if (method !== 'likeStatus') return defaultResponse(method, args);
    if (statusCalls++ === 0) return { code: 200, loggedIn: true, liked: true };
    return new Promise(resolve => { releaseStatus = resolve; });
  });
  await play(favorites, neteaseTrack);
  assert.equal(favorites.heartLiked(), true);

  favorites.app.invalidateFavoriteStatus(true);
  assert.equal(favorites.heartLiked(), true, 'auth refresh');
  const reload = favorites.app.loadFavoriteStatus(neteaseTrack);
  assert.equal(favorites.heartLiked(), true, 'status reload');
  assert.equal(favorites.app.$('#mini-like').disabled, true, 'no writes while revalidating');
  await new Promise(setImmediate);
  releaseStatus({ code: 200, loggedIn: true, liked: true });
  await reload;
  assert.equal(favorites.heartLiked(), true);

  favorites.app.invalidateFavoriteStatus(false);
  assert.equal(favorites.heartLiked(), false, 'logout clears the heart');
});

test('the track action sheet writes the same NetEase target and updates the mini heart', async () => {
  const favorites = createFavorites();
  await play(favorites, qqTrack);
  const actions = { track: qqTrack, key: favorites.app.favoriteTrackKey(qqTrack), generation: 5, view: 'menu', favorite: {}, target: null };
  favorites.app.trackActions = actions;
  await favorites.app.loadTrackActionFavorite(actions);
  await favorites.app.toggleTrackActionFavorite();
  const writes = favorites.calls.filter(call => call.method === 'setLiked');
  assert.equal(writes.length, 1);
  assert.equal(writes[0].args.id, '918273');
  assert.equal(favorites.heartLiked(), true);
  assert.equal(favorites.app.trackActions, null);
  assert.equal(favorites.app.$('#mini-like').classList.contains('favorite-pop'), false);
});

test('dismissing a menu keeps its write exclusive and updates the player on confirmation', async () => {
  let release;
  const favorites = createFavorites((method, args) => method === 'setLiked'
    ? new Promise(resolve => { release = resolve; }) : defaultResponse(method, args));
  const { app } = favorites;
  await play(favorites, neteaseTrack);
  app.trackActions = { key: app.state.favorite.key, view: 'menu', generation: 3,
    favorite: app.state.favorite, target: app.state.favorite.target };
  const writing = app.toggleTrackActionFavorite();
  app.closeTrackActions();
  assert.equal(app.$('#player-like').disabled, true);
  await app.toggleFavorite();
  assert.deepEqual(favorites.methods(), ['likeStatus', 'setLiked']);
  release({ code: 200, loggedIn: true, liked: true });
  await writing;
  assert.equal(app.$('#player-like').attributes['aria-pressed'], 'true');
  assert.equal(app.$('#mini-like').disabled, false);
});

test('a late successful write must not light up the next song', async () => {
  let release;
  const favorites = createFavorites((method, args) => method === 'setLiked'
    ? new Promise(resolve => { release = resolve; }) : defaultResponse(method, args));
  await play(favorites, neteaseTrack);
  const writing = favorites.app.toggleFavorite();
  await play(favorites, qqTrack);
  release({ code: 200, loggedIn: true, liked: true });
  await writing;
  assert.equal(favorites.heartLiked(), false);
  assert.equal(favorites.app.$('#player-like').attributes['aria-pressed'], 'false');
});

test('a pending player status read cannot release the lock acquired by a faster menu', async () => {
  let status;
  let write;
  const favorites = createFavorites((method, args) => {
    if (method === 'likeStatus' && !status) return new Promise(resolve => { status = resolve; });
    if (method === 'setLiked') return new Promise(resolve => { write = resolve; });
    return defaultResponse(method, args);
  });
  const { app } = favorites;
  const reading = play(favorites, neteaseTrack);
  await new Promise(setImmediate);
  app.trackActions = { key: app.favoriteTrackKey(neteaseTrack), track: neteaseTrack, view: 'menu', generation: 1 };
  await app.loadTrackActionFavorite(app.trackActions);
  const writing = app.toggleTrackActionFavorite();
  status({ code: 200, loggedIn: true, liked: false });
  await reading;
  assert.equal(app.$('#mini-like').disabled, true);
  write({ code: 200, loggedIn: true, liked: true });
  await writing;
  assert.equal(favorites.heartLiked(), true);
});
