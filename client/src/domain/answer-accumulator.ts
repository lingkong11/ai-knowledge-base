import type { ChunkDto, DoneDto } from '../api/types';

/** 问答流的可测状态累积：把 chunk/done/error 事件聚合成可渲染的快照。无 DOM 依赖。 */
export interface AnswerSnapshot {
    answer: string;
    provider: string;
    totalTokens: number;
    error: string;
    streaming: boolean;
    stopped: boolean;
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
};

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
