package com.ai.kb.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/**
 * 文档状态持久化转换。
 *
 * 相比 @Enumerated(EnumType.STRING)，此处额外兼容历史数据中
 * 统计口径使用过的 INDEXED 别名，避免读取旧行时抛 IllegalArgumentException。
 */
@Converter(autoApply = true)
public class DocumentStatusConverter implements AttributeConverter<DocumentStatus, String> {

    @Override
    public String convertToDatabaseColumn(DocumentStatus attribute) {
        return attribute == null ? null : attribute.name();
    }

    @Override
    public DocumentStatus convertToEntityAttribute(String dbData) {
        return DocumentStatus.fromDb(dbData);
    }
}
