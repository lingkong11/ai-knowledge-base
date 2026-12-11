<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { createKnowledgeBase, listKnowledgeBases } from '../api/client';
import type { KnowledgeBaseDto } from '../api/types';

const emit = defineEmits<{ toast: [message: string] }>();
const router = useRouter();
const libs = ref<KnowledgeBaseDto[]>([]);
const showForm = ref(false);
const name = ref('');
const description = ref('');
const error = ref('');

async function load(): Promise<void> {
  try {
    const response = await listKnowledgeBases();
    libs.value = response.items;
  } catch (e) {
    error.value = e instanceof Error ? e.message : '加载知识库失败';
  }
}

async function create(): Promise<void> {
  if (!name.value.trim()) {
    emit('toast', '请填写知识库名称');
    return;
  }
  try {
    await createKnowledgeBase(name.value, description.value);
    name.value = '';
    description.value = '';
    showForm.value = false;
    emit('toast', '知识库已创建');
    await load();
  } catch (e) {
    error.value = e instanceof Error ? e.message : '创建失败';
  }
}

function open(kb: KnowledgeBaseDto): void {
  router.push({ path: '/documents', query: { kbId: kb.id } });
}

onMounted(load);
</script>

<template>
  <section>
    <div class="page-head">
      <div>
        <h1>知识库</h1>
        <p>按业务域组织文档，配置切片策略与检索模型。</p>
      </div>
      <button class="btn primary" @click="showForm = !showForm">＋ 新建知识库</button>
    </div>

    <div v-if="showForm" class="card kb-form">
      <input v-model="name" class="kb-input" placeholder="知识库名称" />
      <input v-model="description" class="kb-input" placeholder="描述（可选）" />
      <button class="btn primary" @click="create">创建</button>
    </div>
    <p v-if="error" class="kb-error">{{ error }}</p>

    <div class="grid kb-grid">
      <div v-for="kb in libs" :key="kb.id" class="kb-card card" @click="open(kb)">
        <div class="bar"></div>
        <span class="tag green">租户 {{ kb.tenantId }}</span>
        <h3>{{ kb.name }}</h3>
        <p>{{ kb.description || '暂无描述' }}</p>
        <div class="kb-meta">
          <span><b>{{ kb.chunkSize }}</b> 切片大小</span>
          <span><b>{{ kb.chunkOverlap }}</b> 重叠</span>
          <span class="pill"><i class="dot"></i>{{ kb.status }}</span>
        </div>
      </div>
      <div v-if="libs.length === 0 && !error" class="kb-card card empty">还没有知识库，点击右上角新建。</div>
    </div>
  </section>
</template>

<style scoped>
.kb-form { display: flex; gap: 10px; padding: 14px; margin-bottom: 16px; align-items: center; }
.kb-input { flex: 1; padding: 9px 11px; border: 1px solid var(--line); border-radius: 8px; background: var(--panel-2); color: var(--txt); font: inherit; }
.kb-error { color: var(--err); font-size: 13px; }
.empty { display: flex; align-items: center; justify-content: center; color: var(--txt-3); border-style: dashed; }
.bar { height: 4px; background: linear-gradient(90deg, #6366f1, #a855f7); }
</style>
