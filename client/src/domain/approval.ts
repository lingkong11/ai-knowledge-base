/** Agent 审批状态机；与后端 BrakeReason 的 PAUSED/REJECTED 语义对齐。无 DOM 依赖。
 *  用 const 对象而非 enum，便于 Node strip-types 直接单测。 */
export const ApprovalState = {
    IDLE: 'IDLE',
    PAUSED: 'PAUSED',
    APPROVED: 'APPROVED',
    REJECTED: 'REJECTED',
} as const;

export type ApprovalState = typeof ApprovalState[keyof typeof ApprovalState];

export type ApprovalAction = 'approve' | 'reject';

/** 只有 PAUSED 可流转；其余状态保持不变；未知动作抛错以暴露调用方错误。 */
export function approvalTransition(state: ApprovalState, action: ApprovalAction): ApprovalState {
    if (action !== 'approve' && action !== 'reject') {
        throw new Error('未知审批动作: ' + String(action));
    }
    if (state !== ApprovalState.PAUSED) {
        return state;
    }
    return action === 'approve' ? ApprovalState.APPROVED : ApprovalState.REJECTED;
}
