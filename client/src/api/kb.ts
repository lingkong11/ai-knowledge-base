import { joinApiPath } from './client.ts';

export const DOC_UPLOAD_FIELD = 'file';

export function kbCreateBody(name: string, description = '', chunkSize = 800, chunkOverlap = 80) {
  return { name, description, chunkSize, chunkOverlap };
}

export function kbListPath(): string {
  return joinApiPath('', '/knowledge-bases');
}

export function kbPath(id: string): string {
  return joinApiPath('', `/knowledge-bases/${encodeURIComponent(id)}`);
}

export function docListPath(kbId: string): string {
  return joinApiPath('', `/knowledge-bases/${encodeURIComponent(kbId)}/documents`);
}

export function docUploadPath(kbId: string): string {
  return docListPath(kbId);
}

export function buildDocForm(file: File): FormData {
  const form = new FormData();
  form.append(DOC_UPLOAD_FIELD, file);
  return form;
}

/** KB-AI-017: 构造带 kbIds/topK 的流式 RAG URL；kbIds 为空时不带该参数（= 全部知识库）。 */
export function buildRagStreamUrl(base: string, question: string, kbIds: string[], topK = 5): string {
  const params = new URLSearchParams();
  params.set('question', question);
  if (kbIds.length > 0) {
    params.set('kbIds', kbIds.join(','));
  }
  params.set('topK', String(topK));
  const sep = base.includes('?') ? '&' : '?';
  return base + sep + params.toString();
}

/**
 * KB-AI-017: 非流式 query 请求体。后端 tenantId 只取 principal，请求值仅用于满足 @NotBlank 校验，
 * 故默认占位 'principal'；调用方可显式覆盖（如本地无鉴权调试）。
 */
export function ragQueryBody(question: string, kbIds: string[], topK = 5, tenantId = 'principal') {
  return { tenantId, question, topK, kbIds, docTypes: [] as string[] };
}
