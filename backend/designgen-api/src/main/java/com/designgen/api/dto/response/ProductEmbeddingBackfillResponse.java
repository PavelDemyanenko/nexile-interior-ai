package com.designgen.api.dto.response;

import com.designgen.application.service.ProductEmbeddingBackfillResult;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductEmbeddingBackfillResponse {

    private int indexed;
    private int failed;
    private int total;

    public static ProductEmbeddingBackfillResponse from(ProductEmbeddingBackfillResult result) {
        return ProductEmbeddingBackfillResponse.builder()
                .indexed(result.indexed())
                .failed(result.failed())
                .total(result.total())
                .build();
    }
}
