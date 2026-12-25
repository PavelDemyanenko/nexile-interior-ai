package com.designgen.billing.model;

import com.designgen.domain.model.Resolution;

public enum Plan {
    /** No paid subscription: no monthly credits (only the one free manual generation + purchased packs). */
    FREE(0.0, 0, 0, Resolution.RES_2K, -1),
    START(1390.0, 80, 10, Resolution.RES_2K, 0),
    PROFI(4490.0, 300, 150, Resolution.RES_2K, 1),
    STUDIO(9090.0, 800, 400, Resolution.RES_4K, 2);

    private final double monthlyPrice;
    private final int creditsPerMonth;
    private final int fastLimit;
    private final Resolution maxResolution;
    private final int tier;

    Plan(double monthlyPrice, int creditsPerMonth, int fastLimit, Resolution maxResolution, int tier) {
        this.monthlyPrice = monthlyPrice;
        this.creditsPerMonth = creditsPerMonth;
        this.fastLimit = fastLimit;
        this.maxResolution = maxResolution;
        this.tier = tier;
    }

    public double getMonthlyPrice() { return monthlyPrice; }
    public int getCreditsPerMonth() { return creditsPerMonth; }
    public int getFastLimit() { return fastLimit; }
    public Resolution getMaxResolution() { return maxResolution; }

    public boolean isPaid() { return this != FREE; }

    public boolean isHigherThan(Plan other) {
        return this.tier > other.tier;
    }

    public boolean isLowerThan(Plan other) {
        return this.tier < other.tier;
    }
}
