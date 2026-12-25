package com.designgen.infrastructure.mail;

import java.math.BigDecimal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductListItem {
    private String name;
    private BigDecimal price;
    private String purchaseUrl;
    private String imageUrl;
}