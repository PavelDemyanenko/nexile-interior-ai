package com.designgen.api.dto.response;

import java.util.List;

import com.designgen.application.tools.ProductImportResult;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductImportResponse {

  private int created;
  private int updated;
  private int total;
  private List<String> errors;

  public static ProductImportResponse from(ProductImportResult result) {
    return ProductImportResponse.builder()
        .created(result.created())
        .updated(result.updated())
        .total(result.total())
        .errors(result.errors())
        .build();
  }
}
