const test = require('node:test');
const assert = require('node:assert');
const { pick, kind, greet } = require('../src/shapes.js');

test('shapes', () => {
  assert.strictEqual(pick(1, 0), 1);
  assert.strictEqual(pick(0, 1), 2);
  assert.strictEqual(kind(1), 'one');
  assert.strictEqual(greet('Ann'), 'hi Ann');
});
