import { test } from 'node:test';
import assert from 'node:assert/strict';
import { kbCreateBody, kbListPath, kbPath, docListPath, docUploadPath } from '../src/api/kb.ts';

test('kbCreateBody applies chunk defaults', () => {
  assert.deepEqual(kbCreateBody('产品文档', 'desc'), {
    name: '产品文档',
    description: 'desc',
    chunkSize: 800,
    chunkOverlap: 80,
  });
  assert.deepEqual(kbCreateBody('KB', '', 1200, 120), {
    name: 'KB',
    description: '',
    chunkSize: 1200,
    chunkOverlap: 120,
  });
});

test('kb and document paths are tenant-free', () => {
  assert.equal(kbListPath(), '/knowledge-bases');
  assert.equal(kbPath('kb-1'), '/knowledge-bases/kb-1');
  assert.equal(docListPath('kb-1'), '/knowledge-bases/kb-1/documents');
  assert.equal(docUploadPath('kb-1'), '/knowledge-bases/kb-1/documents');
});
