import { test } from 'node:test';
import assert from 'node:assert/strict';
import { approvalTransition, ApprovalState } from '../src/domain/approval.ts';

test('PAUSED + approve -> APPROVED', () => {
    assert.equal(approvalTransition(ApprovalState.PAUSED, 'approve'), ApprovalState.APPROVED);
});

test('PAUSED + reject -> REJECTED', () => {
    assert.equal(approvalTransition(ApprovalState.PAUSED, 'reject'), ApprovalState.REJECTED);
});

test('非 PAUSED 状态不流转', () => {
    for (const state of [ApprovalState.IDLE, ApprovalState.APPROVED, ApprovalState.REJECTED]) {
        assert.equal(approvalTransition(state, 'approve'), state);
        assert.equal(approvalTransition(state, 'reject'), state);
    }
});

test('未知 action 抛错', () => {
    assert.throws(
        () => approvalTransition(ApprovalState.PAUSED, 'maybe' as never),
        /未知审批动作/
    );
});

test('PAUSED -> approve -> 再 approve 保持 APPROVED（幂等）', () => {
    const after = approvalTransition(ApprovalState.PAUSED, 'approve');
    assert.equal(approvalTransition(after, 'approve'), ApprovalState.APPROVED);
});
