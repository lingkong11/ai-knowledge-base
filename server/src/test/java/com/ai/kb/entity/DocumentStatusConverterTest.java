package com.ai.kb.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DocumentStatusConverterTest {

    private final DocumentStatusConverter converter = new DocumentStatusConverter();

    @Test
    void writesEnumNameToDatabase() {
        assertEquals("COMPLETED", converter.convertToDatabaseColumn(DocumentStatus.COMPLETED));
        assertNull(converter.convertToDatabaseColumn(null));
    }

    @Test
    void readsAllCurrentStatuses() {
        assertEquals(DocumentStatus.PENDING, converter.convertToEntityAttribute("PENDING"));
        assertEquals(DocumentStatus.PROCESSING, converter.convertToEntityAttribute("PROCESSING"));
        assertEquals(DocumentStatus.COMPLETED, converter.convertToEntityAttribute("COMPLETED"));
        assertEquals(DocumentStatus.FAILED, converter.convertToEntityAttribute("FAILED"));
    }

    @Test
    void mapsLegacyIndexedAliasToCompleted() {
        assertEquals(DocumentStatus.COMPLETED, converter.convertToEntityAttribute("INDEXED"));
        assertEquals(DocumentStatus.COMPLETED, converter.convertToEntityAttribute(" indexed "));
    }

    @Test
    void fallsBackSafelyForUnknownAndBlank() {
        assertEquals(DocumentStatus.PENDING, converter.convertToEntityAttribute(null));
        assertEquals(DocumentStatus.PENDING, converter.convertToEntityAttribute("  "));
        assertEquals(DocumentStatus.FAILED, converter.convertToEntityAttribute("SOMETHING_ELSE"));
    }
}
