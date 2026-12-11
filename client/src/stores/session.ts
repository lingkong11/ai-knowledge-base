import { defineStore } from 'pinia';
import { ref } from 'vue';
import type { HitDto } from '../api/types';

export interface ChatMessage {
    id: string;
    role: 'me' | 'ai';
    text: string;
    sources?: HitDto[];
    usage?: { promptTokens: number; completionTokens: number; totalTokens: number };
    provider?: string;
    error?: string;
    streaming?: boolean;
    degraded?: boolean;
    reason?: string | null;
}

function newId(): string {
    return 'm' + Date.now().toString(36) + Math.random().toString(36).slice(2, 7);
}

/** 会话态：消息列表 + 当前 threadId（Agent 面板共用）。 */
export const useSessionStore = defineStore('session', () => {
    const messages = ref<ChatMessage[]>([]);
    const threadId = ref('web-' + newId());

    function addMessage(msg: Omit<ChatMessage, 'id'>): ChatMessage {
        const full: ChatMessage = { id: newId(), ...msg };
        messages.value.push(full);
        return full;
    }

    function updateMessage(id: string, patch: Partial<ChatMessage>): void {
        const msg = messages.value.find(m => m.id === id);
        if (msg) {
            Object.assign(msg, patch);
        }
    }

    function newSession(): void {
        messages.value = [];
        threadId.value = 'web-' + newId();
    }

    return { messages, threadId, addMessage, updateMessage, newSession };
});
