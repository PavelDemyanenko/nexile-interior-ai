package com.app.data.config

object FeatureFlags {
    // Known bugs to fix before flipping this on (found during a code audit, not yet fixed
    // since the flow is unreachable while this stays false):
    // - CartScreen always loads a hardcoded "mock-task-id" instead of the real task - no
    //   taskId is threaded through the ResultDest -> ProductDest -> CartDest nav graph.
    // - CheckoutScreen navigates to PaymentProcessingScreen (which always shows success
    //   after a fixed delay) without waiting for confirmAndPay()'s real result/error.
    var SHOPPING_CART_ENABLED: Boolean = false
}