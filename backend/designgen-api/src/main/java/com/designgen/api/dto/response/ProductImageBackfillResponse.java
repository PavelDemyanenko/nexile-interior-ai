package com.designgen.api.dto.response;

import com.designgen.application.tools.ProductImageBackfillResult;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductImageBackfillResponse {

    private int migrated;
    private int failed;
    private int total;

    public static ProductImageBackfillResponse from(ProductImageBackfillResult result) {
        return ProductImageBackfillResponse.builder()
                .migrated(result.migrated())
                .failed(result.failed())
                .total(result.total())
                .build();
    }
}
