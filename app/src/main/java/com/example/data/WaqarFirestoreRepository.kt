package com.example.data

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class WaqarFirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before accessing cloud history.")
        check(uid == expectedUserId) { "Signed-in account changed." }
        return uid
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(userId: String, displayName: String, preferredLanguage: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val ref = db.collection("users").document(uid)
            val existing = ref.get().await()
            val safeName = displayName.trim().ifEmpty { "Waqar User" }.take(80)
            val safeLang = preferredLanguage.trim().ifEmpty { "auto" }.take(16)
            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "preferredLanguage" to safeLang,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePreferredLanguage(userId: String, displayName: String, languageCode: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val ref = db.collection("users").document(uid)
            val safeLang = languageCode.trim().ifEmpty { "auto" }.take(16)
            val snapshot = ref.get().await()
            if (snapshot.exists()) {
                ref.update(
                    mapOf(
                        "preferredLanguage" to safeLang,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val safeName = displayName.trim().ifEmpty { "Waqar User" }.take(80)
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "preferredLanguage" to safeLang,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeConversations(userId: String): Flow<List<Conversation>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/conversations"
        emitAll(
            db.collection("users").document(uid).collection("conversations")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMessages(userId: String, conversationId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/conversations/$conversationId/messages"
        emitAll(
            db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createConversation(
        userId: String,
        title: String,
        languageCode: String,
        initialPreview: String,
    ): Result<String> {
        val path = "users/$userId/conversations"
        return try {
            val uid = requireUserId(userId)
            val ref = db.collection("users").document(uid).collection("conversations").document()
            val safeTitle = title.trim().ifEmpty { "New Conversation" }.take(120)
            val safeLang = languageCode.trim().ifEmpty { "auto" }.take(16)
            val safePreview = initialPreview.trim().take(240)
            val payload = mapOf(
                "title" to safeTitle,
                "languageCode" to safeLang,
                "lastMessagePreview" to safePreview,
                "messageCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveMessage(
        userId: String,
        conversationId: String,
        role: String,
        text: String,
        languageCode: String,
        hasAttachment: Boolean,
        source: String,
    ): Result<Unit> {
        val path = "users/$userId/conversations/$conversationId/messages"
        return try {
            val uid = requireUserId(userId)
            require(conversationId.isNotBlank()) { "Conversation ID cannot be blank" }
            val safeRole = if (role == "model") "model" else "user"
            val safeSource = if (source == "voice") "voice" else "chat"
            val safeLang = languageCode.trim().ifEmpty { "auto" }.take(16)
            val safeText = text.take(16000)
            val convRef = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
            val msgRef = convRef.collection("messages").document()

            val msgPayload = mapOf(
                "role" to safeRole,
                "text" to safeText,
                "languageCode" to safeLang,
                "hasAttachment" to hasAttachment,
                "source" to safeSource,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            val preview = safeText.replace('\n', ' ').trim().take(240)
            val batch = db.batch()
            batch.set(msgRef, msgPayload)
            batch.update(
                convRef,
                mapOf(
                    "lastMessagePreview" to preview,
                    "languageCode" to safeLang,
                    "messageCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(userId: String, conversationId: String): Result<Unit> {
        val path = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireUserId(userId)
            val convRef = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
            val messages = convRef.collection("messages").get().await()
            val batch = db.batch()
            messages.documents.forEach { doc -> batch.delete(doc.reference) }
            batch.delete(convRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeImagePrompts(userId: String): Flow<List<ImagePromptRecord>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/image_prompts"
        emitAll(
            db.collection("users").document(uid).collection("image_prompts")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ImagePromptRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveImagePromptRecord(
        userId: String,
        prompt: String,
        style: String,
        aspectRatio: String,
    ): Result<Unit> {
        val path = "users/$userId/image_prompts"
        return try {
            val uid = requireUserId(userId)
            val ref = db.collection("users").document(uid).collection("image_prompts").document()
            val payload = mapOf(
                "prompt" to prompt.trim().take(1000),
                "style" to style.trim().ifEmpty { "Cinematic" }.take(40),
                "aspectRatio" to aspectRatio.trim().ifEmpty { "1:1" }.take(16),
                "createdAt" to FieldValue.serverTimestamp(),
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteImagePromptRecord(userId: String, promptId: String): Result<Unit> {
        val path = "users/$userId/image_prompts/$promptId"
        return try {
            val uid = requireUserId(userId)
            db.collection("users").document(uid)
                .collection("image_prompts").document(promptId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
