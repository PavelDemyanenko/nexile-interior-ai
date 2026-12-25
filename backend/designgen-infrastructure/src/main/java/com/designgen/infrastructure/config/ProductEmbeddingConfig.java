package com.designgen.infrastructure.config;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.google.genai.embedding.GoogleGenAiEmbeddingConnectionDetails;
import org.springframework.ai.google.genai.text.GoogleGenAiTextEmbeddingModel;
import org.springframework.ai.google.genai.text.GoogleGenAiTextEmbeddingOptions;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import com.google.genai.Client;

/**
 * Hybrid RAG product matching (ProductMatchingService/ProductEmbeddingService) - hand-built
 * beans, not the {@code spring-ai-starter-vector-store-pgvector}/
 * {@code spring-ai-starter-model-google-genai-embedding} autoconfiguration, the same reasoning
 * {@link ChatModelConfig} hand-builds {@code GoogleGenAiChatModel} instead of using the chat
 * starter's autoconfigured bean: precise, conditionally-gated bean control.
 *
 * <p>Independent of {@code llm.provider} - this is an orthogonal feature to which {@code
 * AiGateway} generates the design image (see {@link ChatModelConfig}'s own javadoc on that same
 * distinction). Gated instead on its own feature flag, defaulting off until migrations
 * {@code v030}/{@code v031} are confirmed applied (not silently {@code MARK_RAN}-skipped because
 * the {@code vector} extension isn't actually enabled) and a backfill has run - see
 * {@code application-product-embeddings.yml}. The embedding model itself depends on the provider:
 * Google's GenAI client with {@code llm.provider=google-genai}, or OpenRouter's OpenAI-compatible
 * {@code /embeddings} endpoint (same {@code gemini-embedding-001} model) with
 * {@code llm.provider=openrouter} - from Yandex Cloud only the latter is reachable. Inactive under
 * {@code llm.provider=mock} even if the flag is mistakenly left on.
 */
@Configuration
@ConditionalOnProperty(name = "product-matching.embeddings.enabled", havingValue = "true")
@ConditionalOnExpression("'${llm.provider:mock}' != 'mock'")
public class ProductEmbeddingConfig {

    /**
     * Same model as the Google variant, through OpenRouter. Verified equal to Google's own output for
     * the same text with no task type (cosine 1.0000 on sample texts) - note it is NOT the same as
     * Google's {@code RETRIEVAL_DOCUMENT} vectors (cosine ~0.85), so a catalog indexed through one
     * provider must be searched through the same one: after switching provider, re-run
     * {@code POST /api/v1/products/backfill-embeddings}.
     */
    @Bean("productEmbeddingModel")
    @ConditionalOnProperty(name = "llm.provider", havingValue = "openrouter")
    public EmbeddingModel openRouterProductEmbeddingModel(
            @Value("${openrouter.api-key:}") String apiKey,
            @Value("${openrouter.api-base-url:https://openrouter.ai/api/v1}") String baseUrl,
            @Value("${openrouter.embedding-model:google/gemini-embedding-001}") String model,
            @Value("${product-matching.embeddings.dimensions:768}") int dimensions) {
        return new OpenAiEmbeddingModel(OpenAiEmbeddingOptions.builder()
                .dimensions(dimensions)
                .model(model)
                .baseUrl(baseUrl)
                .apiKey(apiKey)
                .build());
    }

    @Bean("productEmbeddingModel")
    @ConditionalOnBean(name = "googleGenAiClient")
    public EmbeddingModel productEmbeddingModel(
            Client googleGenAiClient,
            // gemini-embedding-001, not text-embedding-004 - the catalog and every generation
            // session's query text (style/mood/customPrompt) are in Russian, and text-embedding-004
            // is documented as an English-only model. text-multilingual-embedding-002 was tried
            // first (per the original plan) but is Vertex AI-only - confirmed live, it 404s
            // against the public Generative Language API this app's API-key client actually calls.
            // gemini-embedding-001 is multilingual and available there; its native 3072-dim output
            // is truncated to `dimensions` via Matryoshka representation learning (768 is one of
            // Google's documented supported truncation sizes), matching the vector(768) column
            // width baked into v030's DDL.
            @Value("${product-matching.embeddings.model:gemini-embedding-001}") String model,
            @Value("${product-matching.embeddings.dimensions:768}") int dimensions) {
        GoogleGenAiEmbeddingConnectionDetails connectionDetails = GoogleGenAiEmbeddingConnectionDetails.builder()
                .genAiClient(googleGenAiClient)
                .build();
        return new GoogleGenAiTextEmbeddingModel(
                connectionDetails,
                GoogleGenAiTextEmbeddingOptions.builder()
                        .model(model)
                        .dimensions(dimensions)
                        .build());
    }

    @Bean
    public PgVectorStore productVectorStore(
            JdbcTemplate jdbcTemplate,
            @Qualifier("productEmbeddingModel") EmbeddingModel productEmbeddingModel,
            @Value("${product-matching.embeddings.dimensions:768}") int dimensions) {
        return PgVectorStore.builder(jdbcTemplate, productEmbeddingModel)
                .schemaName("designgen")
                .vectorTableName("product_embedding")
                .dimensions(dimensions)
                .distanceType(PgVectorStore.PgDistanceType.COSINE_DISTANCE)
                .indexType(PgVectorStore.PgIndexType.HNSW)
                // Liquibase (v030/v031) owns this schema, not PgVectorStore's own auto-init -
                // consistent with hibernate.ddl-auto=validate in prod. See v030's migration
                // comment for the schema-ownership rationale (verified by decompiling
                // PgVectorStore.afterPropertiesSet()).
                .initializeSchema(false)
                .build();
    }
}
