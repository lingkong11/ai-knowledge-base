package com.ai.kb.retrieval.infrastructure;

import com.ai.kb.knowledge.domain.EmbedPort;
import com.ai.kb.retrieval.application.HybridRetrievalUseCase;
import com.ai.kb.retrieval.application.RetrievalUseCase;
import com.ai.kb.retrieval.domain.CandidateChunk;
import com.ai.kb.retrieval.domain.FilterSpec;
import com.ai.kb.retrieval.domain.RrfFusion;
import com.ai.kb.retrieval.domain.SqlAndParams;
import com.ai.kb.shared.application.CallLogger;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Array;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * 检索装配：SQL 构建 + JDBC 查询组合成候选查询函数，供用例下推过滤条件。
 */
@Configuration
public class RetrievalConfig {

    @Bean
    public PgVectorSqlBuilder pgVectorSqlBuilder() {
        return new PgVectorSqlBuilder();
    }

    @Bean
    public Bm25SqlBuilder bm25SqlBuilder() {
        return new Bm25SqlBuilder();
    }

    @Bean
    public PermissionPreFilter permissionPreFilter() {
        return new PermissionPreFilter();
    }

    @Bean
    public RrfFusion rrfFusion() {
        return new RrfFusion();
    }

    @Bean
    public RetrievalUseCase retrievalUseCase(JdbcTemplate jdbc, PgVectorSqlBuilder sqlBuilder,
                                              PermissionPreFilter preFilter) {
        return new RetrievalUseCase((spec, vector) -> execute(jdbc, sqlBuilder.build(spec, vector)), preFilter);
    }

    @Bean
    public HybridRetrievalUseCase hybridRetrievalUseCase(JdbcTemplate jdbc, Bm25SqlBuilder bm25Builder,
                                                          PgVectorSqlBuilder vectorBuilder, EmbedPort embedPort,
                                                          PermissionPreFilter preFilter, RrfFusion fusion,
                                                          CallLogger callLogger) {
        return new HybridRetrievalUseCase(
                (spec, question) -> execute(jdbc, bm25Builder.build(spec, question)),
                (spec, vector) -> execute(jdbc, vectorBuilder.build(spec, vector)),
                embedPort, preFilter, fusion, 60, callLogger);
    }

    static List<CandidateChunk> execute(JdbcTemplate jdbc, SqlAndParams built) {
        return jdbc.execute((Connection connection) -> {
            try (PreparedStatement statement = connection.prepareStatement(built.sql())) {
                List<Object> params = built.params();
                for (int i = 0; i < params.size(); i++) {
                    Object value = params.get(i);
                    if (value instanceof List<?> list) {
                        Array array = connection.createArrayOf("text", list.toArray());
                        statement.setArray(i + 1, array);
                    } else {
                        statement.setObject(i + 1, value);
                    }
                }
                List<CandidateChunk> candidates = new ArrayList<>();
                try (ResultSet rs = statement.executeQuery()) {
                    while (rs.next()) {
                        candidates.add(mapCandidate(rs));
                    }
                }
                return candidates;
            }
        });
    }

    private static CandidateChunk mapCandidate(ResultSet rs) throws SQLException {
        return new CandidateChunk(rs.getString("id"), rs.getString("doc_id"), rs.getString("tenant_id"),
                rs.getString("kb_id"), rs.getString("doc_type"), rs.getString("content"), rs.getDouble("score"));
    }
}
