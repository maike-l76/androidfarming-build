const test = require('node:test');
const assert = require('node:assert/strict');
const crypto = require('node:crypto');

function normalizeUrl(value) {
  let url;
  try { url = new URL(String(value || '').trim()); } catch { throw new Error('invalid'); }
  if (!['http:', 'https:'].includes(url.protocol)) throw new Error('protocol');
  return url.href;
}
function normalizeRun(urls, concurrency, delayMs) {
  if (!Array.isArray(urls) || !urls.length) throw new Error('empty');
  return {
    urls: urls.map(normalizeUrl),
    concurrency: Math.max(1, Math.min(64, Number(concurrency) || 1)),
    delayMs: Math.max(250, Math.min(30000, Number(delayMs) || 1000))
  };
}
test('accepts only HTTP and HTTPS URLs', () => {
  assert.equal(normalizeUrl('https://example.com'), 'https://example.com/');
  assert.throws(() => normalizeUrl('javascript:alert(1)'));
  assert.throws(() => normalizeUrl('file:///C:/secret.txt'));
});
test('clamps concurrency and delay to supported ranges', () => {
  const result = normalizeRun(['https://example.com'], 99, 5);
  assert.equal(result.concurrency, 64);
  assert.equal(result.delayMs, 250);
});
test('supports a large user-selected window count up to the safety ceiling', () => {\n  const result = normalizeRun(['https://example.com'], 48, 1000);\n  assert.equal(result.concurrency, 48);\n});\ntest('rejects an empty run', () => { assert.throws(() => normalizeRun([], 2, 1000)); });
test('uses independent persistent account partitions', () => {
  const partition = id => 'persist:af-' + String(id).replace(/[^a-zA-Z0-9_-]/g, '').slice(0, 48);
  assert.notEqual(partition(crypto.randomUUID()), partition(crypto.randomUUID()));
});
