package com.ai.kb.shared.infrastructure;

import com.ai.kb.shared.domain.CallLog;
import com.ai.kb.shared.domain.CallNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JdbcCallLogStoreTest {

    private final JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(
            "jdbc:h2:mem:kb_call_log;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", ""));

    @BeforeEach
    void setUp() {
        jdbc.execute("CREATE TABLE IF NOT EXISTS api_call_log ("
                + "trace_id TEXT NOT NULL, tenant_id TEXT NOT NULL, user_id TEXT, "
                + "node TEXT NOT NULL, method TEXT, path TEXT, duration_ms BIGINT NOT NULL, "
                + "success BOOLEAN NOT NULL, error_code TEXT, "
                + "created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP)");
        jdbc.execute("DELETE FROM api_call_log");
    }

    @Test
    void appendAndQueryByTraceId() {
        JdbcCallLogStore store = new JdbcCallLogStore(jdbc);
        Instant t1 = Instant.parse("2026-12-10T10:00:00Z");
        Instant t2 = Instant.parse("2026-12-10T10:00:01Z");
        store.append(new CallLog("trace-1", "t1", "admin", CallNode.HTTP, "GET", "/api/health", 1, true, null, t1));
        store.append(new CallLog("trace-1", "t1", "admin", CallNode.LLM, "POST", "/api/chat", 2, true, null, t2));

        List<CallLog> found = store.findByTraceId("trace-1", "t1");
        assertEquals(2, found.size());
        assertEquals(CallNode.HTTP, found.get(0).node());
        assertEquals(CallNode.LLM, found.get(1).node());
    }

    @Test
    void tenantIsolation() {
        JdbcCallLogStore store = new JdbcCallLogStore(jdbc);
        store.append(new CallLog("trace-1", "t1", "admin", CallNode.HTTP, "GET", "/a", 1, true, null, Instant.now()));
        store.append(new CallLog("trace-1", "t2", "member", CallNode.HTTP, "GET", "/a", 1, true, null, Instant.now()));

        assertEquals(1, store.findByTraceId("trace-1", "t1").size());
        assertEquals(1, store.findByTraceId("trace-1", "t2").size());
        assertTrue(store.findByTraceId("trace-1", "t3").isEmpty());
    }

    @Test
    void failureMetadataPersisted() {
        JdbcCallLogStore store = new JdbcCallLogStore(jdbc);
        store.append(new CallLog("trace-1", "t1", null, CallNode.TOOL, "POST", "/api/agent/call",
                3, false, "IllegalArgumentException", Instant.now()));

        CallLog log = store.findByTraceId("trace-1", "t1").get(0);
        assertFalse(log.success());
        assertEquals("IllegalArgumentException", log.errorCode());
        assertNull(log.userId());
    }
}
