package com.ai.kb.knowledge.infrastructure;

import com.ai.kb.knowledge.domain.BinaryTextParser;
import com.ai.kb.knowledge.domain.TextParser;
import com.ai.kb.knowledge.domain.ParsedDocument;
import org.apache.tika.Tika;
import org.apache.tika.exception.TikaException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 解析异常统一转成 IllegalStateException，由 IngestUseCase 按单文档兜底，不中断批次。
 */
public class TikaTextParser implements TextParser, BinaryTextParser {

    private final Tika tika = new Tika();

    @Override
    public String parse(ParsedDocument document) {
        try (ByteArrayInputStream input = new ByteArrayInputStream(document.rawText().getBytes(StandardCharsets.UTF_8))) {
            return tika.parseToString(input);
        } catch (IOException | TikaException e) {
            throw new IllegalStateException("文档解析失败: " + document.fileName(), e);
        }
    }

    @Override
    public String parse(byte[] bytes) {
        try (ByteArrayInputStream input = new ByteArrayInputStream(bytes)) {
            return tika.parseToString(input);
        } catch (IOException | TikaException e) {
            throw new IllegalStateException("文档解析失败", e);
        }
    }
}
