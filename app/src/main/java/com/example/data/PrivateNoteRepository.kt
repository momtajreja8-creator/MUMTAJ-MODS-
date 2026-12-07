package com.example.data

import android.content.Context
import com.example.R
import com.example.model.NoteCategories
import com.example.model.PrivateNote
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class PrivateNoteRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Please sign in with Google before accessing your vault.")
    }

    fun observeNotes(userId: String): Flow<List<PrivateNote>> = flow {
        val currentUid = requireUserId()
        check(currentUid == userId) { "Signed-in user mismatch; refusing cross-user read." }
        val path = "users/$userId/notes"
        emitAll(
            db.collection("users")
                .document(userId)
                .collection("notes")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PrivateNote::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<PrivateNote> { it.pinned }
                            .thenByDescending { (it.updatedAt ?: it.createdAt)?.seconds ?: 0L }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addNote(
        userId: String,
        title: String,
        body: String,
        category: String,
        pinned: Boolean,
        monoFont: Boolean,
    ): Result<String> {
        var docPath = "users/$userId/notes"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing write." }
            val cleanTitle = title.trim().take(MAX_TITLE_LENGTH)
            val cleanBody = body.take(MAX_BODY_LENGTH)
            val cleanCategory = NoteCategories.normalize(category)
            require(cleanTitle.isNotEmpty() || cleanBody.isNotBlank()) {
                "Add a title or some text before saving."
            }

            val docRef = db.collection("users").document(uid).collection("notes").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "body" to cleanBody,
                "category" to cleanCategory,
                "pinned" to pinned,
                "monoFont" to monoFont,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateNote(
        userId: String,
        noteId: String,
        title: String,
        body: String,
        category: String,
        pinned: Boolean,
        monoFont: Boolean,
    ): Result<Unit> {
        var docPath = "users/$userId/notes/$noteId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing update." }
            require(noteId.isNotBlank()) { "Note ID cannot be blank." }
            val cleanTitle = title.trim().take(MAX_TITLE_LENGTH)
            val cleanBody = body.take(MAX_BODY_LENGTH)
            val cleanCategory = NoteCategories.normalize(category)
            require(cleanTitle.isNotEmpty() || cleanBody.isNotBlank()) {
                "Note cannot be completely empty."
            }

            val docRef = db.collection("users").document(uid).collection("notes").document(noteId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "title" to cleanTitle,
                    "body" to cleanBody,
                    "category" to cleanCategory,
                    "pinned" to pinned,
                    "monoFont" to monoFont,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun togglePin(userId: String, noteId: String, newPinned: Boolean): Result<Unit> {
        var docPath = "users/$userId/notes/$noteId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing update." }
            require(noteId.isNotBlank()) { "Note ID cannot be blank." }
            val docRef = db.collection("users").document(uid).collection("notes").document(noteId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "pinned" to newPinned,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteNote(userId: String, noteId: String): Result<Unit> {
        var docPath = "users/$userId/notes/$noteId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing delete." }
            require(noteId.isNotBlank()) { "Note ID cannot be blank." }
            val docRef = db.collection("users").document(uid).collection("notes").document(noteId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    companion object {
        const val MAX_TITLE_LENGTH = 120
        const val MAX_BODY_LENGTH = 50000
    }
}
