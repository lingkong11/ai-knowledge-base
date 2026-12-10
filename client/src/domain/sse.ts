/** SSE 帧解析：把流式缓冲拆成完整事件，残帧留待下次拼接。无 DOM 依赖，便于 node 单测。 */
export interface ParsedEvent {
  event: string;
  data: string;
}

export interface SseParseResult {
  events: ParsedEvent[];
  rest: string;
}

function parseFrame(frame: string): ParsedEvent | null {
  let event = 'message';
  const dataLines: string[] = [];
  for (const raw of frame.split('\n')) {
    const line = raw.replace(/\r$/, '');
    if (!line || line.startsWith(':')) {
      continue;
    }
    if (line.startsWith('event:')) {
      const name = line.slice(6).trim();
      if (name) {
        event = name;
      }
    } else if (line.startsWith('data:')) {
      dataLines.push(line.slice(5).replace(/^ /, ''));
    }
  }
  if (dataLines.length === 0 && event === 'message') {
    return null;
  }
  return { event, data: dataLines.join('\n') };
}

/**
 * 解析一段 SSE 缓冲。以空行（\n\n，兼容 \r\n\r\n）为帧边界；
 * 末尾未构成空行的部分作为 rest 返回，调用方下次拼上新数据再解析。
 */
export function parseSseChunk(buffer: string): SseParseResult {
  const normalized = buffer.replace(/\r\n/g, '\n');
  const parts = normalized.split('\n\n');
  const rest = parts.pop() ?? '';
  const events: ParsedEvent[] = [];
  for (const part of parts) {
    if (!part.trim()) {
      continue;
    }
    const parsed = parseFrame(part);
    if (parsed) {
      events.push(parsed);
    }
  }
  return { events, rest };
}
