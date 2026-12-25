package com.designgen.billing.dto.request;

import jakarta.validation.constraints.Min;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PurchaseCreditsRequest {

    @Min(value = 1, message = "amount must be at least 1")
    private int amount;

    private String description;
}