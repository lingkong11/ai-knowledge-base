package com.ai.kb.service;

import com.ai.kb.entity.KnowledgeBase;
import com.ai.kb.repository.KnowledgeBaseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.UUID;

/**
 * 知识库服务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeBaseService {
    
    private final KnowledgeBaseRepository knowledgeBaseRepository;
    
    /**
     * 创建知识库
     */
    @Transactional
    public KnowledgeBase create(KnowledgeBase kb) {
        log.info("[时间戳:{}] [阶段:Service] [任务:创建知识库] [动作:save] - 名称:{}", 
            System.currentTimeMillis(), kb.getName());
        return knowledgeBaseRepository.save(kb);
    }
    
    /**
     * 获取所有知识库
     */
    public List<KnowledgeBase> findAll() {
        return knowledgeBaseRepository.findAll();
    }
    
    /**
     * 获取活跃知识库
     */
    public List<KnowledgeBase> findActive() {
        return knowledgeBaseRepository.findByStatus("ACTIVE");
    }
    
    /**
     * 根据ID获取知识库
     */
    public KnowledgeBase findById(UUID id) {
        return knowledgeBaseRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("知识库不存在: " + id));
    }
    
    /**
     * 更新知识库
     */
    @Transactional
    public KnowledgeBase update(UUID id, KnowledgeBase kb) {
        KnowledgeBase existing = findById(id);
        existing.setName(kb.getName());
        existing.setDescription(kb.getDescription());
        existing.setEmbeddingModel(kb.getEmbeddingModel());
        existing.setChunkSize(kb.getChunkSize());
        existing.setChunkOverlap(kb.getChunkOverlap());
        existing.setStatus(kb.getStatus());
        log.info("[时间戳:{}] [阶段:Service] [任务:更新知识库] [动作:update] - ID:{}", 
            System.currentTimeMillis(), id);
        return knowledgeBaseRepository.save(existing);
    }
    
    /**
     * 删除知识库
     */
    @Transactional
    public void delete(UUID id) {
        log.info("[时间戳:{}] [阶段:Service] [任务:删除知识库] [动作:delete] - ID:{}", 
            System.currentTimeMillis(), id);
        knowledgeBaseRepository.deleteById(id);
    }
    
    /**
     * 更新文档统计
     */
    @Transactional
    public void updateDocumentStats(UUID id, int docCount, int chunkCount) {
        KnowledgeBase kb = findById(id);
        kb.setDocumentCount(docCount);
        kb.setChunkCount(chunkCount);
        knowledgeBaseRepository.save(kb);
    }
}
