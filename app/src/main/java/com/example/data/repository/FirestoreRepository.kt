package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.UrlValidator
import com.example.core.handleFirestoreError
import com.example.data.model.ApiHealthCheckRecord
import com.example.data.model.ApiSourceConfig
import com.example.data.model.AppConfig
import com.example.data.model.AppNotificationRecord
import com.example.data.model.AuditLogEntry
import com.example.data.model.CatalogItem
import com.example.data.model.DownloadPolicyConfig
import com.example.data.model.DownloadTaskRecord
import com.example.data.model.UserProfile
import com.example.data.model.VisibilityOverride
import com.example.data.model.VisibilityPolicy
import com.example.data.model.WatchProgressEntry
import com.example.data.model.WatchlistEntry
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

private const val GLOBAL_DOC = "global"

class FirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String = auth.currentUser?.uid
        ?: throw IllegalStateException("Please sign in with Google to continue.")

    private fun <T> Flow<T>.logFirestoreErrors(op: OperationType, path: String, uid: String): Flow<T> =
        catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val toLog = firestoreError ?: (error as? Exception)
            if (toLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(toLog, op, path)
            }
            throw error
        }

    // --- Auth Profile & Server-Verified Admin Check ---
    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val path = "users/${user.uid}"
        return try {
            val docRef = db.collection("users").document(user.uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to user.uid,
                    "displayName" to (user.displayName?.take(100)?.ifBlank { "Mana Viewer" } ?: "Mana Viewer"),
                    "email" to (user.email?.take(254) ?: ""),
                    "photoUrl" to (user.photoUrl?.toString()?.take(1000) ?: ""),
                    "role" to "USER",
                    "status" to "ACTIVE",
                    "membership" to "FREE",
                    "preferredLanguage" to "English",
                    "notificationsEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun isBootstrapAdminEmail(email: String?, emailVerified: Boolean): Boolean {
        if (!emailVerified || email.isNullOrBlank()) return false
        return email.trim().lowercase() in BOOTSTRAP_ADMIN_EMAILS
    }

    suspend fun verifyAdminStatus(uid: String, email: String?, emailVerified: Boolean): Boolean {
        // Server-verified /admins/{uid} document lookup (never trusts client-submitted profile fields)
        return try {
            val doc = db.collection("admins").document(uid).get().await()
            if (doc.exists()) return true
            // Verified bootstrap accounts matching firestore.rules
            isBootstrapAdminEmail(email, emailVerified)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            isBootstrapAdminEmail(email, emailVerified)
        }
    }

    private companion object {
        val BOOTSTRAP_ADMIN_EMAILS = setOf(
            "infinityauto5o@gmail.com",
            "arepallyjashwanth08@gmail.com",
        )
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> =
        db.collection("users").document(uid)
            .snapshots()
            .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .logFirestoreErrors(OperationType.GET, "users/$uid", uid)

    suspend fun updateUserPreferences(
        uid: String,
        displayName: String,
        preferredLanguage: String,
        notificationsEnabled: Boolean,
    ): Result<Unit> {
        val path = "users/$uid"
        return try {
            require(requireUserId() == uid) { "Account mismatch." }
            db.document(path).update(
                mapOf(
                    "displayName" to displayName.trim().take(100).ifBlank { "Mana Viewer" },
                    "preferredLanguage" to preferredLanguage.trim().take(40).ifBlank { "English" },
                    "notificationsEnabled" to notificationsEnabled,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Real-Time Global Config Streams ---
    fun observeApiSources(uid: String): Flow<List<ApiSourceConfig>> =
        db.collection("apiSources")
            .snapshots()
            .map { snap ->
                snap.toObjects(ApiSourceConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.priority }
            }
            .logFirestoreErrors(OperationType.LIST, "apiSources", uid)

    fun observeVisibilityPolicy(uid: String): Flow<VisibilityPolicy> =
        db.collection("contentVisibilityPolicies").document(GLOBAL_DOC)
            .snapshots()
            .map { snap ->
                snap.toObject(VisibilityPolicy::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: VisibilityPolicy(id = GLOBAL_DOC)
            }
            .logFirestoreErrors(OperationType.GET, "contentVisibilityPolicies/$GLOBAL_DOC", uid)

    fun observeVisibilityOverrides(uid: String): Flow<List<VisibilityOverride>> =
        db.collection("contentVisibilityOverrides")
            .snapshots()
            .map { snap ->
                snap.toObjects(VisibilityOverride::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .logFirestoreErrors(OperationType.LIST, "contentVisibilityOverrides", uid)

    fun observeDownloadPolicy(uid: String): Flow<DownloadPolicyConfig> =
        db.collection("downloadPolicies").document(GLOBAL_DOC)
            .snapshots()
            .map { snap ->
                snap.toObject(DownloadPolicyConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: DownloadPolicyConfig(id = GLOBAL_DOC)
            }
            .logFirestoreErrors(OperationType.GET, "downloadPolicies/$GLOBAL_DOC", uid)

    fun observeAppConfig(uid: String): Flow<AppConfig> =
        db.collection("appConfiguration").document(GLOBAL_DOC)
            .snapshots()
            .map { snap ->
                snap.toObject(AppConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: AppConfig(id = GLOBAL_DOC)
            }
            .logFirestoreErrors(OperationType.GET, "appConfiguration/$GLOBAL_DOC", uid)

    fun observeNotifications(uid: String): Flow<List<AppNotificationRecord>> =
        db.collection("notifications")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(40)
            .snapshots()
            .map { snap ->
                snap.toObjects(AppNotificationRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .logFirestoreErrors(OperationType.LIST, "notifications", uid)

    // --- User-Scoped Subcollections ---
    fun observeWatchlist(uid: String): Flow<List<WatchlistEntry>> =
        db.collection("users").document(uid).collection("watchlist")
            .snapshots()
            .map { snap ->
                snap.toObjects(WatchlistEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .logFirestoreErrors(OperationType.LIST, "users/$uid/watchlist", uid)

    suspend fun toggleWatchlist(uid: String, item: CatalogItem, currentlySaved: Boolean): Result<Boolean> {
        val docId = UrlValidator.sanitizeDocumentId(item.canonicalId, "wl")
        val path = "users/$uid/watchlist/$docId"
        return try {
            require(requireUserId() == uid)
            val docRef = db.document(path)
            if (currentlySaved) {
                docRef.delete().await()
                Result.success(false)
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "canonicalId" to item.canonicalId.take(128),
                    "providerId" to item.providerId.take(80),
                    "contentUrl" to item.contentUrl.take(1000),
                    "title" to item.title.take(160),
                    "type" to item.type.name,
                    "posterUrl" to item.posterUrl.take(1000),
                    "year" to item.year.take(10),
                    "rating" to item.rating.take(20),
                    "quality" to item.quality.take(40),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeWatchProgress(uid: String): Flow<List<WatchProgressEntry>> =
        db.collection("users").document(uid).collection("watchProgress")
            .snapshots()
            .map { snap ->
                snap.toObjects(WatchProgressEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .logFirestoreErrors(OperationType.LIST, "users/$uid/watchProgress", uid)

    suspend fun saveWatchProgress(uid: String, item: CatalogItem, episodeTag: String, percent: Int): Result<Unit> {
        val docId = UrlValidator.sanitizeDocumentId(item.canonicalId, "wp")
        val path = "users/$uid/watchProgress/$docId"
        return try {
            require(requireUserId() == uid)
            val docRef = db.document(path)
            val clamped = percent.coerceIn(0, 100)
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "contentUrl" to item.contentUrl.take(1000),
                        "title" to item.title.take(160),
                        "type" to item.type.name,
                        "posterUrl" to item.posterUrl.take(1000),
                        "episodeTag" to episodeTag.take(60),
                        "progressPercent" to clamped,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "canonicalId" to item.canonicalId.take(128),
                        "providerId" to item.providerId.take(80),
                        "contentUrl" to item.contentUrl.take(1000),
                        "title" to item.title.take(160),
                        "type" to item.type.name,
                        "posterUrl" to item.posterUrl.take(1000),
                        "episodeTag" to episodeTag.take(60),
                        "progressPercent" to clamped,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeDownloads(uid: String): Flow<List<DownloadTaskRecord>> =
        db.collection("users").document(uid).collection("downloads")
            .snapshots()
            .map { snap ->
                snap.toObjects(DownloadTaskRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .logFirestoreErrors(OperationType.LIST, "users/$uid/downloads", uid)

    suspend fun upsertDownloadTask(uid: String, recordId: String, record: DownloadTaskRecord): Result<Unit> {
        val docId = UrlValidator.sanitizeDocumentId(recordId, "dl")
        val path = "users/$uid/downloads/$docId"
        return try {
            require(requireUserId() == uid)
            val docRef = db.document(path)
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "status" to record.status,
                        "progressPercent" to record.progressPercent.coerceIn(0, 100),
                        "downloadManagerId" to record.downloadManagerId,
                        "localFileName" to record.localFileName.take(200),
                        "errorMessage" to record.errorMessage.take(300),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "canonicalId" to record.canonicalId.take(128),
                        "providerId" to record.providerId.take(80),
                        "title" to record.title.take(160),
                        "type" to record.type,
                        "quality" to record.quality.take(40),
                        "fileSizeLabel" to record.fileSizeLabel.take(40),
                        "status" to record.status,
                        "progressPercent" to record.progressPercent.coerceIn(0, 100),
                        "downloadManagerId" to record.downloadManagerId,
                        "localFileName" to record.localFileName.take(200),
                        "errorMessage" to record.errorMessage.take(300),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDownloadTask(uid: String, recordId: String): Result<Unit> {
        val docId = UrlValidator.sanitizeDocumentId(recordId, "dl")
        val path = "users/$uid/downloads/$docId"
        return try {
            require(requireUserId() == uid)
            db.document(path).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Admin Streams ---
    fun observeAllUsers(uid: String): Flow<List<UserProfile>> =
        db.collection("users")
            .snapshots()
            .map { snap ->
                snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .logFirestoreErrors(OperationType.LIST, "users", uid)

    fun observeAuditLogs(uid: String): Flow<List<AuditLogEntry>> =
        db.collection("adminAuditLogs")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(60)
            .snapshots()
            .map { snap ->
                snap.toObjects(AuditLogEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .logFirestoreErrors(OperationType.LIST, "adminAuditLogs", uid)

    fun observeHealthChecks(uid: String): Flow<List<ApiHealthCheckRecord>> =
        db.collection("apiHealthChecks")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(50)
            .snapshots()
            .map { snap ->
                snap.toObjects(ApiHealthCheckRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .logFirestoreErrors(OperationType.LIST, "apiHealthChecks", uid)

    // --- Admin Mutations (Protected by Server-Verified Firestore Rules) ---
    suspend fun saveApiSource(source: ApiSourceConfig, isNew: Boolean): Result<Unit> {
        val docId = if (isNew || source.id.isBlank()) {
            UrlValidator.sanitizeDocumentId("${source.name}_${System.currentTimeMillis() % 10000}", "src")
        } else {
            UrlValidator.sanitizeDocumentId(source.id, "src")
        }
        val path = "apiSources/$docId"
        return try {
            val actorUid = requireUserId()
            require(UrlValidator.isSafeHttpsUrl(source.baseUrl)) { "API base URL must be a safe HTTPS URL." }
            val docRef = db.document(path)
            if (isNew || !docRef.get().await().exists()) {
                val payload = mapOf(
                    "name" to source.name.trim().take(80),
                    "adapterType" to source.adapterType,
                    "baseUrl" to UrlValidator.ensureTrailingSlash(source.baseUrl).take(500),
                    "enabled" to source.enabled,
                    "priority" to source.priority.coerceIn(0, 1000),
                    "categories" to source.categories.take(10),
                    "healthStatus" to source.healthStatus,
                    "lastLatencyMs" to source.lastLatencyMs.coerceAtLeast(0),
                    "lastError" to source.lastError.take(300),
                    "createdBy" to actorUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
                writeAuditLog("UPSERT_API_SOURCE", docId, "SUCCESS", "Saved ${source.name}")
            } else {
                docRef.update(
                    mapOf(
                        "name" to source.name.trim().take(80),
                        "adapterType" to source.adapterType,
                        "baseUrl" to UrlValidator.ensureTrailingSlash(source.baseUrl).take(500),
                        "enabled" to source.enabled,
                        "priority" to source.priority.coerceIn(0, 1000),
                        "categories" to source.categories.take(10),
                        "healthStatus" to source.healthStatus,
                        "lastLatencyMs" to source.lastLatencyMs.coerceAtLeast(0),
                        "lastError" to source.lastError.take(300),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
                writeAuditLog("UPDATE_API_SOURCE", docId, "SUCCESS", "Updated ${source.name} (enabled=${source.enabled})")
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteApiSource(sourceId: String, name: String): Result<Unit> {
        val docId = UrlValidator.sanitizeDocumentId(sourceId, "src")
        val path = "apiSources/$docId"
        return try {
            requireUserId()
            db.document(path).delete().await()
            writeAuditLog("DELETE_API_SOURCE", docId, "SUCCESS", "Removed source $name")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun recordApiHealthCheck(
        sourceId: String,
        sourceName: String,
        ok: Boolean,
        httpCode: Int,
        latencyMs: Long,
        summary: String,
    ): Result<Unit> {
        val status = when {
            ok && latencyMs < 3500 -> "ONLINE"
            ok -> "DEGRADED"
            else -> "OFFLINE"
        }
        val checkId = UrlValidator.sanitizeDocumentId("${sourceId}_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}", "hc")
        val path = "apiHealthChecks/$checkId"
        return try {
            val actorUid = requireUserId()
            db.document(path).set(
                mapOf(
                    "sourceId" to sourceId.take(128),
                    "sourceName" to sourceName.take(80),
                    "status" to status,
                    "httpCode" to httpCode.coerceIn(0, 599),
                    "latencyMs" to latencyMs.coerceIn(0, 120000),
                    "summary" to summary.take(300),
                    "checkedBy" to actorUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            // Also update source health status if it exists in Firestore
            val srcRef = db.collection("apiSources").document(UrlValidator.sanitizeDocumentId(sourceId, "src"))
            if (srcRef.get().await().exists()) {
                srcRef.update(
                    mapOf(
                        "healthStatus" to status,
                        "lastLatencyMs" to latencyMs.coerceIn(0, 120000),
                        "lastError" to if (ok) "" else summary.take(300),
                        "lastCheckedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveVisibilityPolicy(policy: VisibilityPolicy, actionLabel: String): Result<Unit> {
        val path = "contentVisibilityPolicies/$GLOBAL_DOC"
        return try {
            val actorUid = requireUserId()
            db.document(path).set(
                mapOf(
                    "globalHidden" to policy.globalHidden,
                    "hiddenCategories" to policy.hiddenCategories.take(10),
                    "generation" to policy.generation.coerceAtLeast(1L),
                    "updatedBy" to actorUid,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            writeAuditLog(actionLabel, GLOBAL_DOC, "SUCCESS", "gen=${policy.generation}, globalHidden=${policy.globalHidden}, hiddenCats=${policy.hiddenCategories}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveVisibilityOverride(overrideItem: VisibilityOverride): Result<Unit> {
        val docId = UrlValidator.sanitizeDocumentId(overrideItem.canonicalKey, "ov")
        val path = "contentVisibilityOverrides/$docId"
        return try {
            val actorUid = requireUserId()
            val docRef = db.document(path)
            if (docRef.get().await().exists()) {
                docRef.update(
                    mapOf(
                        "contentUrl" to overrideItem.contentUrl.take(1000),
                        "title" to overrideItem.title.take(160),
                        "type" to overrideItem.type,
                        "status" to overrideItem.status,
                        "policyGeneration" to overrideItem.policyGeneration.coerceAtLeast(1L),
                        "featured" to overrideItem.featured,
                        "customPosterUrl" to overrideItem.customPosterUrl.take(1000),
                        "customBackdropUrl" to overrideItem.customBackdropUrl.take(1000),
                        "customSynopsis" to overrideItem.customSynopsis.take(2000),
                        "customQuality" to overrideItem.customQuality.take(40),
                        "customLanguage" to overrideItem.customLanguage.take(80),
                        "genres" to overrideItem.genres.take(12),
                        "downloadable" to overrideItem.downloadable,
                        "updatedBy" to actorUid,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "canonicalKey" to docId,
                        "providerId" to overrideItem.providerId.take(80).ifBlank { "manual" },
                        "contentUrl" to overrideItem.contentUrl.take(1000),
                        "title" to overrideItem.title.take(160),
                        "type" to overrideItem.type,
                        "status" to overrideItem.status,
                        "policyGeneration" to overrideItem.policyGeneration.coerceAtLeast(1L),
                        "featured" to overrideItem.featured,
                        "customPosterUrl" to overrideItem.customPosterUrl.take(1000),
                        "customBackdropUrl" to overrideItem.customBackdropUrl.take(1000),
                        "customSynopsis" to overrideItem.customSynopsis.take(2000),
                        "customQuality" to overrideItem.customQuality.take(40),
                        "customLanguage" to overrideItem.customLanguage.take(80),
                        "genres" to overrideItem.genres.take(12),
                        "downloadable" to overrideItem.downloadable,
                        "updatedBy" to actorUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            writeAuditLog("SAVE_CONTENT_OVERRIDE", docId, "SUCCESS", "${overrideItem.title} -> ${overrideItem.status}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveDownloadPolicy(policy: DownloadPolicyConfig): Result<Unit> {
        val path = "downloadPolicies/$GLOBAL_DOC"
        return try {
            val actorUid = requireUserId()
            db.document(path).set(
                mapOf(
                    "enabled" to policy.enabled,
                    "moviesEnabled" to policy.moviesEnabled,
                    "seriesEnabled" to policy.seriesEnabled,
                    "animeEnabled" to policy.animeEnabled,
                    "maxConcurrent" to policy.maxConcurrent.coerceIn(1, 10),
                    "maxFileSizeGb" to policy.maxFileSizeGb.coerceIn(1, 50),
                    "blockedSourceIds" to policy.blockedSourceIds.take(20),
                    "updatedBy" to actorUid,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            writeAuditLog("UPDATE_DOWNLOAD_POLICY", GLOBAL_DOC, "SUCCESS", "enabled=${policy.enabled}, M=${policy.moviesEnabled}, S=${policy.seriesEnabled}, A=${policy.animeEnabled}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveAppConfig(config: AppConfig): Result<Unit> {
        val path = "appConfiguration/$GLOBAL_DOC"
        return try {
            val actorUid = requireUserId()
            db.document(path).set(
                mapOf(
                    "latestVersion" to config.latestVersion.trim().take(30).ifBlank { "1.0.0" },
                    "minSupportedVersion" to config.minSupportedVersion.trim().take(30).ifBlank { "1.0.0" },
                    "forceUpdate" to config.forceUpdate,
                    "updateMessage" to config.updateMessage.take(500),
                    "maintenanceMode" to config.maintenanceMode,
                    "maintenanceMessage" to config.maintenanceMessage.take(500),
                    "scheduledDowntime" to config.scheduledDowntime.take(100),
                    "timezone" to config.timezone.take(60),
                    "statusMessage" to config.statusMessage.take(240),
                    "releaseRepoUrl" to config.releaseRepoUrl.take(400),
                    "updatedBy" to actorUid,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            writeAuditLog("UPDATE_APP_CONFIG", GLOBAL_DOC, "SUCCESS", "maintenance=${config.maintenanceMode}, v=${config.latestVersion}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserStatusAdmin(targetUid: String, newStatus: String, newMembership: String): Result<Unit> {
        val path = "users/$targetUid"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf(
                    "status" to newStatus,
                    "membership" to newMembership,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            writeAuditLog("UPDATE_USER_STATUS", targetUid, "SUCCESS", "status=$newStatus, membership=$newMembership")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun publishNotification(title: String, message: String, audience: String, scheduledFor: String): Result<Unit> {
        val notifId = UrlValidator.sanitizeDocumentId("notif_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}", "nt")
        val path = "notifications/$notifId"
        return try {
            val actorUid = requireUserId()
            val status = if (scheduledFor.isNotBlank()) "SCHEDULED" else "SENT"
            db.document(path).set(
                mapOf(
                    "title" to title.trim().take(120),
                    "message" to message.trim().take(600),
                    "audience" to audience,
                    "scheduledFor" to scheduledFor.trim().take(80),
                    "status" to status,
                    "createdBy" to actorUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            writeAuditLog("PUBLISH_NOTIFICATION", notifId, "SUCCESS", "$status to $audience: ${title.take(40)}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun writeAuditLog(action: String, target: String, outcome: String, details: String) {
        val user = auth.currentUser ?: return
        val logId = UrlValidator.sanitizeDocumentId("log_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}", "lg")
        try {
            db.collection("adminAuditLogs").document(logId).set(
                mapOf(
                    "actorUid" to user.uid,
                    "actorEmail" to (user.email?.take(254) ?: ""),
                    "action" to action.take(100),
                    "target" to target.take(160),
                    "outcome" to outcome,
                    "details" to details.take(500),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "adminAuditLogs/$logId")
        }
    }
}
