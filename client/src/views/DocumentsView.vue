<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { useRoute } from 'vue-router';
import { listDocuments, uploadDocument } from '../api/client';
import type { DocumentDto } from '../api/types';

const emit = defineEmits<{ toast: [message: string] }>();
const route = useRoute();
const kbId = typeof route.query.kbId === 'string' ? route.query.kbId : '';
const docs = ref<DocumentDto[]>([]);
const error = ref('');
const uploading = ref(false);

async function load(): Promise<void> {
  if (!kbId) {
    error.value = '请先从知识库页选择一个知识库';
    return;
  }
  try {
    const response = await listDocuments(kbId);
    docs.value = response.items;
  } catch (e) {
    error.value = e instanceof Error ? e.message : '加载文档失败';
  }
}

async function onFile(event: Event): Promise<void> {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  if (!file) return;
  uploading.value = true;
  error.value = '';
  try {
    const result = await uploadDocument(kbId, file);
    emit('toast', result.status === 'COMPLETED'
      ? `上传完成，${result.chunkCount} 个切片`
      : `处理失败：${result.error}`);
    await load();
  } catch (e) {
    error.value = e instanceof Error ? e.message : '上传失败';
  } finally {
    uploading.value = false;
    input.value = '';
  }
}

function statusClass(status: string): string {
  return status === 'COMPLETED' ? 'green' : status === 'FAILED' ? 'red' : 'amber';
}

onMounted(load);
</script>

<template>
  <section>
    <div class="page-head">
      <div>
        <h1>文档管理 <span class="doc-kb">/ {{ kbId || '未选择知识库' }}</span></h1>
        <p>上传后自动解析、切片、向量化并写入 pgvector。</p>
      </div>
      <label class="btn primary upload-btn">
        {{ uploading ? '处理中…' : '↑ 上传文档' }}
        <input type="file" class="doc-file" accept=".pdf,.doc,.docx,.xls,.xlsx,.md,.txt,.html"
               :disabled="!kbId || uploading" @change="onFile" />
      </label>
    </div>

    <p v-if="error" class="doc-error">{{ error }}</p>

    <div class="sec-title">文档列表 <span class="tag gray">{{ docs.length }}</span></div>
    <div class="card" style="padding:4px 8px">
      <table class="table">
        <thead>
          <tr><th>文档</th><th>状态</th><th>切片</th><th>上传时间</th></tr>
        </thead>
        <tbody>
          <tr v-for="doc in docs" :key="doc.documentId">
            <td>
              <div style="font-weight:600">{{ doc.fileName }}</div>
              <div v-if="doc.error" class="doc-detail">{{ doc.error }}</div>
            </td>
            <td><span class="tag" :class="statusClass(doc.status)">{{ doc.status }}</span></td>
            <td>{{ doc.chunkCount }}</td>
            <td class="doc-detail">{{ doc.documentId }}</td>
          </tr>
          <tr v-if="docs.length === 0">
            <td colspan="4" class="doc-detail">暂无文档</td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>
</template>

<style scoped>
.doc-kb { font-size: 14px; color: var(--txt-3); font-weight: 500; }
.upload-btn { position: relative; overflow: hidden; cursor: pointer; }
.doc-file { position: absolute; inset: 0; opacity: 0; cursor: pointer; }
.doc-error { color: var(--err); font-size: 13px; }
.doc-detail { font-size: 11px; color: var(--txt-3); }
</style>
