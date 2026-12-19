package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.AppSettings
import com.example.data.model.AttendanceRecord
import com.example.data.model.DefaultFtthCatalog
import com.example.data.model.PhotoCategory
import com.example.data.model.PhotoRecord
import com.example.data.model.RosterEntry
import com.example.data.model.SeatSlot
import com.example.data.model.TechnicianProfile
import com.example.data.model.UploadStatus
import com.example.data.model.UserRole
import com.example.util.ImageWatermarkUtils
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
import java.util.UUID

class FtthRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Teknisi wajib login dengan akun Google terlebih dahulu.")

    private fun sanitizeId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").trim('_')
        return if (cleaned.isNotBlank()) cleaned.take(120) else UUID.randomUUID().toString()
    }

    private fun <T> Flow<T>.handleSnapshotErrors(
        uid: String,
        operationType: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    fun observeOwnProfile(userId: String): Flow<TechnicianProfile?> = flow {
        val uid = requireUserId()
        val path = "technicians/$userId"
        emitAll(
            db.collection("technicians").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(TechnicianProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .handleSnapshotErrors(uid, OperationType.GET, path)
        )
    }

    fun observeIsAdminDoc(userId: String): Flow<Boolean> = flow {
        val uid = requireUserId()
        val path = "admins/$userId"
        emitAll(
            db.collection("admins").document(userId)
                .snapshots()
                .map { it.exists() }
                .handleSnapshotErrors(uid, OperationType.GET, path)
        )
    }

    fun observeAppSettings(): Flow<AppSettings> = flow {
        val uid = requireUserId()
        val path = "app_settings/global"
        emitAll(
            db.collection("app_settings").document("global")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(AppSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?: AppSettings(id = "global")
                    } else {
                        AppSettings(id = "global")
                    }
                }
                .handleSnapshotErrors(uid, OperationType.GET, path)
        )
    }

    fun observeActiveCategories(): Flow<List<PhotoCategory>> = flow {
        val uid = requireUserId()
        val path = "photo_categories"
        emitAll(
            db.collection("photo_categories")
                .whereEqualTo("active", true)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(PhotoCategory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.sortOrder }
                }
                .handleSnapshotErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeAllCategoriesForAdmin(): Flow<List<PhotoCategory>> = flow {
        val uid = requireUserId()
        val path = "photo_categories"
        emitAll(
            db.collection("photo_categories")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(PhotoCategory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.sortOrder }
                }
                .handleSnapshotErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeActiveRoster(): Flow<List<RosterEntry>> = flow {
        val uid = requireUserId()
        val path = "roster_names"
        emitAll(
            db.collection("roster_names")
                .whereEqualTo("active", true)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(RosterEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name.lowercase() }
                }
                .handleSnapshotErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeAllRosterForAdmin(): Flow<List<RosterEntry>> = flow {
        val uid = requireUserId()
        val path = "roster_names"
        emitAll(
            db.collection("roster_names")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(RosterEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name.lowercase() }
                }
                .handleSnapshotErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeAllTechniciansForAdmin(): Flow<List<TechnicianProfile>> = flow {
        val uid = requireUserId()
        val path = "technicians"
        emitAll(
            db.collection("technicians")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(TechnicianProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.seatNumber.toIntOrNull() ?: 99 }
                }
                .handleSnapshotErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeSeatsForAdmin(): Flow<List<SeatSlot>> = flow {
        val uid = requireUserId()
        val path = "seats"
        emitAll(
            db.collection("seats")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(SeatSlot::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.seatNumber.toIntOrNull() ?: 99 }
                }
                .handleSnapshotErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeTodayAttendance(userId: String, dateKey: String): Flow<AttendanceRecord?> = flow {
        val uid = requireUserId()
        val path = "users/$userId/attendance/$dateKey"
        emitAll(
            db.collection("users").document(userId)
                .collection("attendance").document(dateKey)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(AttendanceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .handleSnapshotErrors(uid, OperationType.GET, path)
        )
    }

    fun observeUserPhotos(userId: String): Flow<List<PhotoRecord>> = flow {
        val uid = requireUserId()
        val path = "users/$userId/photo_records"
        emitAll(
            db.collection("users").document(userId)
                .collection("photo_records")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(PhotoRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .handleSnapshotErrors(uid, OperationType.LIST, path)
        )
    }

    /**
     * Atomically claims an available seat slot (1..6) and creates the technician profile + roster entry.
     * Rejects cleanly if all 6 seats are occupied.
     */
    suspend fun registerTechnicianProfile(
        email: String,
        fullName: String,
        techCode: String,
        phone: String,
        team: String
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login Google"))
        val docPath = "technicians/$uid"
        return try {
            val cleanName = fullName.trim().take(80)
            val cleanCode = techCode.trim().ifBlank { "TKN-${uid.take(4).uppercase()}" }.take(32)
            val cleanPhone = phone.trim().take(32)
            val cleanTeam = team.trim().ifBlank { "Lapangan" }.take(64)
            val cleanEmail = email.trim().take(160)
            require(cleanName.length >= 2) { "Nama lengkap minimal 2 karakter" }

            // Check if user already claimed a seat earlier or find first open seat 1..13
            val mySeats = db.collection("seats").whereEqualTo("uid", uid).get().await()
            var claimedSeat = mySeats.documents.firstOrNull()?.id

            if (claimedSeat == null) {
                for (slot in 1..DefaultFtthCatalog.MAX_USER_SLOTS) {
                    val slotId = slot.toString()
                    val seatRef = db.collection("seats").document(slotId)
                    val seatSnap = try {
                        seatRef.get().await()
                    } catch (e: FirebaseFirestoreException) {
                        // PERMISSION_DENIED on reading another user's seat means slot is already occupied!
                        if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                            continue
                        } else {
                            throw e
                        }
                    }
                    if (!seatSnap.exists()) {
                        // Try atomic batch claiming this seat + writing profile
                        try {
                            val batch = db.batch()
                            batch.set(
                                seatRef,
                                mapOf(
                                    "seatNumber" to slotId,
                                    "uid" to uid,
                                    "fullName" to cleanName,
                                    "email" to cleanEmail,
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            )
                            batch.set(
                                db.collection("technicians").document(uid),
                                mapOf(
                                    "userId" to uid,
                                    "email" to cleanEmail,
                                    "fullName" to cleanName,
                                    "techCode" to cleanCode,
                                    "phone" to cleanPhone,
                                    "team" to cleanTeam,
                                    "seatNumber" to slotId,
                                    "role" to UserRole.TEKNISI.name,
                                    "active" to true,
                                    "driveAccessGranted" to false,
                                    "driveFolderUrl" to "",
                                    "lastLoginText" to ImageWatermarkUtils.nowTimestampDisplay(),
                                    "createdAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                            batch.set(
                                db.collection("roster_names").document(uid),
                                mapOf(
                                    "name" to cleanName,
                                    "team" to cleanTeam,
                                    "active" to true,
                                    "linkedUid" to uid,
                                    "createdAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                            batch.commit().await()
                            claimedSeat = slotId
                            break
                        } catch (e: FirebaseFirestoreException) {
                            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                                e.code == FirebaseFirestoreException.Code.ALREADY_EXISTS
                            ) {
                                // Race condition: another technician grabbed this slot, try next slot
                                continue
                            } else {
                                throw e
                            }
                        }
                    }
                }
            } else {
                // Seat already exists for this uid -> create profile referencing existing seat
                val batch = db.batch()
                batch.set(
                    db.collection("technicians").document(uid),
                    mapOf(
                        "userId" to uid,
                        "email" to cleanEmail,
                        "fullName" to cleanName,
                        "techCode" to cleanCode,
                        "phone" to cleanPhone,
                        "team" to cleanTeam,
                        "seatNumber" to claimedSeat,
                        "role" to UserRole.TEKNISI.name,
                        "active" to true,
                        "driveAccessGranted" to false,
                        "driveFolderUrl" to "",
                        "lastLoginText" to ImageWatermarkUtils.nowTimestampDisplay(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("roster_names").document(uid),
                    mapOf(
                        "name" to cleanName,
                        "team" to cleanTeam,
                        "active" to true,
                        "linkedUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.commit().await()
            }

            if (claimedSeat == null) {
                return Result.failure(
                    IllegalStateException("Kuota maksimal 13 pengguna (1 Admin + 12 Teknisi) sudah penuh. Hubungi Admin Mas Jarot.")
                )
            }

            Result.success(claimedSeat)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordTechnicianLogin(uid: String, loginAtText: String): Result<Unit> {
        val currentUid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login"))
        if (currentUid != uid) return Result.success(Unit)
        val docId = sanitizeId(uid)
        val docPath = "technicians/$docId"
        return try {
            db.collection("technicians").document(docId).update(
                mapOf(
                    "lastLoginText" to loginAtText.trim().take(64),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                Result.success(Unit)
            } else {
                handleFirestoreError(e, OperationType.UPDATE, docPath)
                Result.failure(e)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateTechnicianDriveAccess(
        techUid: String,
        granted: Boolean,
        driveFolderUrl: String
    ): Result<Unit> {
        val docId = sanitizeId(techUid)
        val docPath = "technicians/$docId"
        return try {
            requireUserId()
            db.collection("technicians").document(docId).update(
                mapOf(
                    "driveAccessGranted" to granted,
                    "driveFolderUrl" to driveFolderUrl.trim().take(240),
                    "updatedAt" to FieldValue.serverTimestamp()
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

    suspend fun saveAttendance(record: AttendanceRecord): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login Google"))
        val docId = sanitizeId(record.dateKey)
        val docPath = "users/$uid/attendance/$docId"
        return try {
            val payload = mapOf(
                "userId" to uid,
                "technicianName" to record.technicianName.trim().take(80),
                "googleEmail" to record.googleEmail.trim().take(160),
                "workLocation" to record.workLocation.trim().take(160),
                "dateKey" to docId,
                "latitude" to record.latitude,
                "longitude" to record.longitude,
                "driveFileId" to record.driveFileId,
                "driveFolderPath" to record.driveFolderPath.trim().take(240),
                "driveWebLink" to record.driveWebLink,
                "localPath" to record.localPath.trim().take(300),
                "uploadStatus" to UploadStatus.fromRaw(record.uploadStatus).name,
                "capturedAtText" to record.capturedAtText.trim().take(64),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            db.collection("users").document(uid).collection("attendance").document(docId)
                .set(payload).await()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateAttendanceUploadStatus(
        dateKey: String,
        status: UploadStatus,
        driveFileId: String?,
        driveFolderPath: String,
        driveWebLink: String?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login Google"))
        val docId = sanitizeId(dateKey)
        val docPath = "users/$uid/attendance/$docId"
        return try {
            val updates = mapOf(
                "uploadStatus" to status.name,
                "driveFileId" to driveFileId,
                "driveFolderPath" to driveFolderPath.take(240),
                "driveWebLink" to driveWebLink,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            db.collection("users").document(uid).collection("attendance").document(docId)
                .update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createPhotoRecord(record: PhotoRecord): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login Google"))
        val docRef = db.collection("users").document(uid).collection("photo_records").document()
        val docPath = docRef.path
        return try {
            val payload = mapOf(
                "userId" to uid,
                "technicianName" to record.technicianName.trim().take(80),
                "googleEmail" to record.googleEmail.trim().take(160),
                "workLocation" to record.workLocation.trim().take(160),
                "categoryCode" to record.categoryCode.trim().take(10),
                "categoryTitle" to record.categoryTitle.trim().take(60),
                "assetId" to record.assetId.trim().take(64),
                "itemTitle" to record.itemTitle.trim().take(80),
                "driveFolderPath" to record.driveFolderPath.trim().take(240),
                "driveFileId" to record.driveFileId,
                "driveWebLink" to record.driveWebLink,
                "localPath" to record.localPath.trim().take(300),
                "uploadStatus" to UploadStatus.fromRaw(record.uploadStatus).name,
                "latitude" to record.latitude,
                "longitude" to record.longitude,
                "capturedAtText" to record.capturedAtText.trim().take(64),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePhotoUploadStatus(
        recordId: String,
        status: UploadStatus,
        driveFileId: String?,
        driveFolderPath: String,
        driveWebLink: String?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login Google"))
        val docPath = "users/$uid/photo_records/$recordId"
        return try {
            val updates = mapOf(
                "uploadStatus" to status.name,
                "driveFileId" to driveFileId,
                "driveFolderPath" to driveFolderPath.take(240),
                "driveWebLink" to driveWebLink,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            db.collection("users").document(uid).collection("photo_records").document(recordId)
                .update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePhotoRecord(recordId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login Google"))
        val docPath = "users/$uid/photo_records/$recordId"
        return try {
            db.collection("users").document(uid).collection("photo_records").document(recordId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- ADMIN PANEL OPERATIONS ---

    suspend fun seedDefaultCatalogIfAdmin(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login"))
        return try {
            val settingsRef = db.collection("app_settings").document("global")
            val existingSettingsSnap = settingsRef.get().await()
            if (!existingSettingsSnap.exists()) {
                val settingsMap = mapOf(
                    "appTitle" to "Collect Data Foto FTTH",
                    "subtitle" to "by mas jarot v1",
                    "driveRootFolderName" to "Collect Data Foto FTTH",
                    "driveParentFolderId" to "",
                    "maxUsers" to 13L,
                    "requireSelfieCheckIn" to true,
                    "updatedBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                settingsRef.set(settingsMap).await()
            } else if ((existingSettingsSnap.getLong("maxUsers") ?: 8L) < 13L) {
                settingsRef.update(
                    mapOf(
                        "maxUsers" to 13L,
                        "updatedBy" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val existingCats = db.collection("photo_categories").get().await()
            if (existingCats.isEmpty) {
                for (cat in DefaultFtthCatalog.defaultCategories) {
                    saveCategory(cat, isNew = true)
                }
            } else {
                val odpDoc = existingCats.documents.firstOrNull { it.id == "cat_b_odp" }
                val odpDefault = DefaultFtthCatalog.defaultCategories.first { it.id == "cat_b_odp" }
                val existingOdpItems = (odpDoc?.get("items") as? List<*>)?.mapNotNull { it?.toString() }.orEmpty()
                if (odpDoc != null && !existingOdpItems.contains("Port 8")) {
                    val merged = (existingOdpItems + odpDefault.items).distinct()
                    saveCategory(odpDefault.copy(items = merged), isNew = false)
                }

                val odcDoc = existingCats.documents.firstOrNull { it.id == "cat_c_odc" }
                val odcDefault = DefaultFtthCatalog.defaultCategories.first { it.id == "cat_c_odc" }
                val existingOdcItems = (odcDoc?.get("items") as? List<*>)?.mapNotNull { it?.toString() }.orEmpty()
                if (odcDoc != null && !existingOdcItems.contains("Port Input")) {
                    val merged = (existingOdcItems + odcDefault.items).distinct()
                    saveCategory(odcDefault.copy(items = merged), isNew = false)
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "photo_categories")
            Result.failure(e)
        }
    }

    suspend fun seedDefaultsForce(): Result<Unit> {
        return try {
            requireUserId()
            for (cat in DefaultFtthCatalog.defaultCategories) {
                saveCategory(cat, isNew = false)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "photo_categories")
            Result.failure(e)
        }
    }

    suspend fun saveAppSettings(settings: AppSettings): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login"))
        val docPath = "app_settings/global"
        return try {
            val docRef = db.collection("app_settings").document("global")
            val exists = docRef.get().await().exists()
            if (!exists) {
                docRef.set(
                    mapOf(
                        "appTitle" to settings.appTitle.trim().take(60).ifBlank { "Collect Data Foto FTTH" },
                        "subtitle" to settings.subtitle.trim().take(60),
                        "driveRootFolderName" to settings.driveRootFolderName.trim().take(100).ifBlank { "Collect Data Foto FTTH" },
                        "driveParentFolderId" to settings.driveParentFolderId.trim().take(128),
                        "maxUsers" to settings.maxUsers.coerceIn(1L, 13L),
                        "requireSelfieCheckIn" to settings.requireSelfieCheckIn,
                        "updatedBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "appTitle" to settings.appTitle.trim().take(60).ifBlank { "Collect Data Foto FTTH" },
                        "subtitle" to settings.subtitle.trim().take(60),
                        "driveRootFolderName" to settings.driveRootFolderName.trim().take(100).ifBlank { "Collect Data Foto FTTH" },
                        "driveParentFolderId" to settings.driveParentFolderId.trim().take(128),
                        "maxUsers" to settings.maxUsers.coerceIn(1L, 13L),
                        "requireSelfieCheckIn" to settings.requireSelfieCheckIn,
                        "updatedBy" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveCategory(category: PhotoCategory, isNew: Boolean): Result<Unit> {
        val docId = sanitizeId(
            category.id.ifBlank { "cat_${category.code.lowercase()}_${System.currentTimeMillis()}" }
        )
        val docPath = "photo_categories/$docId"
        return try {
            requireUserId()
            val cleanItems = category.items.map { it.trim().take(80) }.filter { it.isNotBlank() }.take(30)
            val cleanDescriptions = category.itemDescriptions
                .mapKeys { it.key.trim().take(80) }
                .filterKeys { it in cleanItems }
                .mapValues { it.value.trim().take(160) }
                .filterValues { it.isNotBlank() }
            val docRef = db.collection("photo_categories").document(docId)
            val docExists = !isNew && docRef.get().await().exists()

            if (!docExists) {
                docRef.set(
                    mapOf(
                        "code" to category.code.trim().take(10).ifBlank { "X" },
                        "title" to category.title.trim().take(60),
                        "driveFolderName" to category.driveFolderName.trim().take(80).ifBlank { category.title.trim().take(80) },
                        "requiresAssetId" to category.requiresAssetId,
                        "assetIdLabel" to category.assetIdLabel.trim().take(40),
                        "sortOrder" to category.sortOrder.coerceIn(0L, 999L),
                        "active" to category.active,
                        "items" to cleanItems,
                        "itemDescriptions" to cleanDescriptions,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "code" to category.code.trim().take(10).ifBlank { "X" },
                        "title" to category.title.trim().take(60),
                        "driveFolderName" to category.driveFolderName.trim().take(80).ifBlank { category.title.trim().take(80) },
                        "requiresAssetId" to category.requiresAssetId,
                        "assetIdLabel" to category.assetIdLabel.trim().take(40),
                        "sortOrder" to category.sortOrder.coerceIn(0L, 999L),
                        "active" to category.active,
                        "items" to cleanItems,
                        "itemDescriptions" to cleanDescriptions,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCategory(categoryId: String): Result<Unit> {
        val docId = sanitizeId(categoryId)
        val docPath = "photo_categories/$docId"
        return try {
            requireUserId()
            db.collection("photo_categories").document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addRosterEntryByAdmin(name: String, team: String): Result<Unit> {
        val docId = sanitizeId("roster_${System.currentTimeMillis()}")
        val docPath = "roster_names/$docId"
        return try {
            requireUserId()
            val cleanName = name.trim().take(80)
            require(cleanName.length >= 2) { "Nama teknisi minimal 2 karakter" }
            val cleanTeam = team.trim().ifBlank { "Lapangan" }.take(64)

            db.collection("roster_names").document(docId).set(
                mapOf(
                    "name" to cleanName,
                    "team" to cleanTeam,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleRosterActiveByAdmin(entryId: String, active: Boolean): Result<Unit> {
        val docId = sanitizeId(entryId)
        val docPath = "roster_names/$docId"
        return try {
            requireUserId()
            db.collection("roster_names").document(docId).update(
                mapOf(
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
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

    suspend fun deleteRosterEntryByAdmin(entryId: String): Result<Unit> {
        val docId = sanitizeId(entryId)
        val docPath = "roster_names/$docId"
        return try {
            requireUserId()
            db.collection("roster_names").document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setTechnicianActiveByAdmin(techUid: String, active: Boolean): Result<Unit> {
        val docId = sanitizeId(techUid)
        val docPath = "technicians/$docId"
        return try {
            requireUserId()
            db.collection("technicians").document(docId).update(
                mapOf(
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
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

    suspend fun removeTechnicianAndFreeSeatByAdmin(techUid: String, seatNumber: String): Result<Unit> {
        val docId = sanitizeId(techUid)
        val docPath = "technicians/$docId"
        return try {
            requireUserId()
            val batch = db.batch()
            batch.delete(db.collection("technicians").document(docId))
            batch.delete(db.collection("roster_names").document(docId))
            if (seatNumber in (1..DefaultFtthCatalog.MAX_USER_SLOTS).map { it.toString() }) {
                batch.delete(db.collection("seats").document(seatNumber))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setTechnicianAdminRoleByAdmin(
        targetUid: String,
        targetEmail: String,
        makeAdmin: Boolean
    ): Result<Unit> {
        val currentAdminUid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Belum login"))
        val docId = sanitizeId(targetUid)
        return try {
            if (makeAdmin) {
                db.collection("admins").document(docId).set(
                    mapOf(
                        "uid" to docId,
                        "email" to targetEmail.trim().take(160),
                        "grantedBy" to currentAdminUid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                db.collection("admins").document(docId).delete().await()
            }
            db.collection("technicians").document(docId).update(
                mapOf(
                    "role" to if (makeAdmin) UserRole.ADMIN.name else UserRole.TEKNISI.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "admins/$docId")
            Result.failure(e)
        }
    }
}
