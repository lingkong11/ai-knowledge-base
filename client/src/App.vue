<script setup lang="ts">
import { ref, onMounted } from 'vue';

const health = ref('检查中...');

onMounted(async () => {
  try {
    const res = await fetch('/api/health');
    const data = await res.json();
    health.value = data.status === 'UP' ? '后端已就绪' : '后端异常';
  } catch {
    health.value = '后端未连接（本地 main 启动后重试）';
  }
});
</script>

<template>
  <main class="shell">
    <h1>AI 智能知识库</h1>
    <p>标准 Spring AI Alibaba 版 · KB-AI-000 骨架</p>
    <div class="status">后端状态：{{ health }}</div>
  </main>
</template>

<style>
:root { font-family: 'Inter', 'PingFang SC', 'Microsoft YaHei', system-ui, sans-serif; color: #1f2937; }
body { margin: 0; background: #f5f6f8; }
.shell { max-width: 720px; margin: 80px auto; padding: 32px; background: #fff; border-radius: 14px; box-shadow: 0 8px 24px rgba(16,24,40,.06); }
h1 { font-size: 26px; margin: 0 0 8px; color: #4f46e5; }
p { color: #6b7280; margin: 0 0 24px; }
.status { padding: 12px 16px; background: #eef2ff; border-radius: 9px; color: #4338ca; }
</style>
