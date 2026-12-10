package com.ai.kb.shared.infrastructure;

import com.ai.kb.shared.domain.CallLog;
import com.ai.kb.shared.domain.CallLogStore;
import com.ai.kb.shared.domain.CallNode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

/**
 * JDBC 调用日志适配器。只落元数据，异常由 CallLogger 吞掉。
 */
public class JdbcCallLogStore implements CallLogStore {

    private static final String INSERT = "INSERT INTO api_call_log "
            + "(trace_id, tenant_id, user_id, node, method, path, duration_ms, success, error_code, created_at) "
            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String SELECT = "SELECT trace_id, tenant_id, user_id, node, method, path, "
            + "duration_ms, success, error_code, created_at FROM api_call_log "
            + "WHERE trace_id = ? AND tenant_id = ? ORDER BY created_at ASC";

    private final JdbcTemplate jdbc;
    private final RowMapper<CallLog> mapper = (rs, rowNum) -> new CallLog(
            rs.getString("trace_id"),
            rs.getString("tenant_id"),
            rs.getString("user_id"),
            CallNode.valueOf(rs.getString("node")),
            rs.getString("method"),
            rs.getString("path"),
            rs.getLong("duration_ms"),
            rs.getBoolean("success"),
            rs.getString("error_code"),
            toInstant(rs.getTimestamp("created_at")));

    public JdbcCallLogStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void append(CallLog log) {
        jdbc.update(INSERT,
                log.traceId(), log.tenantId(), log.userId(), log.node().name(),
                log.method(), log.path(), log.durationMs(), log.success(), log.errorCode(),
                Timestamp.from(log.createdAt()));
    }

    @Override
    public List<CallLog> findByTraceId(String traceId, String tenantId) {
        return jdbc.query(SELECT, mapper, traceId, tenantId);
    }

    private static Instant toInstant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}
