<script setup lang="ts">
import { ref, nextTick } from 'vue';
import { buildStreamUrl, chatOnce, fetchHealth } from '../api/client';
import type { ChunkDto, DoneDto, ErrorDto, HitDto } from '../api/types';
import { parseSseChunk } from '../domain/sse';
import { createAnswerAccumulator } from '../domain/answer-accumulator';
import { useSessionStore } from '../stores/session';

const emit = defineEmits<{ toast: [message: string] }>();
const session = useSessionStore();
const question = ref('');
const streaming = ref(false);
const useStream = ref(true);
const provider = ref('检测中…');
const msgsBox = ref<HTMLElement | null>(null);

// 演示来源：后端 chat 契约不含来源字段，真实来源需扩展 chat 响应（范围外）。
const demoSources: HitDto[] = [
    { chunkId: 'demo-1', docId: '2026-Q4 产品路线图.pdf', content: '第 3 页里程碑', score: 0.92, source: 'vector' },
    { chunkId: 'demo-2', docId: '需求优先级排期表.xlsx', content: 'Sheet2 优先级', score: 0.87, source: 'bm25' },
];

fetchHealth()
    .then(h => { provider.value = h.status === 'UP' ? '后端已就绪' : '后端异常'; })
    .catch(() => { provider.value = '后端未连接（本地 main 启动后重试）'; });

async function scrollDown(): Promise<void> {
    await nextTick();
    if (msgsBox.value) msgsBox.value.scrollTop = msgsBox.value.scrollHeight;
}

async function sendOnce(q: string, id: string): Promise<void> {
    try {
        const reply = await chatOnce(q);
        session.updateMessage(id, {
            text: reply.answer,
            provider: reply.provider,
            usage: reply.usage,
            sources: demoSources,
            streaming: false,
        });
        provider.value = reply.provider;
    } catch (err) {
        session.updateMessage(id, { error: (err as Error).message, streaming: false });
    }
    await scrollDown();
}

let abortController: AbortController | null = null;

async function sendStream(q: string, id: string): Promise<void> {
    abortController = new AbortController();
    const acc = createAnswerAccumulator();
    acc.onChunk({ text: '', done: false });
    streaming.value = true;
    try {
        const response = await fetch(buildStreamUrl('/api/chat/stream', q), {
            signal: abortController.signal,
        });
        if (!response.ok || !response.body) {
            throw new Error(`HTTP ${response.status}`);
        }
        const reader = response.body.getReader();
        const decoder = new TextDecoder();
        let buffer = '';
        while (true) {
            const { done, value } = await reader.read();
            if (done) break;
            buffer += decoder.decode(value, { stream: true });
            const { events, rest } = parseSseChunk(buffer);
            buffer = rest;
            for (const ev of events) {
                if (ev.event === 'chunk') {
                    const chunk = JSON.parse(ev.data) as ChunkDto;
                    acc.onChunk(chunk);
                    session.updateMessage(id, { text: acc.snapshot().answer, streaming: acc.snapshot().streaming });
                    await scrollDown();
                } else if (ev.event === 'done') {
                    const done = JSON.parse(ev.data) as DoneDto;
                    acc.onDone(done);
                    const snap = acc.snapshot();
                    session.updateMessage(id, {
                        provider: snap.provider,
                        usage: { promptTokens: 0, completionTokens: 0, totalTokens: snap.totalTokens },
                        sources: demoSources,
                        streaming: false,
                    });
                    provider.value = snap.provider;
                } else if (ev.event === 'error') {
                    const error = JSON.parse(ev.data) as ErrorDto;
                    acc.onError(error.error);
                    session.updateMessage(id, { error: error.error, streaming: false });
                }
            }
        }
        if (acc.snapshot().streaming) {
            acc.stop();
            session.updateMessage(id, { streaming: false });
        }
    } catch (err) {
        const message = (err as Error).name === 'AbortError' ? '已停止生成' : (err as Error).message;
        acc.onError(message);
        session.updateMessage(id, { error: message, streaming: false });
    } finally {
        streaming.value = false;
        abortController = null;
    }
}

