<script setup lang="ts">
import { ref, nextTick, onMounted } from 'vue';
import { authHeaders, fetchHealth, listKnowledgeBases, ragQuery } from '../api/client';
import type { ChunkDto, DoneDto, ErrorDto, KnowledgeBaseDto } from '../api/types';
import { buildRagStreamUrl } from '../api/kb';
import { parseSseChunk } from '../domain/sse';
import { createAnswerAccumulator, degradeNotice } from '../domain/answer-accumulator';
import { useSessionStore } from '../stores/session';

const emit = defineEmits<{ toast: [message: string] }>();
const session = useSessionStore();
const question = ref('');
const streaming = ref(false);
const useStream = ref(true);
const provider = ref('检测中…');
const msgsBox = ref<HTMLElement | null>(null);

// KB-AI-017: 真实知识库多选范围。selectedKbIds 为空 = “全部”（不传 kbIds）。
const knowledgeBases = ref<KnowledgeBaseDto[]>([]);
const selectedKbIds = ref<string[]>([]);
const allKbs = ref(true);

onMounted(() => {
    listKnowledgeBases()
        .then(res => { knowledgeBases.value = res.items; })
        .catch(() => { emit('toast', '知识库列表加载失败，范围为全部'); });
});

function toggleKb(id: string): void {
    allKbs.value = false;
    const idx = selectedKbIds.value.indexOf(id);
    if (idx >= 0) selectedKbIds.value = selectedKbIds.value.filter(x => x !== id);
    else selectedKbIds.value = [...selectedKbIds.value, id];
    // 无勾选等同“全部”
    if (selectedKbIds.value.length === 0) allKbs.value = true;
}

function selectAll(): void {
    allKbs.value = true;
    selectedKbIds.value = [];
}

/** 本次问答实际生效的 kbIds（空 = 全部）。 */
function scopeKbIds(): string[] {
    return allKbs.value ? [] : [...selectedKbIds.value];
}

fetchHealth()
    .then(h => { provider.value = h.status === 'UP' ? '后端已就绪' : '后端异常'; })
    .catch(() => { provider.value = '后端未连接（本地 main 启动后重试）'; });

async function scrollDown(): Promise<void> {
    await nextTick();
    if (msgsBox.value) msgsBox.value.scrollTop = msgsBox.value.scrollHeight;
}

async function sendOnce(q: string, id: string): Promise<void> {
    try {
        // KB-AI-017: 非流式也走 RAG query，带范围与真实来源。
        const result = await ragQuery(q, scopeKbIds());
        session.updateMessage(id, {
            text: result.answer,
            provider: 'rag',
            usage: {
                promptTokens: result.promptTokens,
                completionTokens: result.completionTokens,
                totalTokens: result.totalTokens,
            },
            sources: result.sources,
            degraded: result.degraded,
            reason: result.reason ?? null,
            streaming: false,
        });
        provider.value = 'rag';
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
        // KB-AI-017: 流式走 RAG 端点，带知识库范围；来源在流结束后另调 query 拉取。
        const response = await fetch(buildRagStreamUrl('/api/conversation/stream', q, scopeKbIds()), {
            signal: abortController.signal,
            headers: authHeaders(),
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
                        degraded: snap.degraded,
                        reason: snap.reason,
                        streaming: false,
                    });
                    provider.value = snap.provider;
                    // KB-AI-017: 流结束后另调非流式 query 拉真实来源；失败不覆盖答案。
                    try {
                        const result = await ragQuery(q, scopeKbIds());
                        session.updateMessage(id, { sources: result.sources });
                    } catch {
                        emit('toast', '来源加载失败，答案已保留');
                    }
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
      <div><h1>智能问答</h1><p>基于所选知识库范围的检索增强问答，来源真实可溯。</p></div>
      <div class="pill"><i class="dot"></i><span>当前模型：{{ provider }}</span></div>
    </div>
    <div class="chat-wrap">
      <aside class="chat-side">
        <div class="hd">会话列表</div>
        <div class="kb-pick">
          <label>知识库范围</label>
          <label class="kb-all" style="display:flex;align-items:center;gap:7px;margin-top:8px;font-size:12.5px;cursor:pointer">
            <input type="checkbox" :checked="allKbs" @change="selectAll" /> 全部知识库
          </label>
          <div class="kb-list" style="margin-top:6px;max-height:160px;overflow:auto">
            <label v-for="kb in knowledgeBases" :key="kb.id"
                   style="display:flex;align-items:center;gap:7px;margin:5px 0;font-size:12px;cursor:pointer">
              <input type="checkbox" :checked="!allKbs && selectedKbIds.includes(kb.id)"
                     @change="toggleKb(kb.id)" />
              <span>{{ kb.name }}</span>
            </label>
            <div v-if="knowledgeBases.length === 0" style="font-size:11px;color:var(--txt-3)">
              暂无知识库（范围=全部）
            </div>
          </div>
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
              <div v-if="degradeNotice(msg.degraded, msg.reason)" class="tag amber" style="margin-top:8px">
                {{ degradeNotice(msg.degraded, msg.reason) }}
              </div>
              <div v-if="msg.usage" style="margin-top:10px;font-size:11px;color:var(--txt-3)">
                provider {{ msg.provider }} · tokens {{ msg.usage.totalTokens }}
              </div>
              <div v-if="msg.sources && msg.sources.length" class="sources">
                <div v-for="(src, i) in msg.sources" :key="src.chunkId" class="src">
                  <span class="n">{{ i + 1 }}</span>
                  <span>{{ src.docId }} · {{ src.content }}（{{ src.source }}）</span>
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
              <span class="hint">{{ useStream ? 'SSE 逐块返回' : '一次性返回' }} · 按所选知识库范围检索</span>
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
