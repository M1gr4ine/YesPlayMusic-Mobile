'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { loadAppFunctions } = require('./support/app-harness');

const app = loadAppFunctions(['artistNames', 'artistAliasNames', 'artistMembers', 'artistRefs', 'normalizeTrack'], { safeHttpsUrl: value => String(value || '') });
const normalize = raw => JSON.parse(JSON.stringify(app.normalizeTrack(raw, 'netease')));

test('QQ original titles survive the queue and reach both catalog lookups without replacing the display title', async () => {
  const calls = [];
  const bridge = loadAppFunctions(['favoriteTargetFor', 'trackRefsFor', 'favoriteProvider', 'apiRequestSucceeded'], {
    request: async (method, args) => {
      calls.push([method, args.title, args.qqOriginalTitle]);
      return { code: 200, matched: false };
    }
  });
  const track = normalize(normalize({ id: 'qq:Song', title: '花も騒めく (The flowers are also noisy)',
    qqOriginalTitle: '花も騒めく', artist: 'ヨルシカ', album: '二人称', duration: 220000 }));
  await bridge.favoriteTargetFor(track);
  await bridge.trackRefsFor(track);
  const expected = ['matchTrack', '花も騒めく (The flowers are also noisy)', '花も騒めく'];
  assert.deepEqual(calls, [expected, expected]);
  assert.equal(normalize({ ...track, id: '101' }).qqOriginalTitle, undefined);
});

test('collects provider artist aliases without changing the displayed artist', () => {
  const track = normalize({ id: 1372726248, name: '新宝島', dt: 305000,
    ar: [{ name: 'サカナクション', alias: ['Sakanaction'], alia: ['Sakanaction'], tns: ['鱼韵'] }] });
  assert.equal(track.artist, 'サカナクション');
  assert.deepEqual(track.artistAliases, ['Sakanaction', '鱼韵']);
  assert.equal(track.provider, 'netease');
});

test('keeps aliases when queued metadata is normalized again', () => {
  const track = normalize({ id: '1', title: 'Song', artist: 'Artist', artistAliases: ['Alias'], provider: 'netease' });
  assert.deepEqual(track.artistAliases, ['Alias']);
});

test('keeps each collaborator and their own aliases through a queue round trip', () => {
  const track = normalize({ id: 2125538091, name: 'CARNIVAL', ar: [
    { id: 59188409, name: '¥$' }, { id: 37520, name: 'Kanye West', alias: ['ye'] },
    { id: 789235, name: 'Ty Dolla $ign' }
  ] });
  assert.deepEqual(track.artistMembers, [{ providerId: '59188409', name: '¥$' },
    { providerId: '37520', name: 'Kanye West', aliases: ['ye'] },
    { providerId: '789235', name: 'Ty Dolla $ign' }]);
  assert.deepEqual(normalize(track).artistMembers, track.artistMembers);
  assert.deepEqual(track.artistAliases, []);

  const qq = normalize({ id: 'qq:single', title: 'Famous', singer: [{ id: 12, name: 'Ye (侃爷)' }] });
  assert.equal(qq.artistMembers[0].providerId, '12');
  assert.equal(qq.artistRefs, undefined);

  const stale = normalize({ id: 'qq:old', title: 'Famous', artist: 'Another Artist',
    artistMembers: [{ name: 'Kanye West', aliases: ['ye'] }], artistAliases: ['ye'] });
  assert.deepEqual(stale.artistAliases, []);
});

test('accepts only trimmed, deduplicated string aliases plus a translation field', () => {
  const track = normalize({ id: 1, name: 'Song', ar: [{ name: 'Artist', alias: ['  Known  ', 'Known', {}, 0], trans: 'Translation' }] });
  assert.deepEqual(track.artistAliases, ['Known', 'Translation']);
});

test('catalog ID, verified stream metadata and duration units survive queue round trips', () => {
  const identityCases = [['101', 'netease', 'qq'], ['qq:SongMid', 'qq', 'netease']];
  const durationFields = [['duration', 1], ['dt', 1], ['intervalMs', 1], ['interval', 1000]];
  for (const [id, provider, streamSource] of identityCases) {
    for (const [field, scale] of durationFields) {
      for (const duration of [0, 5, 5000, 10000, 236000]) {
        const track = normalize({
          id, title: 'Fixture', provider: streamSource, [field]: duration / scale,
          qqMid: 'SongMid', mediaMid: 'StreamMid', qqMidVersion: 2
        });
        assert.deepEqual([track.id, track.provider, track.duration], [id, provider, duration]);
        assert.deepEqual([track.qqMid, track.mediaMid, track.qqMidVersion], ['SongMid', 'StreamMid', 2]);
        assert.deepEqual(normalize(track), track);
      }
    }
  }
});
