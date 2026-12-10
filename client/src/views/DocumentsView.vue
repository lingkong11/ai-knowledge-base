<script setup lang="ts">
const emit = defineEmits<{ toast: [message: string] }>();
interface DocRow {
    name: string; ext: string; color: string; size: string; chunks: string;
    status: 'COMPLETED' | 'PROCESSING' | 'FAILED' | 'PENDING'; detail: string; time: string;
}
const docs: DocRow[] = [
    { name: '2026-Q4 产品路线图.pdf', ext: 'PDF', color: '#ef4444', size: '4.2 MB', chunks: '86', status: 'COMPLETED', detail: '已索引 · 向量化完成', time: '12-09 10:24' },
    { name: '智能问答需求说明书.docx', ext: 'DOC', color: '#2563eb', size: '1.8 MB', chunks: '62', status: 'PROCESSING', detail: '切片生成中 62/100', time: '12-09 10:31' },
    { name: '需求优先级排期表.xlsx', ext: 'XLS', color: '#059669', size: '890 KB', chunks: '41', status: 'COMPLETED', detail: '已索引 · 向量化完成', time: '12-09 09:12' },
    { name: 'API-设计规范.md', ext: 'MD', color: '#7c3aed', size: '120 KB', chunks: '0', status: 'FAILED', detail: '解析失败：字体兼容性问题', time: '12-08 18:40' },
    { name: '竞品分析报告.txt', ext: 'TXT', color: '#0891b2', size: '64 KB', chunks: '0', status: 'PENDING', detail: '等待处理', time: '12-09 10:33' },
];
const statusTag: Record<DocRow['status'], string> = {
    COMPLETED: 'green', PROCESSING: 'amber', FAILED: 'red', PENDING: 'gray',
};
function act(row: DocRow): void {
    const action = row.status === 'FAILED' ? '已重新加入处理队列' :
        (row.status === 'PROCESSING' ? '查看处理进度' : '预览文档');
    emit('toast', action);
}
</script>

<template>
  <section>
    <div class="page-head">
      <div>
        <h1>文档管理 <span style="font-size:14px;color:var(--txt-3);font-weight:500">/ 产品需求文档库</span></h1>
        <p>拖拽上传，系统自动解析、切片并向量化。</p>
      </div>
      <button class="btn primary" @click="emit('toast', '上传入口（后端上传端点待接入）')">↑ 上传文档</button>
    </div>

    <div class="drop" @click="emit('toast', '文件选择框（原型示意）')">
      <div class="up-ico">↑</div>
      <div style="font-weight:600;color:var(--txt)">拖拽文件到此处，或点击上传</div>
      <div style="font-size:12px;margin-top:5px">支持 PDF / Word / Excel / Markdown / TXT / HTML，单文件 ≤ 100MB</div>
    </div>

    <div class="sec-title">文档列表 <span class="tag gray" style="margin-left:6px">328</span></div>
    <div class="card" style="padding:4px 8px">
      <table class="table">
        <thead>
          <tr><th>文档</th><th>大小</th><th>切片</th><th>状态</th><th>上传时间</th><th style="text-align:right">操作</th></tr>
        </thead>
        <tbody>
          <tr v-for="doc in docs" :key="doc.name">
            <td>
              <div class="file-cell">
                <span class="file-ico" :style="{ background: doc.color }">{{ doc.ext }}</span>
                <div>
                  <div style="font-weight:600">{{ doc.name }}</div>
                  <div style="font-size:11px;color:var(--txt-3)">{{ doc.detail }}</div>
                </div>
              </div>
            </td>
            <td>{{ doc.size }}</td>
            <td>{{ doc.chunks }}</td>
            <td>
              <span class="tag" :class="statusTag[doc.status]">{{ doc.status }}</span>
              <div v-if="doc.status === 'PROCESSING'" class="progress"><i style="width:62%;background:var(--warn)"></i></div>
            </td>
            <td>{{ doc.time }}</td>
            <td style="text-align:right"><button class="btn sm" @click="act(doc)">{{ doc.status === 'FAILED' ? '重试' : (doc.status === 'PROCESSING' ? '进度' : '预览') }}</button></td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>
</template>
