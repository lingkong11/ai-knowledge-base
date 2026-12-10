<script setup lang="ts">
import { ref } from 'vue';
const emit = defineEmits<{ toast: [message: string] }>();
const providers = [
    { key: 'deepseek', name: 'DeepSeek', sub: 'deepseek-chat · 性价比高', glyph: 'DS', color: '#4d6bfe', tag: '演示模式', tagCls: 'green' },
    { key: 'bailian', name: '阿里百炼', sub: 'qwen-plus · 兼容 OpenAI 模式', glyph: '百', color: '#ff6a00', tag: '未配置', tagCls: 'gray' },
    { key: 'mock', name: '演示模式', sub: 'Mock · 无需密钥', glyph: 'M', color: '#64748b', tag: '可用', tagCls: 'blue' },
];
const selected = ref('deepseek');
const currentLabel = ref('DeepSeek · deepseek-chat');
function pick(key: string, label: string): void {
    selected.value = key;
    currentLabel.value = label;
    emit('toast', `已切换模型：${label}（仅演示，服务端配置未改）`);
}
</script>

<template>
  <section>
    <div class="page-head">
      <div><h1>模型与配置</h1><p>切换 LLM / Embedding 服务商，配置即时生效。</p></div>
      <span class="tag green">配置已保存</span>
    </div>
    <div class="sec-title" style="margin-top:0">LLM 服务商</div>
    <div class="grid provider-grid">
      <div v-for="p in providers" :key="p.key" class="card provider-card" :class="{ sel: selected === p.key }" @click="pick(p.key, p.name + ' · ' + p.sub.split(' · ')[0])">
        <span class="chk">✓</span>
        <div class="top">
          <span class="pico" :style="{ background: p.color }">{{ p.glyph }}</span>
          <div><h3>{{ p.name }}</h3><div class="sub">{{ p.sub }}</div></div>
        </div>
        <span class="tag" :class="p.tagCls">{{ p.tag }}</span>
      </div>
    </div>
    <div class="grid two-col" style="margin-top:22px">
      <div class="card">
        <div class="sec-title" style="margin:0 0 16px">连接参数（服务端 .env 配置）</div>
        <div class="field"><label>当前模型</label><input :value="currentLabel" readonly></div>
        <div class="field"><label>API 密钥</label><input class="masked" value="sk-********************3f9a" readonly></div>
        <button class="btn" @click="emit('toast', '密钥由服务端 .env 管理，前端仅展示掩码')">密钥说明</button>
      </div>
      <div class="card">
        <div class="sec-title" style="margin:0 0 16px">Embedding 配置</div>
        <div class="field"><label>服务商 / 模型</label><select><option>百炼 · qwen3.7-text-embedding-flash (1024)</option></select></div>
        <div class="field"><label>向量维度</label><input value="1024" readonly></div>
        <div class="notice">
          <span>⚠</span>
          <span>切换 Embedding 模型会改变向量维度，需要<b>重建索引</b>后检索才准确。</span>
        </div>
      </div>
    </div>
    <div class="card" style="margin-top:22px">
      <div class="sec-title" style="margin:0 0 12px">配置生效链路</div>
      <div class="flow">
        <span class="step">.env 环境变量（基线）</span><span class="arrow">→</span>
        <span class="step">Provider 策略</span><span class="arrow">→</span>
        <span class="step">问答 / 检索</span>
      </div>
      <p style="font-size:12px;color:var(--txt-2);margin-top:12px">密钥仅存储于服务端并加密，前端只展示掩码状态；provider 切换由服务端配置驱动。</p>
    </div>
  </section>
</template>
