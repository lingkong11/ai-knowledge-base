package com.ai.kb.rag.embed;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 真实向量模型 + pgvector 的 HTTP 入口（独立 URL 前缀 /embed）。
 *
 * <p>与工程内其它前缀隔离：/rag（上午 mock）、/rag-prod（Day4 教学版）、
 * /rag-hybrid（Day5 混合检索）、/embed（本模块）。
 *
 * <p>默认 profile 即加载，无需额外激活。
 */
@RestController
@RequestMapping("/embed")
public class EmbedController {

    private final EmbeddingQueryService service;

    public EmbedController(EmbeddingQueryService service) {
        this.service = service;
    }

    /** 带权限预过滤的检索（生产正确姿势）。 */
    @GetMapping("/search")
    public String search(
            @RequestParam(defaultValue = "一线城市住宿费能报多少？") String q,
            @RequestParam(defaultValue = "t1") String tenantId,
            @RequestParam(defaultValue = "PUBLIC") String docType) {
        var hits = service.search(q, tenantId, docType);
        return "查询：" + q + " | 权限范围：tenant=" + tenantId + ", type=" + docType + "\n"
                + service.formatHits(hits);
    }

    /** 危险对照：无过滤，全部租户/类型都返回，演示越权泄露。 */
    @GetMapping("/search-unsafe")
    public String searchUnsafe(
            @RequestParam(defaultValue = "一线城市住宿费能报多少？") String q) {
        var hits = service.searchUnsafe(q);
        return "【无过滤·危险】所有租户/所有类型都会返回：\n" + service.formatHits(hits);
    }

    /** 教学：打印 Filter 下推后的 SQL 谓词，证明过滤在数据库层、距离计算之前生效。 */
    @GetMapping("/filter-sql")
    public String filterSql(
            @RequestParam(defaultValue = "t1") String tenantId,
            @RequestParam(defaultValue = "PUBLIC") String docType) {
        return service.filterSql(tenantId, docType);
    }

    /** 配置探针：回显当前生效配置（Key 脱敏），确认所有参数都从 yml 来。 */
    @GetMapping("/config")
    public String config() {
        return service.configInfo();
    }
}
