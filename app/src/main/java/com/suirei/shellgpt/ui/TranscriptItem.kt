package com.suirei.shellgpt.ui
import java.util.UUID
enum class TranscriptRole { USER, ASSISTANT }
data class TranscriptItem(
    val id: String = UUID.randomUUID().toString(),
    val role: TranscriptRole,
    val text: String,
    val output: String? = null
)
