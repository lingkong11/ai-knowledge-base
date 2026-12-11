import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createAnswerAccumulator, degradeNotice } from '../src/domain/answer-accumulator.ts';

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

test('done 事件解析 degraded/reason 并可生成用户提示', () => {
    const acc = createAnswerAccumulator();
    acc.onDone({ provider: 'mock', totalTokens: 7, degraded: true, reason: 'TOKEN_BUDGET' });
    const snap = acc.snapshot();
    assert.equal(snap.degraded, true);
    assert.equal(snap.reason, 'TOKEN_BUDGET');
    assert.equal(degradeNotice(snap.degraded, snap.reason), '已降级：TOKEN_BUDGET');
});

test('旧 done 事件缺少降级字段按 false/null 兼容', () => {
    const acc = createAnswerAccumulator();
    acc.onDone({ provider: 'mock', totalTokens: 3 });
    const snap = acc.snapshot();
    assert.equal(snap.degraded, false);
    assert.equal(snap.reason, null);
    assert.equal(degradeNotice(snap.degraded, snap.reason), null);
});

test('degraded=true 但 reason 缺失时仍显示未知原因', () => {
    assert.equal(degradeNotice(true, null), '已降级：未知原因');
});