async function send(): Promise<void> {
    const q = question.value.trim();
    if (!q || streaming.value) return;
    question.value = '';
    session.addMessage({ role: 'me', text: q });
    const reply = session.addMessage({ role: 'ai', text: '', streaming: true });
    await scrollDown();
    if (useStream.value) {
        await sendStream(q, reply.id);
    } else {
        await sendOnce(q, reply.id);
    }
}

function stop(): void {
    abortController?.abort();
    emit('toast', '已停止生成');
}

function keys(event: KeyboardEvent): void {
    if (event.key === 'Enter' && !event.shiftKey) {
        event.preventDefault();
        void send();
    }
}
</script>

<template>
  <section>
    <div class="page-head" style="margin-bottom:16px">
      <div><h1>智能问答</h1><p>基于知识库的检索增强问答（来源区为演示结构，见说明）。</p></div>
      <div class="pill"><i class="dot"></i><span>当前模型：{{ provider }}</span></div>
    </div>
    <div class="chat-wrap">
      <aside class="chat-side">
        <div class="hd">会话列表</div>
        <div class="kb-pick">
          <label>知识库范围</label>
          <select style="width:100%;margin-top:7px;font-size:12.5px">
            <option>全部知识库</option>
            <option>产品需求文档库</option>
            <option>客服知识中心</option>
          </select>
        </div>
        <ul class="sess">
          <li class="on">◉ 当前会话</li>
        </ul>
        <div style="padding:12px;border-top:1px solid var(--line)">
          <button class="btn sm" style="width:100%;justify-content:center" @click="session.newSession(); emit('toast', '已新建会话')">＋ 新建会话</button>
        </div>
      </aside>
      <div class="chat-main">
        <div class="chat-hd">
          <span class="title">问答会话</span>
          <span class="tag gray">{{ session.messages.length }} 条消息</span>
          <div class="spacer"></div>
          <label class="pill" style="cursor:pointer">
            <input type="checkbox" v-model="useStream" :disabled="streaming" /> SSE 流式
          </label>
        </div>
        <div class="msgs" ref="msgsBox">
          <div v-for="msg in session.messages" :key="msg.id" class="msg" :class="msg.role">
            <div class="av">{{ msg.role === 'me' ? '陈' : 'AI' }}</div>
            <div class="bubble">
              <span>{{ msg.text }}</span>
              <span v-if="msg.streaming" class="typing"></span>
              <div v-if="msg.error" class="tag red" style="margin-top:8px">{{ msg.error }}</div>
              <div v-if="msg.usage" style="margin-top:10px;font-size:11px;color:var(--txt-3)">
                provider {{ msg.provider }} · tokens {{ msg.usage.totalTokens }}
              </div>
              <div v-if="msg.sources && msg.sources.length" class="sources">
                <div v-for="(src, i) in msg.sources" :key="src.chunkId" class="src">
                  <span class="n">{{ i + 1 }}</span>
                  <span>{{ src.docId }} · {{ src.content }}（{{ src.source }}，演示）</span>
                  <span class="score">{{ src.score.toFixed(2) }}</span>
                </div>
              </div>
            </div>
          </div>
        </div>
        <div class="composer">
          <div class="box">
            <textarea v-model="question" :placeholder="useStream ? '向知识库提问，Enter 发送，Shift+Enter 换行…' : '非流式模式：Enter 发送…'" @keydown="keys"></textarea>
            <div class="row">
              <span class="hint">{{ useStream ? 'SSE 逐块返回' : '一次性返回' }} · 来源区为演示结构</span>
              <div class="spacer"></div>
              <button v-if="streaming" class="btn sm" @click="stop">停止生成</button>
              <button class="btn primary sm" :disabled="streaming || !question.trim()" @click="send">发送 ↗</button>
            </div>
          </div>
        </div>
      </div>
    </div>
  </section>
</template>
