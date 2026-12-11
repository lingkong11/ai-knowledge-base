import { test } from 'node:test';
import assert from 'node:assert/strict';
import { DOC_UPLOAD_FIELD, buildDocForm } from '../src/api/kb.ts';

test('upload form uses the backend field name', () => {
  assert.equal(DOC_UPLOAD_FIELD, 'file');
  const form = buildDocForm(new File(['hello'], 'a.txt'));
  assert.equal(form.get('file') instanceof File, true);
  assert.equal((form.get('file') as File).name, 'a.txt');
});
