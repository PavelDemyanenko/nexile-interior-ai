package com.designgen.application.tools;

import java.io.IOException;
import java.io.Reader;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import com.designgen.application.service.ProductEmbeddingBackfillResult;
import com.designgen.application.service.ProductEmbeddingService;
import com.designgen.application.service.ProductImageService;
import com.designgen.domain.model.Product;
import com.designgen.domain.repository.ProductRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProductService {

    private final ProductRepository productRepository;
    private final ProductImageService productImageService;
    private final ProductEmbeddingService productEmbeddingService;

    public Page<Product> getAllProducts(Pageable pageable) {
        log.info("Getting all products paged: page={}, size={}", pageable.getPageNumber(), pageable.getPageSize());
        return productRepository.findAll(pageable);
    }

    public Optional<Product> getProductByProductId(String productId) {
        log.info("Getting product by productId: {}", productId);
        return productRepository.findByProductId(productId);
    }

    @Cacheable(value = "products", key = "'search_' + #query")
    public List<Product> searchProducts(String query) {
        log.info("Searching products by query: {}", query);
        return productRepository.searchByKeyword(query);
    }

    @Cacheable(value = "products", key = "'category_' + #category")
    public List<Product> getByCategory(String category) {
        log.info("Getting products by category: {}", category);
        return productRepository.findByCategoryAndInStockTrue(category);
    }

    @Cacheable(value = "products", key = "'style_' + #style")
    public List<Product> getByStyle(String style) {
        log.info("Getting products by style: {}", style);
        return productRepository.findByStyleAndInStockTrue(style);
    }

    public List<Product> getPopular(Pageable pageable) {
        log.info("Getting popular products");
        return productRepository.findMostPopular(pageable);
    }

    public List<Product> filterProducts(String category, String style, String color,
                                          BigDecimal minPrice, BigDecimal maxPrice) {
        log.info("Filtering products: category={}, style={}, color={}, minPrice={}, maxPrice={}",
                category, style, color, minPrice, maxPrice);
        return productRepository.findByFilters(category, style, color, minPrice, maxPrice);
    }

    @Cacheable(value = "products", key = "#id")
    public Optional<Product> getProductById(Long id) {
        log.info("Getting product by id: {}", id);
        return productRepository.findById(id);
    }

    public List<Product> getProductsByDesignId(Long designId) {
        log.warn("getProductsByDesignId is not implemented (no product-design relationship), returning empty list");
        return List.of();
    }

    /**
     * Imports/upserts products from a CSV file. Expected header columns: productId, name,
     * description, category, style, color, material, price, imageUrl, purchaseUrl, inStock.
     * Only productId, name, category, style and price are required; the rest are optional.
     * Rows matched by an existing productId are updated in place, unmatched rows create a new product.
     * A row-level failure is recorded in the result's error list and does not abort the import.
     */
    @CacheEvict(value = "products", allEntries = true)
    public ProductImportResult importFromCsv(Reader reader) throws IOException {
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setTrim(true)
                .setIgnoreSurroundingSpaces(true)
                .get();

        int created = 0;
        int updated = 0;
        List<String> errors = new ArrayList<>();

        try (CSVParser parser = format.parse(reader)) {
            for (CSVRecord record : parser) {
                try {
                    boolean isNew = applyRecord(record);
                    if (isNew) {
                        created++;
                    } else {
                        updated++;
                    }
                } catch (Exception e) {
                    errors.add("Row " + record.getRecordNumber() + ": " + e.getMessage());
                }
            }
        }

        log.info("Product CSV import finished: created={}, updated={}, errors={}", created, updated, errors.size());
        return new ProductImportResult(created, updated, errors);
    }

    private boolean applyRecord(CSVRecord record) {
        String productId = requireField(record, "productId");
        Product product = productRepository.findByProductId(productId).orElseGet(Product::new);
        boolean isNew = product.getId() == null;

        product.setProductId(productId);
        product.setName(requireField(record, "name"));
        product.setDescription(field(record, "description"));
        product.setCategory(requireField(record, "category"));
        product.setStyle(requireField(record, "style"));
        product.setColor(field(record, "color"));
        product.setMaterial(field(record, "material"));
        product.setPrice(parsePrice(requireField(record, "price")));
        product.setImageUrl(productImageService.mirrorImage(productId, field(record, "imageUrl")));
        product.setPurchaseUrl(field(record, "purchaseUrl"));
        product.setInStock(parseInStock(field(record, "inStock")));
        if (isNew) {
            product.setRelevanceScore(0.0);
            product.setPopularity(0);
        }

        productRepository.save(product);
        // No-ops safely if the vector store isn't configured (product-matching.embeddings.enabled
        // default false) - see ProductEmbeddingService's own class javadoc.
        productEmbeddingService.indexProduct(product);
        return isNew;
    }

    /**
     * Mirrors the images of every product still pointing at an external (http/https) URL into
     * this app's own storage, without requiring the original CSV - re-runnable and idempotent
     * (products already migrated, or whose {@code imageUrl} isn't external, are skipped).
     */
    @CacheEvict(value = "products", allEntries = true)
    public ProductImageBackfillResult backfillImages() {
        List<Product> externalImages = productRepository.findAll().stream()
                .filter(p -> p.getImageUrl() != null
                        && (p.getImageUrl().startsWith("http://") || p.getImageUrl().startsWith("https://")))
                .toList();

        int migrated = 0;
        int failed = 0;
        for (Product product : externalImages) {
            String original = product.getImageUrl();
            String mirrored = productImageService.mirrorImage(product.getProductId(), original);
            if (mirrored.equals(original)) {
                failed++;
                continue;
            }
            product.setImageUrl(mirrored);
            productRepository.save(product);
            migrated++;
        }

        log.info("Product image backfill finished: migrated={}, failed={}", migrated, failed);
        return new ProductImageBackfillResult(migrated, failed);
    }

    /**
     * Indexes every catalog product into the Hybrid RAG vector store - re-runnable and idempotent
     * (ProductEmbeddingService upserts by a deterministic id), for products imported before the
     * feature existed or with an embedding.enabled toggle flip. No-ops (0/0) if the vector store
     * isn't configured.
     */
    public ProductEmbeddingBackfillResult backfillEmbeddings() {
        return productEmbeddingService.indexAll();
    }

    private static String field(CSVRecord record, String name) {
        if (!record.isMapped(name) || !record.isSet(name)) {
            return null;
        }
        String value = record.get(name);
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private static String requireField(CSVRecord record, String name) {
        String value = field(record, name);
        if (value == null) {
            throw new IllegalArgumentException("Missing required field: " + name);
        }
        return value;
    }

    private static BigDecimal parsePrice(String raw) {
        try {
            return new BigDecimal(raw.replace(",", "."));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid price: " + raw);
        }
    }

    private static boolean parseInStock(String raw) {
        if (raw == null) {
            return true;
        }
        return switch (raw.toLowerCase()) {
            case "false", "0", "no" -> false;
            default -> true;
        };
    }
}
