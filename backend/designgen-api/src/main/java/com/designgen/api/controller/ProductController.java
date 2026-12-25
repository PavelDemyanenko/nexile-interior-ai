package com.designgen.api.controller;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

import jakarta.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import com.designgen.api.dto.request.SendProductListRequest;
import com.designgen.api.dto.response.DesignResponse;
import com.designgen.api.dto.response.ProductEmbeddingBackfillResponse;
import com.designgen.api.dto.response.ProductImageBackfillResponse;
import com.designgen.api.dto.response.ProductImportResponse;
import com.designgen.api.dto.response.ProductResponse;
import com.designgen.api.dto.response.SuggestedProduct;
import com.designgen.api.mapper.ProductMapper;
import com.designgen.application.graph.DesignState;
import com.designgen.application.service.DesignGeneratorService;
import com.designgen.application.service.IdempotencyService;
import com.designgen.application.service.NotificationManager;
import com.designgen.application.tools.ProductImageBackfillResult;
import com.designgen.application.tools.ProductImportResult;
import com.designgen.application.tools.ProductService;
import com.designgen.domain.model.TaskStatus;
import com.designgen.shared.security.CurrentUserProvider;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequestMapping("/api/v1/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;
    private final ProductMapper productMapper;
    private final DesignGeneratorService designGeneratorService;
    private final NotificationManager notificationManager;
    private final CurrentUserProvider currentUserProvider;
    private final IdempotencyService idempotencyService;

    @GetMapping
    public ResponseEntity<Page<ProductResponse>> getAllProducts(
            @PageableDefault(size = 20) Pageable pageable) {
        Page<ProductResponse> products = productService.getAllProducts(pageable).map(productMapper::toResponse);
        return ResponseEntity.ok(products);
    }

    @GetMapping("/{productId}")
    public ResponseEntity<ProductResponse> getProduct(@PathVariable String productId) {
        return productService.getProductByProductId(productId)
                .map(productMapper::toResponse)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/search")
    public ResponseEntity<List<ProductResponse>> searchProducts(@RequestParam String keyword) {
        List<ProductResponse> products = productService.searchProducts(keyword).stream()
                .map(productMapper::toResponse).toList();
        return ResponseEntity.ok(products);
    }

    @GetMapping("/category/{category}")
    public ResponseEntity<List<ProductResponse>> getProductsByCategory(@PathVariable String category) {
        List<ProductResponse> products = productService.getByCategory(category).stream()
                .map(productMapper::toResponse).toList();
        return ResponseEntity.ok(products);
    }

    @GetMapping("/style/{style}")
    public ResponseEntity<List<ProductResponse>> getProductsByStyle(@PathVariable String style) {
        List<ProductResponse> products = productService.getByStyle(style).stream()
                .map(productMapper::toResponse).toList();
        return ResponseEntity.ok(products);
    }

    @GetMapping("/popular")
    public ResponseEntity<List<ProductResponse>> getPopularProducts(
            @PageableDefault(size = 10) Pageable pageable) {
        List<ProductResponse> products = productService.getPopular(pageable).stream()
                .map(productMapper::toResponse).toList();
        return ResponseEntity.ok(products);
    }

    @GetMapping("/filter")
    public ResponseEntity<List<ProductResponse>> filterProducts(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String style,
            @RequestParam(required = false) String color,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice) {
        List<ProductResponse> products = productService.filterProducts(category, style, color, minPrice, maxPrice)
                .stream().map(productMapper::toResponse).toList();
        return ResponseEntity.ok(products);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ProductImportResponse> importProducts(@RequestParam("file") MultipartFile file) {
        if (file.isEmpty()) {
            throw new IllegalArgumentException("File is empty");
        }
        log.info("Importing products from CSV: filename={}, size={}", file.getOriginalFilename(), file.getSize());
        try (Reader reader = stripUtf8Bom(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            ProductImportResult result = productService.importFromCsv(reader);
            return ResponseEntity.ok(ProductImportResponse.from(result));
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read CSV file", e);
        }
    }

    /**
     * Mirrors the images of already-imported products still pointing at an external URL into
     * this app's own storage - doesn't need the original CSV, safe to re-run.
     */
    @PostMapping("/backfill-images")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ProductImageBackfillResponse> backfillImages() {
        ProductImageBackfillResult result = productService.backfillImages();
        return ResponseEntity.ok(ProductImageBackfillResponse.from(result));
    }

    /**
     * Indexes every catalog product into the Hybrid RAG vector store (ProductEmbeddingService) -
     * re-runnable and idempotent, for products imported before the feature existed. No-ops
     * (0/0/0) if product-matching.embeddings.enabled is false or the vector store bean isn't
     * otherwise available.
     */
    @PostMapping("/backfill-embeddings")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ProductEmbeddingBackfillResponse> backfillEmbeddings() {
        com.designgen.application.service.ProductEmbeddingBackfillResult result = productService.backfillEmbeddings();
        return ResponseEntity.ok(ProductEmbeddingBackfillResponse.from(result));
    }

    /**
     * Excel and Notepad commonly save UTF-8 CSVs with a leading BOM (U+FEFF) so the file
     * opens with correct encoding on double-click. Apache Commons CSV doesn't strip it,
     * which would otherwise merge it into the first header name (e.g. "\uFEFFproductId")
     * and break header lookup for every row.
     */
    private static Reader stripUtf8Bom(Reader reader) throws IOException {
        BufferedReader buffered = new BufferedReader(reader);
        buffered.mark(1);
        if (buffered.read() != '\uFEFF') {
            buffered.reset();
        }
        return buffered;
    }

    @PostMapping("/send-list")
    public ResponseEntity<Void> sendProductList(
            @RequestBody @Valid SendProductListRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        log.info("Sending product list: taskId={}, email={}", request.getTaskId(), request.getEmail());

        String userId = currentUserProvider.getCurrentUserId();

        if (idempotencyService.getExistingResponse(userId, idempotencyKey) != null) {
            log.info("Idempotent send-list request, already sent: userId={}, key={}", userId, idempotencyKey);
            return ResponseEntity.ok().build();
        }

        designGeneratorService.verifyTaskOwnership(request.getTaskId(), userId);

        if (!idempotencyService.tryAcquire(userId, idempotencyKey)) {
            log.warn("Idempotent send-list request already in progress: userId={}, key={}", userId, idempotencyKey);
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }

        DesignState state = designGeneratorService.getTaskStatus(request.getTaskId());
        if (state == null) {
            idempotencyService.release(userId, idempotencyKey);
            return ResponseEntity.notFound().build();
        }
        if (state.getStatus() != TaskStatus.COMPLETED) {
            idempotencyService.release(userId, idempotencyKey);
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }

        DesignResponse design = DesignResponse.from(state);
        List<SuggestedProduct> products = design.getSuggestedProducts();
        if (products == null || products.isEmpty()) {
            idempotencyService.release(userId, idempotencyKey);
            return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
        }

        String email = request.getEmail();
        if (email == null || email.isBlank()) {
            email = currentUserProvider.getCurrentEmail();
        }
        if (email == null || email.isBlank()) {
            idempotencyService.release(userId, idempotencyKey);
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }

        // "Список на почту" now resends the same combined design-completed email (image +
        // products + total cost + PDF) rather than a separate bare product-list email.
        notificationManager.resendDesignCompletedEmail(request.getTaskId(), email);
        idempotencyService.storeResponse(userId, idempotencyKey, "SENT");
        return ResponseEntity.ok().build();
    }
}
