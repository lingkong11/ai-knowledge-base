import type { ChunkDto, DoneDto } from '../api/types';

/** 问答流的可测状态累积：把 chunk/done/error 事件聚合成可渲染的快照。无 DOM 依赖。 */
export interface AnswerSnapshot {
    answer: string;
    provider: string;
    totalTokens: number;
    error: string;
    streaming: boolean;
    stopped: boolean;
    degraded: boolean;
    reason: string | null;
}

export interface AnswerAccumulator {
    onChunk(chunk: ChunkDto): void;
    onDone(done: DoneDto): void;
    onError(message: string): void;
    stop(): void;
    reset(): void;
    snapshot(): AnswerSnapshot;
}

const INITIAL: AnswerSnapshot = {
    answer: '',
    provider: '',
    totalTokens: 0,
    error: '',
    streaming: false,
    stopped: false,
    degraded: false,
    reason: null,
};

/** 降级提示统一在这里生成，避免模板散落原因码拼接；reason 缺失时仍保证用户可见。 */
export function degradeNotice(degraded: boolean | undefined, reason: string | null | undefined): string | null {
    return degraded ? `已降级：${reason || '未知原因'}` : null;
}

export function createAnswerAccumulator(): AnswerAccumulator {
    let state: AnswerSnapshot = { ...INITIAL };

    return {
        onChunk(chunk: ChunkDto): void {
            state = {
                ...state,
                answer: state.answer + chunk.text,
                streaming: !chunk.done,
            };
        },
        onDone(done: DoneDto): void {
            state = {
                ...state,
                provider: done.provider,
                totalTokens: done.totalTokens,
                streaming: false,
                degraded: done.degraded ?? false,
                reason: done.reason ?? null,
            };
        },
        onError(message: string): void {
            state = { ...state, error: message, streaming: false };
        },
        stop(): void {
            state = { ...state, streaming: false, stopped: true };
        },
        reset(): void {
            state = { ...INITIAL };
        },
        snapshot(): AnswerSnapshot {
            return { ...state };
        },
    };
}
