package com.designgen.billing.dto.response;

import com.designgen.billing.model.Subscription;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SubscriptionResponse {

    private String userId;
    private String plan;
    private String status;
    private int creditsPerMonth;
    private int creditsUsedThisMonth;

    public static SubscriptionResponse from(Subscription sub) {
        if (sub == null) {
            return null;
        }
        return SubscriptionResponse.builder()
                .userId(sub.getUserId())
                .plan(sub.getPlan() != null ? sub.getPlan().name() : null)
                .status(sub.getStatus())
                .creditsPerMonth(sub.getCreditsPerMonth())
                .creditsUsedThisMonth(sub.getCreditsUsedThisMonth())
                .build();
    }
}