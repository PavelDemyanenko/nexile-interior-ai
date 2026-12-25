package com.app.presentation.viewmodels

import com.app.data.models.OrderItemResponse
import com.app.data.models.OrderResponse
import com.app.data.models.SuggestedProduct
import com.app.domain.repository.OrderRepository
import com.app.presentation.components.ListState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CartViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var repo: FakeOrderRepository
    private lateinit var viewModel: CartViewModel

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        repo = FakeOrderRepository()
        viewModel = CartViewModel(repo, FakeBillingRepo())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `loadFromTask creates new cart when none exists`() = runTest {
        repo.cartByTask = null
        repo.createdCart = OrderResponse(
            orderId = "new-cart-1",
            taskId = "task-1",
            items = emptyList(),
            totalAmount = 0.0,
        )

        viewModel.loadFromTask("task-1")
        advanceUntilIdle()

        assertEquals("new-cart-1", viewModel.state.value.orderId)
        assertEquals("task-1", viewModel.state.value.taskId)
        assertTrue(viewModel.state.value.items is ListState.Empty)
    }

    @Test
    fun `loadFromTask loads existing cart with items`() = runTest {
        repo.cartByTask = OrderResponse(
            orderId = "cart-1",
            taskId = "task-1",
            items = listOf(
                OrderItemResponse("prod-1", "Sofa", 1, 50000.0, 50000.0),
                OrderItemResponse("prod-2", "Table", 2, 15000.0, 30000.0),
            ),
            totalAmount = 80000.0,
        )

        viewModel.loadFromTask("task-1")
        advanceUntilIdle()

        assertEquals("cart-1", viewModel.state.value.orderId)
        assertEquals(80000.0, viewModel.state.value.totalAmount)
        val items = viewModel.state.value.items
        assertTrue(items is ListState.Loaded)
        assertEquals(2, (items as ListState.Loaded).items.size)
    }

    @Test
    fun `loadFromTask sets Error state on failure`() = runTest {
        repo.cartByTask = null
        repo.createdCart = null

        viewModel.loadFromTask("task-1")
        advanceUntilIdle()

        assertTrue(viewModel.state.value.items is ListState.Error)
    }

    @Test
    fun `addProduct adds item and updates total`() = runTest {
        repo.cartByTask = OrderResponse(orderId = "cart-1", items = emptyList(), totalAmount = 0.0)
        repo.updatedAfterAdd = OrderResponse(
            orderId = "cart-1",
            items = listOf(OrderItemResponse("prod-1", "Sofa", 1, 50000.0, 50000.0)),
            totalAmount = 50000.0,
        )

        viewModel.loadFromTask("task-1")
        advanceUntilIdle()

        val product = SuggestedProduct(productId = "prod-1", name = "Sofa", price = 50000.0)
        viewModel.addProduct(product)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isProcessing)
        assertEquals(50000.0, viewModel.state.value.totalAmount)
        val items = viewModel.state.value.items
        assertTrue(items is ListState.Loaded)
        assertEquals(1, (items as ListState.Loaded).items.size)
    }

    @Test
    fun `addProduct sets error on failure`() = runTest {
        repo.cartByTask = OrderResponse(orderId = "cart-1", items = emptyList(), totalAmount = 0.0)
        repo.throwOnAdd = RuntimeException("Network error")

        viewModel.loadFromTask("task-1")
        advanceUntilIdle()

        viewModel.addProduct(SuggestedProduct(productId = "p", name = "Item", price = 10.0))
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isProcessing)
        assertTrue(viewModel.state.value.error!!.isNotBlank())
    }

    @Test
    fun `updateQuantity updates items list`() = runTest {
        repo.cartByTask = OrderResponse(
            orderId = "cart-1",
            items = listOf(OrderItemResponse("prod-1", "Sofa", 1, 50000.0, 50000.0)),
            totalAmount = 50000.0,
        )
        repo.updatedAfterUpdate = OrderResponse(
            orderId = "cart-1",
            items = listOf(OrderItemResponse("prod-1", "Sofa", 3, 50000.0, 150000.0)),
            totalAmount = 150000.0,
        )

        viewModel.loadFromTask("task-1")
        advanceUntilIdle()

        viewModel.updateQuantity("prod-1", 3)
        advanceUntilIdle()

        assertEquals(150000.0, viewModel.state.value.totalAmount)
        val items = viewModel.state.value.items
        assertTrue(items is ListState.Loaded)
        assertEquals(3, (items as ListState.Loaded).items[0].quantity)
    }

    @Test
    fun `showRemoveDialog and hideRemoveDialog toggle state`() {
        viewModel.showRemoveDialog("order-1", "item-1")
        assertEquals("order-1" to "item-1", viewModel.state.value.showRemoveDialog)

        viewModel.hideRemoveDialog()
        assertNull(viewModel.state.value.showRemoveDialog)
    }

    @Test
    fun `removeItem updates list after removal`() = runTest {
        repo.cartByTask = OrderResponse(
            orderId = "cart-1",
            items = listOf(OrderItemResponse("prod-1", "Sofa", 1, 50000.0, 50000.0)),
            totalAmount = 50000.0,
        )
        repo.updatedAfterRemove = OrderResponse(
            orderId = "cart-1",
            items = emptyList(),
            totalAmount = 0.0,
        )

        viewModel.loadFromTask("task-1")
        advanceUntilIdle()

        viewModel.removeItem("cart-1", "prod-1")
        advanceUntilIdle()

        assertTrue(viewModel.state.value.items is ListState.Empty)
        assertEquals(0.0, viewModel.state.value.totalAmount)
        assertNull(viewModel.state.value.showRemoveDialog)
    }

    @Test
    fun `checkoutAndPay calls checkout and pay and returns orderId`() = runTest {
        repo.cartByTask = OrderResponse(orderId = "cart-1", items = emptyList(), totalAmount = 0.0)

        viewModel.loadFromTask("task-1")
        advanceUntilIdle()

        var successOrderId: String? = null
        var errorMessage: String? = null

        viewModel.checkoutAndPay(
            onSuccess = { successOrderId = it },
            onError = { errorMessage = it },
        )
        advanceUntilIdle()

        assertEquals("cart-1", successOrderId)
        assertNull(errorMessage)
        assertTrue(repo.checkoutCalled)
        assertTrue(repo.payCalled)
        assertFalse(viewModel.state.value.isProcessing)
    }

    @Test
    fun `checkoutAndPay sets error on checkout failure`() = runTest {
        repo.cartByTask = OrderResponse(orderId = "cart-1", items = emptyList(), totalAmount = 0.0)
        repo.throwOnCheckout = RuntimeException("Payment gateway down")

        viewModel.loadFromTask("task-1")
        advanceUntilIdle()

        var errorMessage: String? = null
        viewModel.checkoutAndPay(
            onSuccess = { },
            onError = { errorMessage = it },
        )
        advanceUntilIdle()

        assertTrue(errorMessage!!.isNotBlank())
        assertFalse(viewModel.state.value.isProcessing)
        assertFalse(repo.payCalled)
    }

    @Test
    fun `addProduct without orderId does nothing`() = runTest {
        viewModel.addProduct(SuggestedProduct(productId = "p", name = "Item", price = 10.0))
        advanceUntilIdle()
        assertFalse(viewModel.state.value.isProcessing)
    }
}
