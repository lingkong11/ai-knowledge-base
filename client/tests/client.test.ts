import { test } from 'node:test';
import assert from 'node:assert/strict';
import { authHeaders, buildStreamUrl, joinApiPath } from '../src/api/client.ts';
import { tokenStore } from '../src/stores/auth.ts';

test('buildStreamUrl 对 question 做 URL 编码', () => {
  const url = buildStreamUrl('/api/chat/stream', '差旅报销标准是什么？');
  assert.equal(url, '/api/chat/stream?question=' + encodeURIComponent('差旅报销标准是什么？'));
  assert.ok(url.includes('%E5%B7%AE%E6%97%85'));
});

test('buildStreamUrl 保留 base 已有 query', () => {
  const url = buildStreamUrl('/api/chat/stream?tenant=t1', 'hi there');
  assert.equal(url, '/api/chat/stream?tenant=t1&question=hi%20there');
});

test('buildStreamUrl 空问题也产出合法 query', () => {
  assert.equal(buildStreamUrl('/api/chat/stream', ''), '/api/chat/stream?question=');
});

test('joinApiPath 规范化斜杠', () => {
  assert.equal(joinApiPath('/api', '/agent/call'), '/api/agent/call');
  assert.equal(joinApiPath('/api/', 'agent/call'), '/api/agent/call');
  assert.equal(joinApiPath('api', '/agent/call'), '/api/agent/call');
});

test('joinApiPath 保留路径参数占位符', () => {
  assert.equal(joinApiPath('/api', '/agent/pending/{threadId}'), '/api/agent/pending/{threadId}');
});

test('authHeaders 为流式请求带上 Bearer token', () => {
  tokenStore.set('stream-token');
  assert.deepEqual(authHeaders(), { Authorization: 'Bearer stream-token' });
  tokenStore.clear();
});

test('authHeaders 无 token 时不带 Authorization', () => {
  tokenStore.clear();
  assert.deepEqual(authHeaders(), {});
});
