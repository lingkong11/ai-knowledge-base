package com.ai.kb.agent.infrastructure;

import com.ai.kb.agent.domain.AgentCheckpoint;
import com.ai.kb.agent.domain.AgentRunState;
import com.ai.kb.agent.domain.AgentStepRecord;
import com.ai.kb.agent.domain.CheckpointPort;
import com.ai.kb.agent.domain.ToolCallKey;
import com.alibaba.cloud.ai.graph.checkpoint.savers.MemorySaver;
import com.alibaba.cloud.ai.graph.checkpoint.savers.h2.CreateOption;
import com.alibaba.cloud.ai.graph.checkpoint.savers.h2.H2Saver;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GraphCheckpointAdapterTest {

    @Test
    void memorySaverRoundTripKeepsState() {
        CheckpointPort port = new GraphCheckpointAdapter(MemorySaver.builder().build());
        AgentCheckpoint checkpoint = sample("thread-1", "cp-1");

        port.save(checkpoint);

        assertEquals(checkpoint, port.load("thread-1").orElseThrow());
    }

    @Test
    void h2SaverSurvivesNewAdapterInstance() {
        String url = "jdbc:h2:mem:kb_checkpoint_" + System.nanoTime() + ";DB_CLOSE_DELAY=-1";
        H2Saver saver = H2Saver.builder().jdbcUrl(url).createOption(CreateOption.CREATE_IF_NOT_EXISTS).build();
        new GraphCheckpointAdapter(saver).save(sample("thread-2", "cp-2"));

        CheckpointPort restarted = new GraphCheckpointAdapter(
                H2Saver.builder().jdbcUrl(url).createOption(CreateOption.CREATE_IF_NOT_EXISTS).build());

        assertEquals(sample("thread-2", "cp-2"), restarted.load("thread-2").orElseThrow());
    }

    @Test
    void historyKeepsEveryCheckpointForThread() {
        CheckpointPort port = new GraphCheckpointAdapter(MemorySaver.builder().build());
        port.save(sample("thread-3", "cp-a"));
        port.save(sample("thread-3", "cp-b"));

        List<AgentCheckpoint> history = port.history("thread-3");

        assertEquals(2, history.size());
        assertTrue(history.stream().anyMatch(cp -> cp.checkpointId().equals("cp-a")));
        assertTrue(history.stream().anyMatch(cp -> cp.checkpointId().equals("cp-b")));
        assertNotEquals(history.get(0).checkpointId(), history.get(1).checkpointId());
    }

    @Test
    void missingThreadReturnsEmptyHistory() {
        CheckpointPort port = new GraphCheckpointAdapter(MemorySaver.builder().build());
        assertTrue(port.load("missing").isEmpty());
        assertTrue(port.history("missing").isEmpty());
    }

    static AgentCheckpoint sample(String threadId, String checkpointId) {
        ToolCallKey key = ToolCallKey.of("kb_search", "{\"query\":\"差旅\"}");
        return new AgentCheckpoint(threadId, checkpointId, new AgentRunState(
                List.of(new AgentStepRecord(1, "agent", "kb_search", key.argsHash(), "hit", "NONE")),
                42L,
                Map.of(key, 1),
                "agent"));
    }
}
