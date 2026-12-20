import test from 'node:test';
import assert from 'node:assert/strict';
import { resolveApiBaseUrl } from './api.js';

test('uses trimmed VITE_API_BASE_URL when configured for production', () => {
  assert.equal(
    resolveApiBaseUrl({ VITE_API_BASE_URL: 'https://nyayasetu-backend.onrender.com/api/v1/' }, 'www.nyayasetu.website'),
    'https://nyayasetu-backend.onrender.com/api/v1'
  );
});

test('never falls back to localhost on non-local production hostnames', () => {
  assert.equal(resolveApiBaseUrl({}, 'www.nyayasetu.website'), '');
  assert.equal(resolveApiBaseUrl({ VITE_API_BASE_URL: 'http://localhost:8080/api/v1' }, 'www.nyayasetu.website'), '');
});

test('allows localhost fallback only on local hostnames', () => {
  assert.equal(resolveApiBaseUrl({}, 'localhost'), 'http://localhost:8080/api/v1');
  assert.equal(resolveApiBaseUrl({}, '127.0.0.1'), 'http://localhost:8080/api/v1');
});
