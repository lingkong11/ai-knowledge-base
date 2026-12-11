package com.ai.kb.knowledge.infrastructure;

import com.ai.kb.knowledge.domain.ParsedDocument;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class TikaParserExtraTest {

    @Test
    void parsesParsedDocumentRawText() {
        TikaTextParser parser = new TikaTextParser();
        String text = parser.parse(new ParsedDocument("d1", "kb1", "t1", "a.txt", "纯文本正文内容"));
        assertTrue(text.contains("纯文本正文"));
    }
}
