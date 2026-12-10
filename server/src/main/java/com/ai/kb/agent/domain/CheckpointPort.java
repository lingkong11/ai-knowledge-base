package com.ai.kb.agent.domain;

import java.util.List;
import java.util.Optional;

/** checkpoint 持久化端口；实现由 Graph Core saver 适配器承担。 */
public interface CheckpointPort {

    void save(AgentCheckpoint checkpoint);

    Optional<AgentCheckpoint> load(String threadId);

    List<AgentCheckpoint> history(String threadId);
}
