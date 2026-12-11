package com.ai.kb.knowledge.domain;

@FunctionalInterface
public interface BinaryTextParser {
    String parse(byte[] bytes);
}
