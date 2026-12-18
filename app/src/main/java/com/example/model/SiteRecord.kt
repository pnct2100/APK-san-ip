package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class SiteRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val customerName: String = "",
    val customerPhone: String? = null,
    val address: String? = null,
    val wifiSsid: String? = null,
    val gatewayIp: String? = null,
    val wanIp: String? = null,
    val deviceSummary: String? = null,
    val handoverNote: String? = null,
    val completedChecklistCount: Long = 0L,
    val totalChecklistCount: Long = 7L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)
