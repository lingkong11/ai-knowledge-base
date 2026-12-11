package com.ai.kb.knowledge.infrastructure;

import com.ai.kb.knowledge.domain.BinaryTextParser;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertTrue;

class TikaTextParserByteTest {

    private final BinaryTextParser parser = new TikaTextParser();

    @Test
    void parsesPlainTextBytes() {
        String text = parser.parse("差旅报销标准：一线城市 500 元".getBytes(StandardCharsets.UTF_8));
        assertTrue(text.contains("差旅报销标准"));
    }
}
