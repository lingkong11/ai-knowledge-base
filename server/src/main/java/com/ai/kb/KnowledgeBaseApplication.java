package com.ai.kb;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * AI知识库系统主入口
 * 
 * 功能特性：
 * - 文档上传与解析（PDF/Word/Excel/Markdown/TXT）
 * - 文档切片与向量化
 * - 向量存储与检索（Milvus）
 * - RAG检索增强生成
 * - 智能问答对话
 * 
 * @author 马可行
 * @version 1.0.0
 */
@SpringBootApplication
@EnableAsync
public class KnowledgeBaseApplication {

    public static void main(String[] args) {
        SpringApplication.run(KnowledgeBaseApplication.class, args);
    }
}
