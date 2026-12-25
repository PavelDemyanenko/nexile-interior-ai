package com.designgen.billing.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PurchaseCreditsResponse {

    private String userId;
    private int purchased;
    private int balance;

    public static PurchaseCreditsResponse of(String userId, int purchased, int balance) {
        return PurchaseCreditsResponse.builder()
                .userId(userId)
                .purchased(purchased)
                .balance(balance)
                .build();
    }
}