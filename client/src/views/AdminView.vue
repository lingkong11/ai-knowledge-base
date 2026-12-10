<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { evalReport, rerankReport } from '../api/client';
import type { EvalReport, RerankComparison, FailureCategory } from '../api/types';
import AgentPanel from './AgentPanel.vue';

const emit = defineEmits<{ toast: [message: string] }>();
const report = ref<EvalReport | null>(null);
const rerank = ref<RerankComparison | null>(null);
const evalError = ref('');

const categoryLabel: Record<FailureCategory, string> = {
    NO_RECALL: '未召回', FILTERED: '被过滤', RANKED_OUT: '排序淘汰',
};
const categoryTag: Record<FailureCategory, string> = {
    NO_RECALL: 'red', FILTERED: 'amber', RANKED_OUT: 'blue',
};

function pct(value: number): string {
    return (value * 100).toFixed(1) + '%';
}

onMounted(async () => {
    try {
        report.value = await evalReport();
    } catch (err) {
        evalError.value = (err as Error).message;
    }
    try {
        rerank.value = await rerankReport();
    } catch (err) {
        evalError.value = evalError.value || (err as Error).message;
    }
});
</script>

<template>
  <section>
    <div class="page-head">
      <div><h1>管理后台</h1><p>评估指标、Rerank 对比与 Agent 任务面板。</p></div>
    </div>

    <div class="grid stats">
      <div class="card stat"><div class="top"><span>数据集版本</span><span class="ico c-1">V</span></div><div class="num" style="font-size:20px">{{ report?.datasetVersion ?? '—' }}</div><div class="delta">Golden Set</div></div>
      <div class="card stat"><div class="top"><span>样本数</span><span class="ico c-2">N</span></div><div class="num">{{ report?.sampleCount ?? '—' }}</div><div class="delta">评估用例</div></div>
      <div class="card stat"><div class="top"><span>Hit Rate</span><span class="ico c-3">H</span></div><div class="num">{{ report ? pct(report.hitRate) : '—' }}</div><div class="delta">基线命中率</div></div>
      <div class="card stat"><div class="top"><span>Rerank 后</span><span class="ico c-4">R</span></div><div class="num">{{ rerank ? pct(rerank.afterHitRate) : '—' }}</div><div class="delta">对比 before {{ rerank ? pct(rerank.beforeHitRate) : '—' }}</div></div>
    </div>

    <div v-if="evalError" class="demo-banner" style="margin-top:18px">评估数据未加载：{{ evalError }}（服务端未启动或评估端点异常）</div>

    <div class="grid two-col" style="margin-top:22px">
      <div class="card">
        <div class="sec-title" style="margin:0 0 12px">失败样本归因</div>
        <div v-if="report && report.failures.length">
          <div v-for="(f, i) in report.failures" :key="i" class="step-row">
            <span class="step-seq">{{ i + 1 }}</span>
            <span style="flex:1">{{ f.question }}</span>
            <span class="tag" :class="categoryTag[f.category]">{{ categoryLabel[f.category] }}</span>
          </div>
        </div>
        <div v-else class="metric" style="padding:12px 0">无失败样本，或数据未加载。</div>
        <p v-if="report?.note" style="font-size:11.5px;color:var(--txt-3);margin-top:10px">{{ report.note }}</p>
      </div>
      <div class="card">
        <div class="sec-title" style="margin:0 0 12px">Rerank 前后对比</div>
        <template v-if="rerank">
          <div class="metric">改善 <b>{{ rerank.improvedCases }}</b> · 退化 <b>{{ rerank.regressedCases }}</b></div>
          <div class="mini-chart" style="height:90px">
            <i :style="{ height: pct(rerank.beforeHitRate), flex: '2' }"></i>
            <i :style="{ height: pct(rerank.afterHitRate), flex: '2', background: 'linear-gradient(180deg,var(--ok),var(--ok-soft))' }"></i>
          </div>
          <div style="font-size:11.5px;color:var(--txt-3);margin-top:6px">左：before · 右：after</div>
        </template>
        <div v-else class="metric" style="padding:16px 0">对比数据未加载。</div>
      </div>
    </div>

    <div class="sec-title">Agent 任务面板（HITL）</div>
    <AgentPanel @toast="(m: string) => emit('toast', m)" />
  </section>
</template>
