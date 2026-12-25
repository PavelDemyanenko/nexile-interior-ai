package com.designgen.infrastructure.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "design.langgraph4j.checkpoint-saver")
public record CheckpointSaverProperties(
        boolean enabled,
        String host,
        int port,
        String database,
        String username,
        String password,
        boolean dropTables
) {}
