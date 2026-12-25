package com.designgen.application.service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import com.designgen.domain.model.Product;
import com.designgen.domain.repository.ProductRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Indexes {@link Product} rows into the Hybrid RAG vector store (see {@code
 * ProductEmbeddingConfig}'s {@code PgVectorStore} bean) - separate from {@code
 * ProductMatchingService}, which only *reads* from it. Safe to call unconditionally: every
 * method no-ops (logged at debug) when the {@link VectorStore} bean isn't present, e.g.
 * {@code product-matching.embeddings.enabled=false} or {@code llm.provider=mock} - the same
 * degrade-gracefully contract {@code ProductMatchingService}'s vector-search side follows.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProductEmbeddingService {

    private static final int BATCH_SIZE = 50;

    private final ProductRepository productRepository;
    private final ObjectProvider<VectorStore> vectorStoreProvider;

    /**
     * Deterministic document id derived from the product's own id - re-indexing the same
     * product (CSV re-import, backfill re-run) overwrites its existing row in the vector store
     * instead of creating a duplicate (PgVectorStore.doAdd() is an upsert keyed on this id).
     */
    static UUID documentId(String productId) {
        return UUID.nameUUIDFromBytes(("product:" + productId).getBytes(StandardCharsets.UTF_8));
    }

    static Document toDocument(Product product) {
        boolean hasImage = product.getImageUrl() != null && !product.getImageUrl().isBlank();
        return Document.builder()
                .id(documentId(product.getProductId()).toString())
                .text(product.toEmbeddingText())
                .metadata(Map.of(
                        "productId", product.getProductId(),
                        "category", product.getCategory(),
                        "style", product.getStyle(),
                        "inStock", Boolean.TRUE.equals(product.getInStock()),
                        "hasImage", hasImage))
                .build();
    }

    public void indexProduct(Product product) {
        VectorStore vectorStore = vectorStoreProvider.getIfAvailable();
        if (vectorStore == null) {
            log.debug("Vector store not available, skipping embedding index for product '{}'",
                    product.getProductId());
            return;
        }
        try {
            vectorStore.add(List.of(toDocument(product)));
        } catch (Exception e) {
            log.warn("Failed to index embedding for product '{}': {}", product.getProductId(), e.getMessage());
        }
    }

    public ProductEmbeddingBackfillResult indexAll() {
        VectorStore vectorStore = vectorStoreProvider.getIfAvailable();
        if (vectorStore == null) {
            log.info("Vector store not available, skipping embedding backfill entirely");
            return new ProductEmbeddingBackfillResult(0, 0);
        }

        List<Product> products = productRepository.findAll();
        int indexed = 0;
        List<Document> batch = new ArrayList<>(BATCH_SIZE);
        for (Product product : products) {
            batch.add(toDocument(product));
            if (batch.size() >= BATCH_SIZE) {
                indexed += flush(vectorStore, batch);
                batch.clear();
            }
        }
        if (!batch.isEmpty()) {
            indexed += flush(vectorStore, batch);
        }
        int failed = products.size() - indexed;

        log.info("Product embedding backfill finished: indexed={}, failed={}", indexed, failed);
        return new ProductEmbeddingBackfillResult(indexed, failed);
    }

    private int flush(VectorStore vectorStore, List<Document> batch) {
        try {
            vectorStore.add(batch);
            return batch.size();
        } catch (Exception e) {
            log.warn("Failed to index a batch of {} product embeddings: {}", batch.size(), e.getMessage());
            return 0;
        }
    }
}
