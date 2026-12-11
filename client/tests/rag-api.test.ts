import { test } from 'node:test';
import assert from 'node:assert/strict';
import { buildRagStreamUrl, ragQueryBody } from '../src/api/kb.ts';

test('buildRagStreamUrl encodes question and appends kbIds/topK', () => {
  const url = buildRagStreamUrl('/api/conversation/stream', '差旅报销？', ['kb-1', 'kb-2'], 7);
  assert.equal(url, '/api/conversation/stream?question=%E5%B7%AE%E6%97%85%E6%8A%A5%E9%94%80%EF%BC%9F&kbIds=kb-1%2Ckb-2&topK=7');
});

test('buildRagStreamUrl omits kbIds when empty (all knowledge bases)', () => {
  const url = buildRagStreamUrl('/api/conversation/stream', 'hi', [], 5);
  assert.equal(url, '/api/conversation/stream?question=hi&topK=5');
  assert.ok(!url.includes('kbIds'));
});

test('ragQueryBody mirrors backend QueryRequest fields', () => {
  assert.deepEqual(ragQueryBody('差旅？', ['kb-1'], 7), {
    tenantId: 'principal',
    question: '差旅？',
    topK: 7,
    kbIds: ['kb-1'],
    docTypes: [],
  });
});

test('ragQueryBody allows explicit tenantId override', () => {
  assert.equal(ragQueryBody('hi', [], 5, 't1').tenantId, 't1');
});

test('ragQueryBody defaults topK and empty kbIds', () => {
  const body = ragQueryBody('hi', []);
  assert.equal(body.topK, 5);
  assert.deepEqual(body.kbIds, []);
});
