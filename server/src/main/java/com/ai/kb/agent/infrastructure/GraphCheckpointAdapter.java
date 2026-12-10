package com.ai.kb.agent.infrastructure;

import com.ai.kb.agent.domain.AgentCheckpoint;
import com.ai.kb.agent.domain.AgentRunState;
import com.ai.kb.agent.domain.AgentStepRecord;
import com.ai.kb.agent.domain.CheckpointPort;
import com.ai.kb.agent.domain.PendingApproval;
import com.ai.kb.agent.domain.ToolCallKey;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import com.alibaba.cloud.ai.graph.checkpoint.BaseCheckpointSaver;
import com.alibaba.cloud.ai.graph.checkpoint.Checkpoint;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 把领域 checkpoint 映射到 Graph Core 的 BaseCheckpointSaver，领域层不感知 saver 实现。 */
public class GraphCheckpointAdapter implements CheckpointPort {

    private static final String KEY_THREAD_ID = "kb.agent.threadId";
    private static final String KEY_CHECKPOINT_ID = "kb.agent.checkpointId";
    private static final String KEY_NEXT_NODE = "kb.agent.nextNode";
    private static final String KEY_USED_TOKENS = "kb.agent.usedTokens";
    private static final String KEY_SEEN_CALLS = "kb.agent.seenCalls";
    private static final String KEY_STEPS = "kb.agent.steps";
    private static final String KEY_PENDING_APPROVAL = "kb.agent.pendingApproval";
    private static final String SEEN_KEY_SEPARATOR = "|";

    private final BaseCheckpointSaver saver;

    public GraphCheckpointAdapter(BaseCheckpointSaver saver) {
        if (saver == null) {
            throw new IllegalArgumentException("saver 不能为空");
        }
        this.saver = saver;
    }

    @Override
    public void save(AgentCheckpoint checkpoint) {
        if (checkpoint == null || checkpoint.threadId() == null || checkpoint.threadId().isBlank()) {
            throw new IllegalArgumentException("threadId 不能为空");
        }
        Map<String, Object> state = toState(checkpoint);
        Checkpoint graphCheckpoint = Checkpoint.builder()
                .id(checkpoint.checkpointId())
                .state(state)
                .nodeId("agent")
                .nextNodeId(checkpoint.state().nextNode())
                .build();
        try {
            saver.put(config(checkpoint.threadId()), graphCheckpoint);
        } catch (Exception e) {
            throw new IllegalStateException("checkpoint 写入失败: " + checkpoint.threadId(), e);
        }
    }

    @Override
    public Optional<AgentCheckpoint> load(String threadId) {
        requireThreadId(threadId);
        Optional<Checkpoint> found = saver.get(config(threadId));
        return found.map(cp -> fromState(threadId, cp.getState()));
    }

    @Override
    public List<AgentCheckpoint> history(String threadId) {
        requireThreadId(threadId);
        Collection<Checkpoint> checkpoints = saver.list(config(threadId));
        List<AgentCheckpoint> result = new ArrayList<>();
        for (Checkpoint checkpoint : checkpoints) {
            result.add(fromState(threadId, checkpoint.getState()));
        }
        return List.copyOf(result);
    }

    private RunnableConfig config(String threadId) {
        return RunnableConfig.builder().threadId(threadId).build();
    }

    private void requireThreadId(String threadId) {
        if (threadId == null || threadId.isBlank()) {
            throw new IllegalArgumentException("threadId 不能为空");
        }
    }

    private Map<String, Object> toState(AgentCheckpoint checkpoint) {
        AgentRunState state = checkpoint.state();
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put(KEY_THREAD_ID, checkpoint.threadId());
        raw.put(KEY_CHECKPOINT_ID, checkpoint.checkpointId());
        raw.put(KEY_NEXT_NODE, state.nextNode());
        raw.put(KEY_USED_TOKENS, state.usedTokens());

        Map<String, Integer> seen = new LinkedHashMap<>();
        state.seenCalls().forEach((key, count) ->
                seen.put(key.toolName() + SEEN_KEY_SEPARATOR + key.argsHash(), count));
        raw.put(KEY_SEEN_CALLS, seen);

        List<Map<String, Object>> steps = new ArrayList<>();
        for (AgentStepRecord step : state.steps()) {
            Map<String, Object> stepMap = new LinkedHashMap<>();
            stepMap.put("seq", step.seq());
            stepMap.put("node", step.node());
            stepMap.put("toolName", step.toolName());
            stepMap.put("argsHash", step.argsHash());
            stepMap.put("result", step.result());
            stepMap.put("reason", step.reason());
            steps.add(stepMap);
        }
        raw.put(KEY_STEPS, steps);

        state.pending().ifPresent(pending -> {
            Map<String, Object> pendingMap = new LinkedHashMap<>();
            pendingMap.put("threadId", pending.threadId());
            pendingMap.put("toolName", pending.toolName());
            pendingMap.put("argsJson", pending.argsJson());
            raw.put(KEY_PENDING_APPROVAL, pendingMap);
        });
        return raw;
    }

    private AgentCheckpoint fromState(String threadId, Map<String, Object> rawState) {
        Map<String, Object> raw = rawState == null ? Map.of() : rawState;
        String checkpointId = asString(raw.get(KEY_CHECKPOINT_ID));
        String nextNode = asString(raw.get(KEY_NEXT_NODE));
        long usedTokens = asLong(raw.get(KEY_USED_TOKENS));
        Map<ToolCallKey, Integer> seen = new HashMap<>();
        Object rawSeen = raw.get(KEY_SEEN_CALLS);
        if (rawSeen instanceof Map<?, ?> seenMap) {
            seenMap.forEach((key, value) -> {
                String text = String.valueOf(key);
                int separator = text.indexOf(SEEN_KEY_SEPARATOR);
                if (separator > 0) {
                    seen.put(new ToolCallKey(text.substring(0, separator), text.substring(separator + 1)),
                            asInt(value));
                }
            });
        }

        List<AgentStepRecord> steps = new ArrayList<>();
        Object rawSteps = raw.get(KEY_STEPS);
        if (rawSteps instanceof List<?> stepList) {
            for (Object item : stepList) {
                if (item instanceof Map<?, ?> stepMap) {
                    steps.add(new AgentStepRecord(
                            asInt(stepMap.get("seq")),
                            asString(stepMap.get("node")),
                            asString(stepMap.get("toolName")),
                            asString(stepMap.get("argsHash")),
                            asString(stepMap.get("result")),
                            asString(stepMap.get("reason"))));
                }
            }
        }
        PendingApproval pending = null;
        Object rawPending = raw.get(KEY_PENDING_APPROVAL);
        if (rawPending instanceof Map<?, ?> pendingMap) {
            String pendingTool = asString(pendingMap.get("toolName"));
            String pendingThread = asString(pendingMap.get("threadId"));
            if (!pendingTool.isBlank()) {
                pending = new PendingApproval(
                        pendingThread.isBlank() ? threadId : pendingThread,
                        pendingTool,
                        asString(pendingMap.get("argsJson")));
            }
        }
        return new AgentCheckpoint(threadId, checkpointId, new AgentRunState(
                steps, usedTokens, seen, nextNode == null ? "agent" : nextNode, pending));
    }

    private String asString(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private long asLong(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }

    private int asInt(Object value) {
        return value instanceof Number number ? number.intValue() : 0;
    }
}
