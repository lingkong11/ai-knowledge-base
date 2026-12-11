package com.ai.kb.shared.infrastructure;

import com.ai.kb.shared.domain.TokenUsageLog;
import com.ai.kb.shared.domain.TokenUsageStore;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

/**
 * token_usage_log 的 JDBC 适配器。按 (tenant_id, trace_id) 幂等落库。
 */
public class JdbcTokenUsageStore implements TokenUsageStore {

    private static final String INSERT = "INSERT INTO token_usage_log "
            + "(trace_id, tenant_id, user_id, prompt_tokens, completion_tokens, total_tokens, "
            + "degraded, reason, created_at) SELECT ?, ?, ?, ?, ?, ?, ?, ?, ? "
            + "WHERE NOT EXISTS (SELECT 1 FROM token_usage_log WHERE tenant_id = ? AND trace_id = ?)";
    private static final String SELECT = "SELECT trace_id, tenant_id, user_id, prompt_tokens, "
            + "completion_tokens, total_tokens, degraded, reason, created_at FROM token_usage_log "
            + "WHERE trace_id = ? AND tenant_id = ? ORDER BY created_at ASC";

    private final JdbcTemplate jdbc;
    private final RowMapper<TokenUsageLog> mapper = (rs, rowNum) -> new TokenUsageLog(
            rs.getString("trace_id"),
            rs.getString("tenant_id"),
            rs.getString("user_id"),
            rs.getInt("prompt_tokens"),
            rs.getInt("completion_tokens"),
            rs.getInt("total_tokens"),
            rs.getBoolean("degraded"),
            rs.getString("reason"),
            toInstant(rs.getTimestamp("created_at")));

    public JdbcTokenUsageStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void append(TokenUsageLog log) {
        try {
            jdbc.update(INSERT,
                    log.traceId(), log.tenantId(), log.userId(),
                    log.promptTokens(), log.completionTokens(), log.totalTokens(),
                    log.degraded(), log.reason(), Timestamp.from(log.createdAt()),
                    log.tenantId(), log.traceId());
        } catch (DuplicateKeyException ignored) {
            // 并发重复 flush：唯一索引已保证幂等。
        }
    }

    @Override
    public List<TokenUsageLog> findByTraceId(String traceId, String tenantId) {
        return jdbc.query(SELECT, mapper, traceId, tenantId);
    }

    private static Instant toInstant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}
