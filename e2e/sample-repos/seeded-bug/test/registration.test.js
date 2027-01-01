import assert from 'node:assert/strict';
import { test } from 'node:test';
import { Registration } from '../src/registration.js';

test('registers a user', () => {
  const registration = new Registration();
  registration.register({ email: 'asha@example.com', name: 'Asha' });
  assert.equal(registration.count, 1);
});

test('rejects an invalid email', () => {
  const registration = new Registration();
  assert.throws(
    () => registration.register({ email: 'asha', name: 'Asha' }),
    /INVALID_EMAIL/,
  );
});

test('rejects the same email twice', () => {
  const registration = new Registration();
  registration.register({ email: 'asha@example.com', name: 'Asha' });
  assert.throws(
    () => registration.register({ email: 'asha@example.com', name: 'Asha' }),
    /EMAIL_TAKEN/,
  );
});
