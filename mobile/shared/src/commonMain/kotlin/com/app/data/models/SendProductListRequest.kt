package com.app.data.models

import kotlinx.serialization.Serializable

@Serializable
data class SendProductListRequest(
    val taskId: String,
    val email: String? = null,
)