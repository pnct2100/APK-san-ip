package com.example.data

import com.example.model.SiteRecord
import com.google.firebase.Firebase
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

class SiteRecordsRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Vui lòng đăng nhập bằng Google trước khi đồng bộ hồ sơ.")
    }

    fun observeSiteRecords(userId: String): Flow<List<SiteRecord>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$userId/siteRecords"
        emitAll(
            db.collection("users")
                .document(userId)
                .collection("siteRecords")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SiteRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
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

    suspend fun addSiteRecord(
        customerName: String,
        customerPhone: String?,
        address: String?,
        wifiSsid: String?,
        gatewayIp: String?,
        wanIp: String?,
        deviceSummary: String?,
        handoverNote: String?,
        completedChecklistCount: Int,
        totalChecklistCount: Int
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/siteRecords"
        return try {
            val uid = requireUserId()
            val cleanName = customerName.trim().take(80)
            require(cleanName.isNotEmpty()) { "Tên khách hàng / công trình không được để trống." }

            val cleanTotal = totalChecklistCount.coerceIn(1, 20).toLong()
            val cleanDone = completedChecklistCount.coerceIn(0, cleanTotal.toInt()).toLong()

            val docRef = db.collection("users").document(uid).collection("siteRecords").document()
            docPath = docRef.path

            val payload: Map<String, Any> = mapOf<String, Any?>(
                "userId" to uid,
                "customerName" to cleanName,
                "customerPhone" to customerPhone?.trim()?.take(30)?.ifBlank { null },
                "address" to address?.trim()?.take(200)?.ifBlank { null },
                "wifiSsid" to wifiSsid?.trim()?.take(80)?.ifBlank { null },
                "gatewayIp" to gatewayIp?.trim()?.take(45)?.ifBlank { null },
                "wanIp" to wanIp?.trim()?.take(45)?.ifBlank { null },
                "deviceSummary" to deviceSummary?.trim()?.take(500)?.ifBlank { null },
                "handoverNote" to handoverNote?.trim()?.take(1000)?.ifBlank { null },
                "completedChecklistCount" to cleanDone,
                "totalChecklistCount" to cleanTotal,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).mapNotNull { (k, v) -> v?.let { k to it } }.toMap()

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateSiteRecordNote(
        recordId: String,
        handoverNote: String?,
        completedChecklistCount: Int,
        totalChecklistCount: Int
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/siteRecords/$recordId"
        return try {
            val uid = requireUserId()
            require(recordId.isNotBlank()) { "Mã hồ sơ không hợp lệ." }
            val cleanTotal = totalChecklistCount.coerceIn(1, 20).toLong()
            val cleanDone = completedChecklistCount.coerceIn(0, cleanTotal.toInt()).toLong()

            val docRef = db.collection("users")
                .document(uid)
                .collection("siteRecords")
                .document(recordId)
            docPath = docRef.path

            val updateMap = mutableMapOf<String, Any>(
                "completedChecklistCount" to cleanDone,
                "totalChecklistCount" to cleanTotal,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val cleanNote = handoverNote?.trim()?.take(1000)
            if (!cleanNote.isNullOrBlank()) {
                updateMap["handoverNote"] = cleanNote
            }

            docRef.update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSiteRecord(recordId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/siteRecords/$recordId"
        return try {
            val uid = requireUserId()
            require(recordId.isNotBlank()) { "Mã hồ sơ không hợp lệ." }
            val docRef = db.collection("users")
                .document(uid)
                .collection("siteRecords")
                .document(recordId)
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
}
