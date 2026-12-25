package com.app.data.models

import com.app.data.network.appJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SuggestedProductMappingTest {

    @Test
    fun visibleInImageIsReadFromTheResponseAndMappedToTheDomainProduct() {
        val json = """
            [
              {"productId": "a", "name": "Диван", "visibleInImage": true},
              {"productId": "b", "name": "Кресло", "visibleInImage": false},
              {"productId": "c", "name": "Лампа"}
            ]
        """.trimIndent()

        val products = appJson.decodeFromString<List<SuggestedProduct>>(json).map { it.toDomain() }

        assertEquals(listOf(true, false, null), products.map { it.visibleInImage })
    }

    @Test
    fun oldResponsesWithoutTheFieldStillDecode() {
        val product = appJson.decodeFromString<SuggestedProduct>("""{"productId": "a", "name": "Диван"}""")

        assertNull(product.visibleInImage)
        assertNull(product.toDomain().visibleInImage)
    }
}
