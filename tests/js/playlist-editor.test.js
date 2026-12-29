'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { loadAppFunctions } = require('./support/app-harness');

function editor(size = 3) {
  const playlist = { id: '21', creatorUserId: '13', subscribed: false, name: 'Original', description: 'Old',
    tracks: Array.from({ length: size }, (_, i) => ({ id: String(i + 1) })) };
  const state = { account: { userId: '13' }, playlist, playlistKind: 'playlist', playlistId: '21',
    playlistRequestGeneration: 1, accountSessionGeneration: 2 };
  return loadAppFunctions(['accountIdentity', 'playlistCanEdit', 'playlistTracksComplete', 'playlistEditorCurrent',
    'beginPlaylistEditor', 'playlistEditorMutationStale', 'finishPlaylistEditorMutation', 'apiRequestSucceeded',
    'playlistEditorFailureMessage', 'savePlaylistMetadata', 'savePlaylistRemoval', 'reviewPlaylistRemoval'],
  { state, renderTab() {}, showToast() {} });
}

test('reordering requires the whole playlist and never exceeds the playback limit', () => {
  for (const size of [1, 499, 500, 501]) {
    for (const missing of [0, 1]) {
      const app = editor(size);
      app.state.playlist.total = size + missing;
      assert.equal(app.beginPlaylistEditor('reorder'), !missing && size <= 500);
    }
  }
});

test('a partial readback updates only verified metadata and preserves both draft fields', async () => {
  for (const nameVerified of [true, false]) {
    for (const descriptionVerified of [true, false]) {
      const app = editor();
      app.beginPlaylistEditor('metadata');
      const draft = app.state.playlistEditor;
      Object.assign(draft, { name: 'New', description: 'Updated' });
      app.request = async () => ({ code: 502, loggedIn: true, partial: true, nameVerified, descriptionVerified });
      await app.savePlaylistMetadata();
      assert.equal(app.state.playlist.name, nameVerified ? 'New' : 'Original');
      assert.equal(app.state.playlist.description, descriptionVerified ? 'Updated' : 'Old');
      assert.equal(app.state.playlistEditor, draft);
      assert.deepEqual([draft.name, draft.description, draft.saving], ['New', 'Updated', '']);
    }
  }
});

test('every nonempty selection submits in playlist order and needs confirmation before removal', async () => {
  const ids = ['1', '2', '3', '4'];
  for (let mask = 1; mask < 16; mask++) {
    const app = editor(ids.length);
    app.beginPlaylistEditor('removal');
    const draft = app.state.playlistEditor;
    const chosen = ids.filter((_, i) => mask & (1 << i));
    for (const id of [...chosen].reverse()) draft.selectedIndices.add(ids.indexOf(id));
    app.reviewPlaylistRemoval();
    for (const removed of [false, true]) {
      let submitted;
      app.request = async (method, args) => {
        submitted = [method, args.pid, ...args.ids];
        return { code: 200, loggedIn: true, removed };
      };
      await app.savePlaylistRemoval();
      assert.deepEqual(submitted, ['playlistRemoveTracks', '21', ...chosen]);
      assert.equal(app.state.playlistEditor, removed ? null : draft);
      assert.deepEqual(Array.from(app.state.playlist.tracks, t => t.id), removed ? ids.filter(id => !chosen.includes(id)) : ids);
    }
  }
});
