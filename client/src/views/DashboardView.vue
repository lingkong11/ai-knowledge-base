<script setup lang="ts">
import { useRouter } from 'vue-router';
const router = useRouter();
const stats = [
    { label: '知识库', num: '6', delta: '本周新增 +2', cls: 'c-1', glyph: '▤' },
    { label: '文档总数', num: '1,284', delta: '切片 18,932 条', cls: 'c-2', glyph: '▧' },
    { label: '今日问答', num: '326', delta: '较昨日 +12%', cls: 'c-3', glyph: '◉' },
    { label: '处理中', num: '3', delta: '1 个失败待重试', cls: 'c-4', glyph: '↻' },
];
const recentKb = [
    { tag: '产品研发', tagCls: 'blue', name: '产品需求文档库', desc: 'PRD、原型说明与版本迭代记录', docs: '328', chunks: '6.2k', bar: 'linear-gradient(90deg,#6366f1,#a855f7)' },
    { tag: '客户支持', tagCls: 'green', name: '客服知识中心', desc: '常见问题、话术与工单处理规范', docs: '512', chunks: '8.1k', bar: 'linear-gradient(90deg,#22d3ee,#3b82f6)' },
];
const bars = [30, 55, 42, 70, 48, 88, 63, 96, 74, 58, 82, 100];
</script>

<template>
  <section>
    <div class="page-head">
      <div>
        <h1>工作台</h1>
        <p>早上好，陈知远。这是你的知识库运营概览。</p>
      </div>
      <div>
        <button class="btn" @click="router.push('/documents')">上传文档</button>
        <button class="btn primary" @click="router.push('/chat')">开始问答</button>
      </div>
    </div>

    <div class="demo-banner">
      <span>ⓘ</span>
      <span>当前为 <b>演示模式</b>：未配置 API 密钥时后端返回模拟内容。可在「模型与配置」切换服务商。</span>
    </div>

    <div class="grid stats">
      <div v-for="s in stats" :key="s.label" class="card stat">
        <div class="top"><span>{{ s.label }}</span><span class="ico" :class="s.cls">{{ s.glyph }}</span></div>
        <div class="num">{{ s.num }}</div>
        <div class="delta">{{ s.delta }}</div>
      </div>
    </div>

    <div class="grid two-col" style="margin-top:22px">
      <div class="card">
        <div class="sec-title" style="margin:0 0 6px">
          最近知识库
          <span class="more" style="margin-left:auto;font-size:12px;color:var(--accent);cursor:pointer" @click="router.push('/knowledge')">查看全部 →</span>
        </div>
        <div class="grid kb-grid" style="grid-template-columns:repeat(2,1fr);margin-top:12px">
          <div v-for="kb in recentKb" :key="kb.name" class="kb-card card" style="box-shadow:none" @click="router.push('/documents')">
            <div class="bar" :style="{ background: kb.bar }"></div>
            <span class="tag" :class="kb.tagCls">{{ kb.tag }}</span>
            <h3>{{ kb.name }}</h3>
            <p>{{ kb.desc }}</p>
            <div class="kb-meta"><span><b>{{ kb.docs }}</b> 文档</span><span><b>{{ kb.chunks }}</b> 切片</span></div>
          </div>
        </div>
      </div>
      <div class="card">
        <div class="sec-title" style="margin:0">文档处理流水线</div>
        <div class="flow">
          <span class="step">PENDING</span><span class="arrow">→</span>
          <span class="step">PROCESSING</span><span class="arrow">→</span>
          <span class="step">COMPLETED</span><span class="arrow">/</span>
          <span class="step" style="color:var(--err)">FAILED</span>
        </div>
        <div class="mini-chart"><i v-for="(h, i) in bars" :key="i" :style="{ height: h + '%' }"></i></div>
        <div style="font-size:11.5px;color:var(--txt-3);margin-top:8px">近 12 小时文档处理量</div>
      </div>
    </div>
  </section>
</template>
