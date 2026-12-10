import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createAnswerAccumulator } from '../src/domain/answer-accumulator.ts';

test('chunk 逐块累积成完整答案', () => {
    const acc = createAnswerAccumulator();
    acc.onChunk({ text: '根据', done: false });
    acc.onChunk({ text: '文档', done: false });
    acc.onChunk({ text: '回答。', done: false });
    assert.equal(acc.snapshot().answer, '根据文档回答。');
    assert.equal(acc.snapshot().streaming, true);
});

test('done 事件回填 provider 与 totalTokens 并结束流', () => {
    const acc = createAnswerAccumulator();
    acc.onChunk({ text: '答案', done: false });
    acc.onDone({ provider: 'mock', totalTokens: 42 });
    const snap = acc.snapshot();
    assert.equal(snap.answer, '答案');
    assert.equal(snap.provider, 'mock');
    assert.equal(snap.totalTokens, 42);
    assert.equal(snap.streaming, false);
});

test('error 事件记录错误并结束流', () => {
    const acc = createAnswerAccumulator();
    acc.onError('模型超时');
    const snap = acc.snapshot();
    assert.equal(snap.error, '模型超时');
    assert.equal(snap.streaming, false);
});

test('chunk 的 done=true 也结束流但不带 provider', () => {
    const acc = createAnswerAccumulator();
    acc.onChunk({ text: '完', done: true });
    assert.equal(acc.snapshot().streaming, false);
    assert.equal(acc.snapshot().answer, '完');
});

test('stop 中止流且保留已收到内容', () => {
    const acc = createAnswerAccumulator();
    acc.onChunk({ text: '部分', done: false });
    acc.stop();
    const snap = acc.snapshot();
    assert.equal(snap.answer, '部分');
    assert.equal(snap.streaming, false);
    assert.equal(snap.stopped, true);
});

test('reset 清空到初始态', () => {
    const acc = createAnswerAccumulator();
    acc.onChunk({ text: '旧内容', done: false });
    acc.onDone({ provider: 'mock', totalTokens: 9 });
    acc.reset();
    const snap = acc.snapshot();
    assert.equal(snap.answer, '');
    assert.equal(snap.totalTokens, 0);
    assert.equal(snap.error, '');
    assert.equal(snap.streaming, false);
    assert.equal(snap.stopped, false);
});
