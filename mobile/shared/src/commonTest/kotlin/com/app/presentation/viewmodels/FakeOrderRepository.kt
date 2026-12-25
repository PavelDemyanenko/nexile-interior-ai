package com.app.presentation.viewmodels

import com.app.data.models.OrderItemRequest
import com.app.data.models.OrderResponse
import com.app.data.models.SuggestedProduct
import com.app.domain.repository.OrderRepository

class FakeOrderRepository : OrderRepository {

    var cartByTask: OrderResponse? = null
    var createdCart: OrderResponse? = null
    var updatedAfterAdd: OrderResponse = OrderResponse(orderId = "order-1", items = emptyList())
    var updatedAfterUpdate: OrderResponse = OrderResponse(orderId = "order-1", items = emptyList())
    var updatedAfterRemove: OrderResponse = OrderResponse(orderId = "order-1", items = emptyList())
    var checkoutResult: OrderResponse = OrderResponse(orderId = "order-1", status = "CHECKOUT")
    var payResult: OrderResponse = OrderResponse(orderId = "order-1", status = "PAID")

    var checkoutCalled = false
    var payCalled = false
    var cancelCalled = false

    var throwOnAdd: Throwable? = null
    var throwOnCheckout: Throwable? = null

    override suspend fun createOrder(req: com.app.data.models.OrderRequest) = throw NotImplementedError()
    override suspend fun createCartFromTask(taskId: String): OrderResponse {
        return createdCart ?: throw RuntimeException("Failed to create cart")
    }

    override suspend fun getCartByTask(taskId: String): OrderResponse? = cartByTask

    override suspend fun addOrderItem(orderId: String, item: OrderItemRequest): OrderResponse {
        throwOnAdd?.let { throw it }
        return updatedAfterAdd
    }

    override suspend fun removeOrderItem(orderId: String, itemId: String): OrderResponse = updatedAfterRemove

    override suspend fun updateOrderItemQuantity(orderId: String, itemId: String, quantity: Int): OrderResponse = updatedAfterUpdate

    override suspend fun checkout(orderId: String): OrderResponse {
        checkoutCalled = true
        throwOnCheckout?.let { throw it }
        return checkoutResult
    }

    override suspend fun pay(orderId: String): OrderResponse {
        payCalled = true
        return payResult
    }

    override suspend fun cancelOrder(orderId: String) {
        cancelCalled = true
    }

    override suspend fun getOrders(page: Int, size: Int): List<OrderResponse> = emptyList()
    override suspend fun getOrder(orderId: String): OrderResponse = throw NotImplementedError()
    override suspend fun createOrderFromTask(taskId: String, shippingAddress: String?, notes: String?): OrderResponse = throw NotImplementedError()
}
