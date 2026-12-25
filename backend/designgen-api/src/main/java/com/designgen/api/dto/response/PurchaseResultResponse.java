package com.designgen.api.dto.response;

import com.designgen.billing.dto.response.SubscriptionResponse;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PurchaseResultResponse {

    private int balance;
    private SubscriptionResponse subscription;
}
