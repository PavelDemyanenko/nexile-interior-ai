package com.designgen.billing.model;

import java.util.Map;

/**
 * The only place a provider {@code productId} is mapped to what it actually grants. Deliberately
 * hard-coded (not YAML-configurable) - it must change in lockstep with the products actually
 * created in provider Console and with {@link Plan}'s credit amounts, so keeping it as reviewable
 * Java next to {@link Plan} beats a parallel config file that can silently drift.
 *
 * <p>Nothing else in the purchase-verification path trusts a client- or webhook-supplied amount or
 * plan name - only a {@code productId} that provider itself reports for a paid invoice is looked up
 * here.
 */
public enum StoreProduct {

    CREDITS_50("credits_50", StoreProductType.CREDIT_PACK, 50, null),
    CREDITS_150("credits_150", StoreProductType.CREDIT_PACK, 150, null),
    CREDITS_500("credits_500", StoreProductType.CREDIT_PACK, 500, null),
    PLAN_START("plan_start", StoreProductType.SUBSCRIPTION, 0, Plan.START),
    PLAN_PROFI("plan_profi", StoreProductType.SUBSCRIPTION, 0, Plan.PROFI),
    PLAN_STUDIO("plan_studio", StoreProductType.SUBSCRIPTION, 0, Plan.STUDIO);

    private static final Map<String, StoreProduct> BY_PRODUCT_ID = Map.of(
            PLAN_START.productId, PLAN_START,
            CREDITS_50.productId, CREDITS_50,
            CREDITS_150.productId, CREDITS_150,
            CREDITS_500.productId, CREDITS_500,
            PLAN_PROFI.productId, PLAN_PROFI,
            PLAN_STUDIO.productId, PLAN_STUDIO);

    private final String productId;
    private final StoreProductType type;
    private final int credits;
    private final Plan plan;

    StoreProduct(String productId, StoreProductType type, int credits, Plan plan) {
        this.productId = productId;
        this.type = type;
        this.credits = credits;
        this.plan = plan;
    }

    public static StoreProduct resolve(String productId) {
        StoreProduct product = productId != null ? BY_PRODUCT_ID.get(productId) : null;
        if (product == null) {
            throw new IllegalArgumentException("Unknown provider productId: " + productId);
        }
        return product;
    }

    public String getProductId() {
        return productId;
    }

    public StoreProductType getType() {
        return type;
    }

    public int getCredits() {
        return credits;
    }

    public Plan getPlan() {
        return plan;
    }

    public enum StoreProductType {
        CREDIT_PACK,
        SUBSCRIPTION,
    }
}
