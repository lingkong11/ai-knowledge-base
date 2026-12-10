package com.ai.kb.retrieval.interfaces;

import com.ai.kb.identity.application.TenantResolver;
import com.ai.kb.retrieval.application.RetrievalUseCase;
import com.ai.kb.retrieval.domain.FilterSpec;
import com.ai.kb.retrieval.domain.RetrievedChunk;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 检索入口：HTTP 层只做校验与调用，权限过滤在用例与 SQL 中完成。
 */
@RestController
@RequestMapping("/api/search")
public class SearchController {

    private final RetrievalUseCase retrievalUseCase;
    private final TenantResolver tenantResolver;

    public SearchController(RetrievalUseCase retrievalUseCase, TenantResolver tenantResolver) {
        this.retrievalUseCase = retrievalUseCase;
        this.tenantResolver = tenantResolver;
    }

    @PostMapping
    public SearchDtos.SearchResponse search(@Valid @RequestBody SearchDtos.SearchRequest request) {
        FilterSpec spec = new FilterSpec(tenantResolver.currentTenantId(request.tenantId()),
                request.kbIds(), request.docTypes(), request.topK());
        List<RetrievedChunk> chunks = retrievalUseCase.search(spec, request.queryVector());
        List<SearchDtos.HitDto> hits = chunks.stream()
                .map(chunk -> new SearchDtos.HitDto(chunk.chunkId(), chunk.docId(), chunk.content(),
                        chunk.score(), chunk.source()))
                .toList();
        return new SearchDtos.SearchResponse(hits);
    }
}
