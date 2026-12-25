package com.designgen.billing.dto.response;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UsageStatsResponse {

    private String plan;
    private int creditsPerMonth;
    private int creditsUsedThisMonth;
    private int creditsRemaining;
    private int fastLimit;
    private int fastGenerationsUsed;
    private int fastRemaining;
    private String maxResolution;
    private String status;
    private LocalDateTime periodEnd;
    /** Real spendable balance (subscription + purchased credits). */
    private int walletBalance;
}
