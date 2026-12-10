package com.castrolabs.kbsupernova.core.model

data class SyncResult(
    val startedAt: Long,
    val finishedAt: Long,
    val success: Boolean,
    val totalChannels: Int,
    val newChannels: Int,
    val updatedChannels: Int,
    val removedChannels: Int,
    val sourcesOk: Int,
    val sourcesFailed: Int,
    val message: String,
    val trigger: String,
)
