package com.ai.kb.service;

import com.ai.kb.entity.ChatStatistics;
import com.ai.kb.entity.Document;
import com.ai.kb.entity.KnowledgeBase;
import com.ai.kb.repository.ChatStatisticsRepository;
import com.ai.kb.repository.DocumentRepository;
import com.ai.kb.repository.KnowledgeBaseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 智能推荐服务
 *
 * 基于用户行为数据提供个性化推荐：
 * 1. 热门文档推荐 - 基于问答引用频率
 * 2. 相关文档推荐 - 基于内容相似度
 * 3. 个性化推荐 - 基于用户历史行为
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RecommendationService {

    private final ChatStatisticsRepository statisticsRepository;
    private final DocumentRepository documentRepository;
    private final KnowledgeBaseRepository knowledgeBaseRepository;
    private final EmbeddingService embeddingService;

    /**
     * 获取知识库的热门文档推荐
     *
     * @param knowledgeBaseId 知识库ID
     * @param limit 推荐数量
     * @return 热门文档列表
     */
    public List<Map<String, Object>> getHotDocuments(UUID knowledgeBaseId, int limit) {
        log.info("[Recommendation] 获取热门文档 - kb:{}, limit:{}", knowledgeBaseId, limit);

        // 获取该知识库下被引用最多的文档
        List<Object[]> hotDocs = statisticsRepository.findHotDocuments(knowledgeBaseId, limit);

        // 补充文档详情
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object[] row : hotDocs) {
            String docId = (String) row[0];
            Long quoteCount = ((Number) row[1]).longValue();

            documentRepository.findById(UUID.fromString(docId)).ifPresent(doc -> {
                Map<String, Object> item = new HashMap<>();
                item.put("id", doc.getId());
                item.put("fileName", doc.getFileName());
                item.put("fileType", doc.getFileType());
                item.put("quoteCount", quoteCount);
                item.put("reason", "被引用 " + quoteCount + " 次");
                result.add(item);
            });
        }

        return result;
    }

    /**
     * 获取相关文档推荐（基于内容相似度）
     *
     * @param documentId 参考文档ID
     * @param limit 推荐数量
     * @return 相关文档列表
     */
    public List<Map<String, Object>> getRelatedDocuments(UUID documentId, int limit) {
        log.info("[Recommendation] 获取相关文档 - doc:{}, limit:{}", documentId, limit);

        Document doc = documentRepository.findById(documentId)
            .orElseThrow(() -> new RuntimeException("文档不存在: " + documentId));

        // 使用文档标题进行向量搜索，找到相似文档
        List<Map<String, Object>> similarDocs = embeddingService.search(
            doc.getKnowledgeBaseId(), doc.getFileName(), limit + 1);

        // 过滤掉自己，并补充详情
        return similarDocs.stream()
            .filter(d -> !documentId.equals(d.get("documentId")))
            .limit(limit)
            .map(d -> {
                Map<String, Object> item = new HashMap<>();
                item.put("id", d.get("documentId"));
                item.put("fileName", d.get("fileName"));
                item.put("fileType", d.get("fileType"));
                item.put("similarity", d.get("score"));
                item.put("reason", "内容相似度 " + String.format("%.1f%%", (Double) d.get("score") * 100));
                return item;
            })
            .collect(Collectors.toList());
    }

    /**
     * 获取个性化推荐（基于用户历史）
     *
     * @param userId 用户ID
     * @param limit 推荐数量
     * @return 个性化推荐列表
     */
    public List<Map<String, Object>> getPersonalizedRecommendations(UUID userId, int limit) {
        log.info("[Recommendation] 获取个性化推荐 - user:{}, limit:{}", userId, limit);

        // 获取用户常访问的知识库
        List<UUID> frequentKbs = statisticsRepository.findFrequentKnowledgeBases(userId, 5);

        if (frequentKbs.isEmpty()) {
            // 新用户，返回全局热门
            return getGlobalHotDocuments(limit);
        }

        // 从这些知识库中获取热门文档
        Set<Map<String, Object>> recommendations = new LinkedHashSet<>();
        for (UUID kbId : frequentKbs) {
            List<Map<String, Object>> hotDocs = getHotDocuments(kbId, limit / frequentKbs.size() + 1);
            recommendations.addAll(hotDocs);
            if (recommendations.size() >= limit) break;
        }

        return new ArrayList<>(recommendations).subList(0, Math.min(limit, recommendations.size()));
    }

    /**
     * 获取全局热门文档
     *
     * @param limit 推荐数量
     * @return 全局热门文档列表
     */
    public List<Map<String, Object>> getGlobalHotDocuments(int limit) {
        log.info("[Recommendation] 获取全局热门文档 - limit:{}", limit);

        List<Object[]> hotDocs = statisticsRepository.findGlobalHotDocuments(limit);

        List<Map<String, Object>> result = new ArrayList<>();
        for (Object[] row : hotDocs) {
            String docId = (String) row[0];
            Long quoteCount = ((Number) row[1]).longValue();

            documentRepository.findById(UUID.fromString(docId)).ifPresent(doc -> {
                Map<String, Object> item = new HashMap<>();
                item.put("id", doc.getId());
                item.put("fileName", doc.getFileName());
                item.put("fileType", doc.getFileType());
                item.put("knowledgeBaseName", getKnowledgeBaseName(doc.getKnowledgeBaseId()));
                item.put("quoteCount", quoteCount);
                item.put("reason", "全站热门，被引用 " + quoteCount + " 次");
                result.add(item);
            });
        }

        return result;
    }

    /**
     * 搜索推荐（搜索时推荐相关文档）
     *
     * @param knowledgeBaseId 知识库ID
     * @param query 搜索关键词
     * @param limit 推荐数量
     * @return 推荐文档列表
     */
    public List<Map<String, Object>> getSearchRecommendations(UUID knowledgeBaseId, String query, int limit) {
        log.info("[Recommendation] 搜索推荐 - kb:{}, query:{}, limit:{}", knowledgeBaseId, query, limit);

        // 使用向量搜索找到相关文档
        List<Map<String, Object>> results = embeddingService.search(knowledgeBaseId, query, limit);

        return results.stream()
            .map(d -> {
                Map<String, Object> item = new HashMap<>();
                item.put("id", d.get("documentId"));
                item.put("fileName", d.get("fileName"));
                item.put("fileType", d.get("fileType"));
                item.put("similarity", d.get("score"));
                item.put("reason", "与搜索词相关度 " + String.format("%.1f%%", (Double) d.get("score") * 100));
                return item;
            })
            .collect(Collectors.toList());
    }

    /**
     * 获取知识库名称
     */
    private String getKnowledgeBaseName(UUID kbId) {
        return knowledgeBaseRepository.findById(kbId)
            .map(KnowledgeBase::getName)
            .orElse("未知知识库");
    }
}
