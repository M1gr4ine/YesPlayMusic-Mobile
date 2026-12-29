'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { loadAppFunctions, fakeDocument } = require('./support/app-harness');

test('manual update check suppresses repeat taps and allows retry after failure', async () => {
  const $ = fakeDocument();
  const requests = [];
  const app = loadAppFunctions(['checkUpdate'], {
    $,
    request: method => new Promise((resolve, reject) => requests.push({ method, resolve, reject }))
  });
  const button = $('#check-update');
  const status = $('#update-status');
  const first = app.checkUpdate();
  await app.checkUpdate();
  assert.equal(requests.length, 1);
  assert.equal(requests[0].method, 'checkUpdate');
  assert.equal(button.disabled, true);
  assert.match(status.textContent, /正在检查/);
  requests[0].reject(new Error('offline'));
  await first;
  assert.equal(button.disabled, false);
  assert.match(status.textContent, /失败.*重试/);

  const retry = app.checkUpdate();
  requests[1].resolve({ version: '0.3.0' });
  await retry;
  assert.match(status.textContent, /发现新版本 0\.3\.0/);
  assert.equal(button.disabled, false);

  const again = app.checkUpdate();
  requests[2].resolve({ version: '' });
  await again;
  assert.equal(status.textContent, '已是最新版本');
});
