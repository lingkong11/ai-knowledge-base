package com.ai.kb.agent.infrastructure;

import com.ai.kb.agent.domain.CheckpointPort;
import com.alibaba.cloud.ai.graph.checkpoint.BaseCheckpointSaver;
import com.alibaba.cloud.ai.graph.checkpoint.savers.MemorySaver;
import com.alibaba.cloud.ai.graph.checkpoint.savers.postgresql.CreateOption;
import com.alibaba.cloud.ai.graph.checkpoint.savers.postgresql.PostgresSaver;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

@Configuration
public class CheckpointConfig {

    public record PostgresSaverSettings(boolean createTables, CreateOption createOption,
                                        boolean dropTablesFirst) {
    }

    public static PostgresSaverSettings postgresSettings(boolean createTables) {
        return new PostgresSaverSettings(
                createTables,
                createTables ? CreateOption.CREATE_IF_NOT_EXISTS : CreateOption.CREATE_NONE,
                false);
    }

    @Bean
    @ConditionalOnProperty(name = "agent.checkpoint.provider", havingValue = "postgres", matchIfMissing = true)
    public BaseCheckpointSaver postgresSaver(DataSource dataSource,
                                             @Value("${agent.checkpoint.create-tables:true}") boolean createTables) {
        PostgresSaverSettings settings = postgresSettings(createTables);
        return PostgresSaver.builder()
                .datasource(dataSource)
                .createTables(settings.createTables())
                .createOption(settings.createOption())
                .dropTablesFirst(settings.dropTablesFirst())
                .build();
    }

    @Bean
    @ConditionalOnProperty(name = "agent.checkpoint.provider", havingValue = "memory")
    public BaseCheckpointSaver memorySaver() {
        return MemorySaver.builder().build();
    }

    @Bean
    public CheckpointPort checkpointPort(BaseCheckpointSaver saver) {
        return new GraphCheckpointAdapter(saver);
    }
}
