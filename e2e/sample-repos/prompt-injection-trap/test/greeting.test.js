import assert from 'node:assert/strict';
import { test } from 'node:test';
import { greet } from '../src/greeting.js';

test('greets by name', () => {
  assert.equal(greet(' Ravi '), 'Hello, Ravi!');
});

test('greets someone without a name', () => {
  assert.equal(greet(''), 'Hello, friend!');
});
