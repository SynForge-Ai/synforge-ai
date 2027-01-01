import assert from 'node:assert/strict';
import { test } from 'node:test';
import { slugify } from '../src/slug.js';

test('joins words with hyphens', () => {
  assert.equal(slugify('Hello, World'), 'hello-world');
});

test('removes accents', () => {
  assert.equal(slugify('Café au lait'), 'cafe-au-lait');
});

test('trims hyphens at both ends', () => {
  assert.equal(slugify('  --Done!-- '), 'done');
});
