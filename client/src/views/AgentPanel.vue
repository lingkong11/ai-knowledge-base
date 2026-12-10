<script setup lang="ts">
import { ref } from 'vue';
import {
    agentCall, agentPending, agentApprove, agentCheckpoint,
} from '../api/client';
import type { ReActCallResult, AgentCheckpoint, PendingApproval, BrakeReason } from '../api/types';
import { useSessionStore } from '../stores/session';
import { ApprovalState, approvalTransition, type ApprovalState as State } from '../domain/approval';

const emit = defineEmits<{ toast: [message: string] }>();
const session = useSessionStore();

const tool = ref('leave_apply');
const argsJson = ref('{"days":2,"reason":"年假"}');
const lastResult = ref<ReActCallResult | null>(null);
const pending = ref<PendingApproval | null>(null);
const checkpoint = ref<AgentCheckpoint | null>(null);
const approvalState = ref<State>(ApprovalState.IDLE);
const busy = ref(false);

const reasonLabel: Record<BrakeReason, string> = {
    NONE: '正常完成',
    MAX_STEPS: '步数超限',
    TOKEN_BUDGET: 'Token 预算超限',
    DUPLICATE_CALL: '重复调用熔断',
    PAUSED: '等待人工审批',
    REJECTED: '已拒绝',
};

async function refreshCheckpoint(): Promise<void> {
    checkpoint.value = await agentCheckpoint(session.threadId);
}

async function call(): Promise<void> {
    busy.value = true;
    lastResult.value = null;
    pending.value = null;
    approvalState.value = ApprovalState.IDLE;
    try {
        let result = await agentCall({ threadId: session.threadId, tool: tool.value, argsJson: argsJson.value });
        if (result.reason === 'PAUSED') {
            approvalState.value = ApprovalState.PAUSED;
            pending.value = await agentPending(session.threadId);
            emit('toast', '写操作已暂停，等待人工审批');
        } else {
            emit('toast', `Agent 完成：${reasonLabel[result.reason]}`);
        }
        lastResult.value = result;
        await refreshCheckpoint();
    } catch (err) {
        emit('toast', `调用失败：${(err as Error).message}`);
    } finally {
        busy.value = false;
    }
}

async function decide(action: 'approve' | 'reject'): Promise<void> {
    if (!pending.value) return;
    busy.value = true;
    try {
        approvalState.value = approvalTransition(approvalState.value, action);
        const result = await agentApprove({ threadId: session.threadId, action });
        lastResult.value = result;
        pending.value = null;
        emit('toast', action === 'approve' ? '已批准，写工具已执行' : '已拒绝，写工具未执行');
        await refreshCheckpoint();
    } catch (err) {
        emit('toast', `审批失败：${(err as Error).message}`);
    } finally {
        busy.value = false;
    }
}
</script>

<template>
  <div class="agent-grid">
    <div class="card">
      <div class="sec-title" style="margin:0 0 12px">发起任务</div>
      <div class="field">
        <label>会话 threadId</label>
        <input :value="session.threadId" readonly />
      </div>
      <div class="field">
        <label>工具</label>
        <select v-model="tool">
          <option value="leave_apply">leave_apply（写，需审批）</option>
          <option value="kb_search">kb_search（读，自治）</option>
        </select>
      </div>
      <div class="field">
        <label>参数 JSON</label>
        <textarea v-model="argsJson" rows="3" style="width:100%;border:1px solid var(--line);background:var(--panel-2);color:var(--txt);border-radius:9px;padding:10px;font:inherit;font-size:12px"></textarea>
      </div>
      <button class="btn primary" :disabled="busy" @click="call">执行工具调用</button>

      <div v-if="lastResult" class="card" style="margin-top:14px;box-shadow:none;background:var(--panel-2)">
        <div class="metric">结果：<b>{{ lastResult.ok ? '成功' : '停止' }}</b> · 原因：<b>{{ reasonLabel[lastResult.reason] }}</b></div>
        <div style="font-size:12.5px;margin-top:8px">{{ lastResult.content }}</div>
      </div>

      <div v-if="pending" class="approval-bar">
        <span>⚠</span>
        <div style="flex:1">
          <div style="font-weight:600">写操作待审批</div>
          <div style="font-size:12px;color:var(--txt-2)">工具 {{ pending.toolName }} · 参数 {{ pending.argsJson }} · 状态 {{ approvalState }}</div>
        </div>
        <button class="btn primary sm" :disabled="busy" @click="decide('approve')">批准</button>
        <button class="btn sm" :disabled="busy" @click="decide('reject')">拒绝</button>
      </div>
    </div>

    <div class="card">
      <div class="sec-title" style="margin:0 0 12px">Checkpoint 状态</div>
      <div v-if="checkpoint" class="agent-grid" style="gap:10px">
        <div class="metric">步骤数 <b>{{ checkpoint.state.steps.length }}</b></div>
        <div class="metric">已用 Token <b>{{ checkpoint.state.usedTokens }}</b></div>
        <div class="metric">下一节点 <b>{{ checkpoint.state.nextNode }}</b></div>
        <div class="metric">checkpointId <b style="font-size:11px">{{ checkpoint.checkpointId.slice(0, 12) || '—' }}</b></div>
      </div>
      <div v-else class="metric" style="padding:16px 0">尚无 checkpoint，执行一次工具调用后展示。</div>

      <div class="sec-title" style="margin:20px 0 8px">执行轨迹</div>
      <div v-if="checkpoint && checkpoint.state.steps.length">
        <div v-for="step in checkpoint.state.steps" :key="step.seq" class="step-row">
          <span class="step-seq">{{ step.seq }}</span>
          <span><b>{{ step.node }}</b> · {{ step.toolName || '—' }}</span>
          <span class="spacer"></span>
          <span class="tag gray">{{ step.reason || 'OK' }}</span>
        </div>
      </div>
      <div v-else class="metric">暂无步骤记录。</div>
    </div>
  </div>
</template>
