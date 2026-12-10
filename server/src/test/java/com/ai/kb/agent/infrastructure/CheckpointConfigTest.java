package com.ai.kb.agent.infrastructure;

import com.ai.kb.agent.domain.CheckpointPort;
import com.alibaba.cloud.ai.graph.checkpoint.BaseCheckpointSaver;
import com.alibaba.cloud.ai.graph.checkpoint.savers.MemorySaver;
import com.alibaba.cloud.ai.graph.checkpoint.savers.postgresql.CreateOption;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;

class CheckpointConfigTest {

    @Test
    void postgresSettingsNeverDropTables() {
        CheckpointConfig.PostgresSaverSettings settings = CheckpointConfig.postgresSettings(true);

        assertTrue(settings.createTables());
        assertEquals(CreateOption.CREATE_IF_NOT_EXISTS, settings.createOption());
        assertFalse(settings.dropTablesFirst());
    }

    @Test
    void disabledTableCreationUsesCreateNone() {
        CheckpointConfig.PostgresSaverSettings settings = CheckpointConfig.postgresSettings(false);

        assertFalse(settings.createTables());
        assertEquals(CreateOption.CREATE_NONE, settings.createOption());
    }

    @Test
    void memoryProviderWiresSaverAndPort() {
        new ApplicationContextRunner()
                .withUserConfiguration(CheckpointConfig.class)
                .withPropertyValues("agent.checkpoint.provider=memory")
                .run(context -> {
                    assertInstanceOf(MemorySaver.class, context.getBean(BaseCheckpointSaver.class));
                    assertInstanceOf(GraphCheckpointAdapter.class, context.getBean(CheckpointPort.class));
                });
    }
}
