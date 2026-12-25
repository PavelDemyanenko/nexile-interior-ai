package com.designgen.billing.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreditBalanceResponse {

    private String userId;
    private int balance;

    public static CreditBalanceResponse of(String userId, int balance) {
        return CreditBalanceResponse.builder()
                .userId(userId)
                .balance(balance)
                .build();
    }
}