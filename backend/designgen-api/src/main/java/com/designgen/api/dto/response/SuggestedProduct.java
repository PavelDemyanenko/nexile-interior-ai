package com.designgen.api.dto.response;

import java.math.BigDecimal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SuggestedProduct {

    private String productId;
    private String name;
    private String category;
    private String style;
    private BigDecimal price;
    private String imageUrl;
    private String purchaseUrl;
    private Boolean inStock;

    /**
     * {@code true}: the generated picture shows this product; {@code false}: it is offered as a suggestion but is not in
     * the picture; {@code null}: not judged (older tasks, or the check was unavailable).
     */
    private Boolean visibleInImage;
}
