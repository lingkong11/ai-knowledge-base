<script setup lang="ts">
import { useRouter } from 'vue-router';
const emit = defineEmits<{ toast: [message: string] }>();
const router = useRouter();
const libs = [
    { tag: '产品研发', tagCls: 'blue', name: '产品需求文档库', desc: '集中管理 PRD、用户故事、交互原型与版本变更记录。', docs: '328', chunks: '6.2k', status: '正常', statusTag: 'pill', bar: 'linear-gradient(90deg,#6366f1,#a855f7)' },
    { tag: '客户支持', tagCls: 'green', name: '客服知识中心', desc: '常见问题、标准话术与工单处理 SOP，支撑一线快速响应。', docs: '512', chunks: '8.1k', status: '正常', statusTag: 'pill', bar: 'linear-gradient(90deg,#22d3ee,#3b82f6)' },
    { tag: '人力行政', tagCls: 'amber', name: 'HR 制度库', desc: '员工手册、考勤与报销制度。上次索引重建于 3 天前。', docs: '86', chunks: '1.4k', status: '需重建', statusTag: 'amber', bar: 'linear-gradient(90deg,#f59e0b,#ef4444)' },
    { tag: '合规', tagCls: 'green', name: '法务与合规', desc: '合同模板、数据合规要求与隐私保护规范。', docs: '154', chunks: '2.9k', status: '正常', statusTag: 'pill', bar: 'linear-gradient(90deg,#10b981,#22d3ee)' },
    { tag: '技术', tagCls: 'blue', name: '研发技术文档', desc: '架构设计、API 手册与故障排查案例库。', docs: '176', chunks: '3.4k', status: '正常', statusTag: 'pill', bar: 'linear-gradient(90deg,#a855f7,#ec4899)' },
];
function open(kb: string): void {
    emit('toast', `打开「${kb}」`);
    router.push('/documents');
}
</script>

<template>
  <section>
    <div class="page-head">
      <div>
        <h1>知识库</h1>
        <p>按业务域组织文档，配置切片策略与检索模型。</p>
      </div>
      <button class="btn primary" @click="emit('toast', '新建知识库（原型示意）')">＋ 新建知识库</button>
    </div>
    <div class="grid kb-grid">
      <div v-for="kb in libs" :key="kb.name" class="kb-card card" @click="open(kb.name)">
        <div class="bar" :style="{ background: kb.bar }"></div>
        <span class="tag" :class="kb.tagCls">{{ kb.tag }}</span>
        <h3>{{ kb.name }}</h3>
        <p>{{ kb.desc }}</p>
        <div class="kb-meta">
          <span><b>{{ kb.docs }}</b> 文档</span>
          <span><b>{{ kb.chunks }}</b> 切片</span>
          <span v-if="kb.statusTag === 'pill'" class="pill"><i class="dot"></i>{{ kb.status }}</span>
          <span v-else class="tag amber">{{ kb.status }}</span>
        </div>
      </div>
      <div class="kb-card card" style="border-style:dashed;display:flex;align-items:center;justify-content:center;flex-direction:column;color:var(--txt-2);gap:8px" @click="emit('toast', '新建知识库')">
        <div style="font-size:28px;font-weight:300">＋</div>
        <div>新建知识库</div>
      </div>
    </div>
  </section>
</template>
