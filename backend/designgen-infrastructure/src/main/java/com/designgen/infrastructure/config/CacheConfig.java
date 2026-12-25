package com.designgen.infrastructure.config;

import java.time.Duration;

import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectMapper.DefaultTyping;

import lombok.RequiredArgsConstructor;

@Configuration
@RequiredArgsConstructor
public class CacheConfig {

  private final ObjectMapper objectMapper;

  @Bean
  @Primary
  public CacheManager cacheManager(RedisConnectionFactory redisConnectionFactory) {
    ObjectMapper cacheMapper = objectMapper.copy();
    cacheMapper.activateDefaultTyping(
        cacheMapper.getPolymorphicTypeValidator(),
        DefaultTyping.NON_FINAL,
        JsonTypeInfo.As.PROPERTY);

    GenericJackson2JsonRedisSerializer serializer =
        new GenericJackson2JsonRedisSerializer(cacheMapper);

    RedisCacheConfiguration cacheConfig =
        RedisCacheConfiguration.defaultCacheConfig()
            .entryTtl(Duration.ofHours(24))
            .serializeKeysWith(
                RedisSerializationContext.SerializationPair.fromSerializer(
                    new StringRedisSerializer()))
            .serializeValuesWith(
                RedisSerializationContext.SerializationPair.fromSerializer(serializer))
            .disableCachingNullValues();

    return RedisCacheManager.builder(
            RedisCacheWriter.create(redisConnectionFactory, config -> config.immediateWrites(true)))
        .cacheDefaults(cacheConfig)
        .withCacheConfiguration("presets", cacheConfig.entryTtl(Duration.ofHours(24)))
        .withCacheConfiguration("products", cacheConfig.entryTtl(Duration.ofHours(12)))
        .withCacheConfiguration("tasks", cacheConfig.entryTtl(Duration.ofMinutes(30)))
        .build();
  }
}
