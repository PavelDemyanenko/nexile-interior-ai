package com.designgen.application.config;

import org.bsc.langgraph4j.checkpoint.BaseCheckpointSaver;
import org.bsc.langgraph4j.checkpoint.MemorySaver;
import org.bsc.langgraph4j.checkpoint.PostgresSaver;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.designgen.application.serializer.GraphStateSerializer;
import com.designgen.infrastructure.config.properties.CheckpointSaverProperties;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Configuration
@RequiredArgsConstructor
@EnableConfigurationProperties(CheckpointSaverProperties.class)
@ConditionalOnProperty(name = "design.langgraph4j.checkpoint-saver.enabled", havingValue = "true")
public class CheckpointSaverConfiguration {

    private final CheckpointSaverProperties properties;

    @Bean
    @Qualifier("design-checkpoint")
    public BaseCheckpointSaver designCheckpointSaver(GraphStateSerializer stateSerializer) {
        try {
            log.info("Building PostgresSaver: host={}, database={}", properties.host(), properties.database());
            return PostgresSaver.builder()
                    .host(properties.host())
                    .port(properties.port())
                    .user(properties.username())
                    .password(properties.password())
                    .database(properties.database())
                    .stateSerializer(stateSerializer)
                    .dropTablesFirst(properties.dropTables())
                    .build();
        } catch (Exception e) {
            log.error("Error building PostgresSaver, falling back to MemorySaver", e);
            return new MemorySaver();
        }
    }
}
