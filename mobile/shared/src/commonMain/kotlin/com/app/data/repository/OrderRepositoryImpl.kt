package com.app.data.repository

import com.app.data.models.OrderRequest
import com.app.data.models.OrderResponse
import com.app.data.network.ApiService
import com.app.domain.repository.OrderRepository

/** Реализация [OrderRepository]. */
class OrderRepositoryImpl(private val api: ApiService) : OrderRepository {
    override suspend fun createOrder(req: OrderRequest) = api.createOrder(req)
    override suspend fun createCartFromTask(taskId: String) = api.createCartFromTask(taskId)
    override suspend fun getCartByTask(taskId: String) = api.getCartByTask(taskId)
    override suspend fun addOrderItem(orderId: String, item: com.app.data.models.OrderItemRequest) =
        api.addOrderItem(orderId, item)
    override suspend fun updateOrderItemQuantity(orderId: String, itemId: String, quantity: Int) =
        api.updateOrderItemQuantity(orderId, itemId, quantity)
    override suspend fun removeOrderItem(orderId: String, itemId: String) = api.removeOrderItem(orderId, itemId)
    override suspend fun getOrders(page: Int, size: Int) = api.getOrders(page, size).content
    override suspend fun getOrder(orderId: String) = api.getOrder(orderId)
    override suspend fun checkout(orderId: String) = api.checkoutOrder(orderId)
    override suspend fun pay(orderId: String) = api.payOrder(orderId)
    override suspend fun cancelOrder(orderId: String) = api.cancelOrder(orderId)
    override suspend fun createOrderFromTask(taskId: String, shippingAddress: String?, notes: String?) =
        api.createOrderFromTask(taskId, shippingAddress, notes)
}
