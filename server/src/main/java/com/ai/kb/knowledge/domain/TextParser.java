package com.ai.kb.knowledge.domain;

/**
 * 原文解析端口：把字节/文件转成纯文本，解析失败由调用方按单文档兜底。
 */
@FunctionalInterface
public interface TextParser {

    String parse(ParsedDocument document);
}
