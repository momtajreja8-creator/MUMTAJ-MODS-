package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

object NoteCategories {
    val PRESETS = listOf("Personal", "Passwords", "Journal", "Ideas", "Finance")
    const val DEFAULT = "Personal"
    const val MAX_LENGTH = 30

    fun normalize(raw: String?): String {
        val cleaned = raw?.trim().orEmpty().take(MAX_LENGTH)
        return cleaned.ifEmpty { DEFAULT }
    }
}

@Keep
@IgnoreExtraProperties
data class PrivateNote(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val body: String = "",
    val category: String = NoteCategories.DEFAULT,
    val pinned: Boolean = false,
    val monoFont: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)
