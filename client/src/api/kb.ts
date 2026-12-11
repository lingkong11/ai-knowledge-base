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
