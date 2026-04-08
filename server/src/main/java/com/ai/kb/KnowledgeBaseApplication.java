package com.ai.kb;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * AI知识库系统主入口
 *
 * 核心功能：
 * - 文档上传与解析（PDF/Word/Excel/Markdown/TXT）
 * - 文档切片与向量化（内存向量存储 + Cosine检索）
 * - RAG检索增强生成（支持OpenAI/DeepSeek）
 * - 智能问答对话（多轮会话）
 * - JWT用户认证 + RBAC权限管理
 *
 * @author 马可行
 * @version 2.0.0
 */
@SpringBootApplication
@EnableAsync
public class KnowledgeBaseApplication {

    public static void main(String[] args) {
        SpringApplication.run(KnowledgeBaseApplication.class, args);
    }
}
