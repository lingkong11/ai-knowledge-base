/** 后端 DTO 的 TS 镜像；逐字段对应 openspec/changes/KB-AI-009/contract.md，不得猜测字段。 */

export interface UsageDto {
    promptTokens: number;
    completionTokens: number;
    totalTokens: number;
}

export interface ChatReply {
    answer: string;
    provider: string;
    usage: UsageDto;
}

export interface ErrorDto {
    error: string;
}

export interface ChunkDto {
    text: string;
    done: boolean;
}

export interface DoneDto {
    provider: string;
    totalTokens: number;
    degraded?: boolean;
    reason?: string | null;
}

export interface SearchRequest {
    tenantId: string;
    kbIds: string[];
    docTypes: string[];
    topK: number;
    queryVector: string;
}

export interface HitDto {
    chunkId: string;
    docId: string;
    content: string;
    score: number;
    source: string;
}

export interface SearchResponse {
    hits: HitDto[];
}

export type BrakeReason = 'NONE' | 'MAX_STEPS' | 'TOKEN_BUDGET' | 'DUPLICATE_CALL' | 'PAUSED' | 'REJECTED';

export interface ReActCallResult {
    ok: boolean;
    content: string;
    reason: BrakeReason;
}

export interface AgentStepRecord {
    seq: number;
    node: string;
    toolName: string;
    argsHash: string;
    result: string;
    reason: string;
}

export interface PendingApproval {
    threadId: string;
    toolName: string;
    argsJson: string;
}

export interface AgentRunState {
    steps: AgentStepRecord[];
    usedTokens: number;
    seenCalls: Record<string, number>;
    nextNode: string;
    pendingApproval: PendingApproval | null;
}

export interface AgentCheckpoint {
    threadId: string;
    checkpointId: string;
    state: AgentRunState;
}

export interface AgentCallRequest {
    threadId: string;
    tool: string;
    argsJson: string;
}

export interface AgentApproveRequest {
    threadId: string;
    action: 'approve' | 'reject';
}

export type FailureCategory = 'NO_RECALL' | 'FILTERED' | 'RANKED_OUT';

export interface FailureCase {
    question: string;
    category: FailureCategory;
    detail: string;
}

export interface EvalReport {
    datasetVersion: string;
    sampleCount: number;
    hitRate: number;
    failures: FailureCase[];
    note: string;
}

export interface RerankComparison {
    datasetVersion: string;
    sampleCount: number;
    beforeHitRate: number;
    afterHitRate: number;
    improvedCases: number;
    regressedCases: number;
}

export interface LoginResponse {
    token: string;
    tokenType: string;
    expiresIn: number;
    userId: string;
    tenantId: string;
    role: string;
}

export interface KnowledgeBaseDto {
    id: string;
    tenantId: string;
    name: string;
    description: string;
    chunkSize: number;
    chunkOverlap: number;
    status: string;
    createdAt: string;
}

export interface KnowledgeBaseListResponse {
    items: KnowledgeBaseDto[];
}

export interface DocumentDto {
    documentId: string;
    kbId: string;
    fileName: string;
    status: string;
    chunkCount: number;
    error: string;
}

export interface DocumentListResponse {
    items: DocumentDto[];
}

export interface SourceRefDto {
    chunkId: string;
    docId: string;
    content: string;
    score: number;
    source: string;
}

export interface RagAnswerDto {
    answer: string;
    sources: SourceRefDto[];
    promptTokens: number;
    completionTokens: number;
    totalTokens: number;
    degraded?: boolean;
    reason?: string | null;
}
