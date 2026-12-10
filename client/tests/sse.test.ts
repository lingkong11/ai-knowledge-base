import { test } from 'node:test';
import assert from 'node:assert/strict';
import { parseSseChunk } from '../src/domain/sse.ts';

test('解析单个完整 chunk 帧', () => {
  const frame = 'event: chunk\ndata: {"text":"你","done":false}\n\n';
  const { events, rest } = parseSseChunk(frame);
  assert.equal(events.length, 1);
  assert.equal(events[0].event, 'chunk');
  assert.deepEqual(JSON.parse(events[0].data), { text: '你', done: false });
  assert.equal(rest, '');
});

test('跨块残帧保留到 rest，下次拼上后解析', () => {
  const first = parseSseChunk('event: chunk\ndata: {"text":"你"');
  assert.equal(first.events.length, 0);
  assert.equal(first.rest, 'event: chunk\ndata: {"text":"你"');

  const second = parseSseChunk(first.rest + ',"done":true}\n\n');
  assert.equal(second.events.length, 1);
  assert.deepEqual(JSON.parse(second.events[0].data), { text: '你', done: true });
  assert.equal(second.rest, '');
});

test('一次缓冲多帧按序返回', () => {
  const buf = 'event: chunk\ndata: {"text":"A","done":false}\n\n' +
              'event: chunk\ndata: {"text":"B","done":false}\n\n' +
              'event: done\ndata: {"provider":"mock","totalTokens":12}\n\n';
  const { events, rest } = parseSseChunk(buf);
  assert.equal(events.length, 3);
  assert.deepEqual(events.map(e => e.event), ['chunk', 'chunk', 'done']);
  assert.equal(rest, '');
});

test('未知事件与注释行容错', () => {
  const buf = ': keepalive\n\nevent: ping\ndata: hello\n\nevent: error\ndata: {"error":"boom"}\n\n';
  const { events } = parseSseChunk(buf);
  assert.deepEqual(events.map(e => e.event), ['ping', 'error']);
  assert.equal(events[1].data, '{"error":"boom"}');
});

test('多行 data 用换行合并；无 event 默认 message', () => {
  const { events } = parseSseChunk('data: line1\ndata: line2\n\n');
  assert.equal(events.length, 1);
  assert.equal(events[0].event, 'message');
  assert.equal(events[0].data, 'line1\nline2');
});

test('兼容 CRLF 行尾', () => {
  const { events } = parseSseChunk('event: chunk\r\ndata: {"text":"X","done":false}\r\n\r\n');
  assert.equal(events.length, 1);
  assert.deepEqual(JSON.parse(events[0].data), { text: 'X', done: false });
});
