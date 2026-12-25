package com.designgen.infrastructure.mail;

import java.math.BigDecimal;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Everything the combined "design completed" email needs to render - the design image, the
 * matched/attached products (if any), their summed price, and an optional generated PDF. One
 * email covers what used to be two separate sends (design-completed + product-list).
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class DesignCompletedEmailData {
    private String presetName;
    private String resolution;
    private String mode;
    private String resultUrl;
    private String finalImagePath;
    @Builder.Default
    private List<ProductListItem> products = List.of();
    private BigDecimal totalCost;
    private String pdfPath;
}
