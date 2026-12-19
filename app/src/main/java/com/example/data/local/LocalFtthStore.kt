package com.example.data.local

import android.content.Context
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

object LocalAuthHasher {
    fun hashPassword(salt: String, password: String): String {
        val input = "$salt:$password".toByteArray(Charsets.UTF_8)
        val digest = MessageDigest.getInstance("SHA-256").digest(input)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun randomSalt(): String {
        val bytes = ByteArray(12)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun verify(salt: String, expectedHash: String, candidatePassword: String): Boolean {
        if (salt.isBlank() || expectedHash.isBlank()) return false
        val actual = hashPassword(salt, candidatePassword)
        return MessageDigest.isEqual(
            actual.toByteArray(Charsets.UTF_8),
            expectedHash.toByteArray(Charsets.UTF_8)
        )
    }
}

class LocalFtthStore(context: Context) {
    private val storeFile = File(context.applicationContext.filesDir, STORE_FILE_NAME)
    private val lock = Any()

    private val _appSettings = MutableStateFlow(defaultAppSettings())
    val appSettings: StateFlow<AppSettings> = _appSettings.asStateFlow()

    private val _categories = MutableStateFlow(DefaultFtthCatalog.defaultCategories)
    val categories: StateFlow<List<PhotoCategory>> = _categories.asStateFlow()

    private val _roster = MutableStateFlow<List<RosterEntry>>(emptyList())
    val roster: StateFlow<List<RosterEntry>> = _roster.asStateFlow()

    private val _accounts = MutableStateFlow<List<TechnicianProfile>>(defaultAccounts())
    val accounts: StateFlow<List<TechnicianProfile>> = _accounts.asStateFlow()

    private val _attendances = MutableStateFlow<List<AttendanceRecord>>(emptyList())
    val attendances: StateFlow<List<AttendanceRecord>> = _attendances.asStateFlow()

    private val _photos = MutableStateFlow<List<PhotoRecord>>(emptyList())
    val photos: StateFlow<List<PhotoRecord>> = _photos.asStateFlow()

    init {
        loadFromDisk()
    }

    fun seatsSnapshot(): List<SeatSlot> = _accounts.value.map { acc ->
        SeatSlot(
            id = acc.seatNumber,
            seatNumber = acc.seatNumber,
            uid = acc.userId,
            fullName = acc.fullName,
            email = acc.userId
        )
    }

    fun authenticate(usernameRaw: String, passwordRaw: String): Result<TechnicianProfile> {
        val username = usernameRaw.trim().lowercase()
        if (username.isBlank() || passwordRaw.isEmpty()) {
            return Result.failure(IllegalArgumentException("Username dan password wajib diisi"))
        }
        val account = _accounts.value.firstOrNull { it.userId.equals(username, ignoreCase = true) }
            ?: return Result.failure(IllegalArgumentException("Username '$username' tidak terdaftar"))

        if (!LocalAuthHasher.verify(account.passwordSalt, account.passwordHash, passwordRaw)) {
            return Result.failure(IllegalArgumentException("Password salah untuk akun '$username'"))
        }
        if (!account.active && account.role != UserRole.ADMIN.name) {
            return Result.failure(IllegalStateException("Akun '$username' sedang dinonaktifkan oleh Admin"))
        }

        val nowText = ImageWatermarkUtils.nowTimestampDisplay()
        val updated = account.copy(lastLoginText = nowText)
        synchronized(lock) {
            _accounts.value = _accounts.value.map { if (it.userId == updated.userId) updated else it }
            persistLocked()
        }
        return Result.success(updated)
    }

    fun findAccount(username: String): TechnicianProfile? {
        val key = username.trim().lowercase()
        return _accounts.value.firstOrNull { it.userId.equals(key, ignoreCase = true) }
    }

    suspend fun saveAppSettings(settings: AppSettings) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            _appSettings.value = settings
            persistLocked()
        }
    }

    suspend fun saveCategory(category: PhotoCategory, isNew: Boolean) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val current = _categories.value.toMutableList()
            val clean = if (isNew || category.id.isBlank()) {
                category.copy(id = "cat_${UUID.randomUUID().toString().take(8)}")
            } else {
                category
            }
            val existingIdx = current.indexOfFirst { it.id == clean.id }
            if (existingIdx >= 0) {
                current[existingIdx] = clean
            } else {
                current.add(clean)
            }
            _categories.value = current.sortedBy { it.sortOrder }
            persistLocked()
        }
    }

    suspend fun deleteCategory(categoryId: String) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            _categories.value = _categories.value.filterNot { it.id == categoryId }
            persistLocked()
        }
    }

    suspend fun resetDefaultCategories() = withContext(Dispatchers.IO) {
        synchronized(lock) {
            _categories.value = DefaultFtthCatalog.defaultCategories
            persistLocked()
        }
    }

    suspend fun addRosterEntry(name: String, team: String) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val entry = RosterEntry(
                id = "rst_${UUID.randomUUID().toString().take(8)}",
                name = name.trim(),
                team = team.trim().ifBlank { "Tim FTTH" },
                active = true
            )
            _roster.value = _roster.value + entry
            persistLocked()
        }
    }

    suspend fun toggleRoster(entryId: String, active: Boolean) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            _roster.value = _roster.value.map { if (it.id == entryId) it.copy(active = active) else it }
            persistLocked()
        }
    }

    suspend fun deleteRoster(entryId: String) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            _roster.value = _roster.value.filterNot { it.id == entryId }
            persistLocked()
        }
    }

    suspend fun setAccountActive(username: String, active: Boolean) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            _accounts.value = _accounts.value.map { acc ->
                if (acc.userId == username && acc.userId != ADMIN_USERNAME) acc.copy(active = active) else acc
            }
            persistLocked()
        }
    }

    suspend fun setAccountAdmin(username: String, makeAdmin: Boolean) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            _accounts.value = _accounts.value.map { acc ->
                if (acc.userId == username && acc.userId != ADMIN_USERNAME) {
                    acc.copy(role = if (makeAdmin) UserRole.ADMIN.name else UserRole.TEKNISI.name)
                } else acc
            }
            persistLocked()
        }
    }

    suspend fun updateAccountDisplayInfo(
        username: String,
        fullName: String,
        team: String,
        phone: String
    ) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            _accounts.value = _accounts.value.map { acc ->
                if (acc.userId == username) {
                    acc.copy(
                        fullName = fullName.trim().ifBlank { acc.fullName },
                        team = team.trim().ifBlank { acc.team },
                        phone = phone.trim()
                    )
                } else acc
            }
            persistLocked()
        }
    }

    suspend fun resetAccountPassword(username: String, newPassword: String) = withContext(Dispatchers.IO) {
        if (newPassword.length < 4) return@withContext
        synchronized(lock) {
            val newSalt = LocalAuthHasher.randomSalt()
            val newHash = LocalAuthHasher.hashPassword(newSalt, newPassword)
            _accounts.value = _accounts.value.map { acc ->
                if (acc.userId == username) {
                    acc.copy(passwordSalt = newSalt, passwordHash = newHash)
                } else acc
            }
            persistLocked()
        }
    }

    suspend fun saveAttendance(record: AttendanceRecord): AttendanceRecord = withContext(Dispatchers.IO) {
        val clean = record.copy(id = "${record.userId}_${record.dateKey}")
        synchronized(lock) {
            val filtered = _attendances.value.filterNot { it.id == clean.id }
            _attendances.value = listOf(clean) + filtered
            persistLocked()
        }
        clean
    }

    suspend fun updateAttendanceUploadStatus(
        recordId: String,
        status: UploadStatus,
        remotePath: String?,
        folderPath: String,
        webUrl: String?
    ) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            _attendances.value = _attendances.value.map { rec ->
                if (rec.id == recordId) {
                    rec.copy(
                        uploadStatus = status.name,
                        driveFileId = remotePath,
                        driveFolderPath = folderPath,
                        driveWebLink = webUrl
                    )
                } else rec
            }
            persistLocked()
        }
    }

    suspend fun createPhotoRecord(record: PhotoRecord): PhotoRecord = withContext(Dispatchers.IO) {
        val clean = record.copy(id = "ph_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}")
        synchronized(lock) {
            _photos.value = listOf(clean) + _photos.value
            persistLocked()
        }
        clean
    }

    suspend fun updatePhotoUploadStatus(
        recordId: String,
        status: UploadStatus,
        remotePath: String?,
        folderPath: String,
        webUrl: String?
    ) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            _photos.value = _photos.value.map { rec ->
                if (rec.id == recordId) {
                    rec.copy(
                        uploadStatus = status.name,
                        driveFileId = remotePath,
                        driveFolderPath = folderPath,
                        driveWebLink = webUrl
                    )
                } else rec
            }
            persistLocked()
        }
    }

    suspend fun deletePhotoRecord(recordId: String) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            _photos.value = _photos.value.filterNot { it.id == recordId }
            persistLocked()
        }
    }

    fun exportSharedConfigJson(): String = synchronized(lock) {
        JSONObject().apply {
            put("settings", settingsToJson(_appSettings.value))
            put("categories", JSONArray().apply {
                _categories.value.forEach { put(categoryToJson(it)) }
            })
            put("roster", JSONArray().apply {
                _roster.value.forEach { put(rosterToJson(it)) }
            })
            put("accounts", JSONArray().apply {
                _accounts.value.forEach { put(accountToJson(it)) }
            })
        }.toString(2)
    }

    suspend fun applySharedConfigJson(rawJson: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val root = JSONObject(rawJson)
            synchronized(lock) {
                root.optJSONObject("settings")?.let { s ->
                    val current = _appSettings.value
                    _appSettings.value = jsonToSettings(s).copy(
                        casaOsUrl = current.casaOsUrl.ifBlank { s.optString("casaOsUrl") },
                        casaOsUsername = current.casaOsUsername.ifBlank { s.optString("casaOsUsername") }
                    )
                }
                root.optJSONArray("categories")?.let { arr ->
                    val list = mutableListOf<PhotoCategory>()
                    for (i in 0 until arr.length()) {
                        list.add(jsonToCategory(arr.getJSONObject(i)))
                    }
                    if (list.isNotEmpty()) {
                        _categories.value = list.sortedBy { it.sortOrder }
                    }
                }
                root.optJSONArray("roster")?.let { arr ->
                    val list = mutableListOf<RosterEntry>()
                    for (i in 0 until arr.length()) {
                        list.add(jsonToRoster(arr.getJSONObject(i)))
                    }
                    _roster.value = list
                }
                root.optJSONArray("accounts")?.let { arr ->
                    val remoteMap = mutableMapOf<String, TechnicianProfile>()
                    for (i in 0 until arr.length()) {
                        val acc = jsonToAccount(arr.getJSONObject(i))
                        remoteMap[acc.userId] = acc
                    }
                    if (remoteMap.isNotEmpty()) {
                        _accounts.value = _accounts.value.map { local ->
                            remoteMap[local.userId]?.let { remote ->
                                local.copy(
                                    fullName = remote.fullName.ifBlank { local.fullName },
                                    team = remote.team.ifBlank { local.team },
                                    phone = remote.phone,
                                    role = if (local.userId == ADMIN_USERNAME) UserRole.ADMIN.name else remote.role,
                                    active = if (local.userId == ADMIN_USERNAME) true else remote.active,
                                    passwordSalt = remote.passwordSalt.ifBlank { local.passwordSalt },
                                    passwordHash = remote.passwordHash.ifBlank { local.passwordHash }
                                )
                            } ?: local
                        }
                    }
                }
                persistLocked()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun loadFromDisk() {
        if (!storeFile.exists()) {
            synchronized(lock) { persistLocked() }
            return
        }
        try {
            val root = JSONObject(storeFile.readText(Charsets.UTF_8))
            synchronized(lock) {
                root.optJSONObject("settings")?.let { _appSettings.value = jsonToSettings(it) }
                root.optJSONArray("categories")?.let { arr ->
                    val list = (0 until arr.length()).map { jsonToCategory(arr.getJSONObject(it)) }
                    if (list.isNotEmpty()) _categories.value = list.sortedBy { it.sortOrder }
                }
                root.optJSONArray("roster")?.let { arr ->
                    _roster.value = (0 until arr.length()).map { jsonToRoster(arr.getJSONObject(it)) }
                }
                root.optJSONArray("accounts")?.let { arr ->
                    val saved = (0 until arr.length()).map { jsonToAccount(arr.getJSONObject(it)) }
                        .associateBy { it.userId }
                    _accounts.value = defaultAccounts().map { seed ->
                        saved[seed.userId]?.let { existing ->
                            existing.copy(
                                passwordSalt = existing.passwordSalt.ifBlank { seed.passwordSalt },
                                passwordHash = existing.passwordHash.ifBlank { seed.passwordHash },
                                role = if (seed.userId == ADMIN_USERNAME) UserRole.ADMIN.name else existing.role,
                                active = if (seed.userId == ADMIN_USERNAME) true else existing.active
                            )
                        } ?: seed
                    }
                }
                root.optJSONArray("attendances")?.let { arr ->
                    _attendances.value = (0 until arr.length()).map { jsonToAttendance(arr.getJSONObject(it)) }
                }
                root.optJSONArray("photos")?.let { arr ->
                    _photos.value = (0 until arr.length()).map { jsonToPhoto(arr.getJSONObject(it)) }
                }
            }
        } catch (_: Exception) {
            synchronized(lock) {
                _accounts.value = defaultAccounts()
                persistLocked()
            }
        }
    }

    private fun persistLocked() {
        val root = JSONObject().apply {
            put("settings", settingsToJson(_appSettings.value))
            put("categories", JSONArray().apply { _categories.value.forEach { put(categoryToJson(it)) } })
            put("roster", JSONArray().apply { _roster.value.forEach { put(rosterToJson(it)) } })
            put("accounts", JSONArray().apply { _accounts.value.forEach { put(accountToJson(it)) } })
            put("attendances", JSONArray().apply { _attendances.value.forEach { put(attendanceToJson(it)) } })
            put("photos", JSONArray().apply { _photos.value.forEach { put(photoToJson(it)) } })
        }
        val tmp = File(storeFile.parentFile, "${STORE_FILE_NAME}.tmp")
        tmp.writeText(root.toString(), Charsets.UTF_8)
        tmp.renameTo(storeFile)
    }

    private fun settingsToJson(s: AppSettings): JSONObject = JSONObject().apply {
        put("appTitle", s.appTitle)
        put("subtitle", s.subtitle)
        put("driveRootFolderName", s.driveRootFolderName)
        put("driveParentFolderId", s.driveParentFolderId)
        put("casaOsUrl", s.casaOsUrl)
        put("casaOsUsername", s.casaOsUsername)
        put("maxUsers", s.maxUsers)
        put("requireSelfieCheckIn", s.requireSelfieCheckIn)
    }

    private fun jsonToSettings(o: JSONObject): AppSettings = AppSettings(
        id = "global",
        appTitle = o.optString("appTitle", "Collect Data Foto FTTH"),
        subtitle = o.optString("subtitle", "by mas jarot v1"),
        driveRootFolderName = o.optString("driveRootFolderName", "Collect Data Foto FTTH"),
        driveParentFolderId = o.optString("driveParentFolderId", "/DATA/Collect Data Foto FTTH"),
        casaOsUrl = o.optString("casaOsUrl", ""),
        casaOsUsername = o.optString("casaOsUsername", ""),
        maxUsers = o.optLong("maxUsers", 13L),
        requireSelfieCheckIn = o.optBoolean("requireSelfieCheckIn", true)
    )

    private fun categoryToJson(c: PhotoCategory): JSONObject = JSONObject().apply {
        put("id", c.id)
        put("code", c.code)
        put("title", c.title)
        put("driveFolderName", c.driveFolderName)
        put("requiresAssetId", c.requiresAssetId)
        put("assetIdLabel", c.assetIdLabel)
        put("sortOrder", c.sortOrder)
        put("active", c.active)
        put("items", JSONArray(c.items))
        put("itemDescriptions", JSONObject().apply {
            c.itemDescriptions.forEach { (k, v) -> put(k, v) }
        })
    }

    private fun jsonToCategory(o: JSONObject): PhotoCategory {
        val itemsArr = o.optJSONArray("items")
        val items = mutableListOf<String>()
        if (itemsArr != null) {
            for (i in 0 until itemsArr.length()) {
                val t = itemsArr.optString(i).trim()
                if (t.isNotBlank()) items.add(t)
            }
        }
        val descObj = o.optJSONObject("itemDescriptions")
        val descMap = mutableMapOf<String, String>()
        if (descObj != null) {
            val keys = descObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = descObj.optString(k).trim()
                if (v.isNotBlank()) descMap[k] = v
            }
        }
        return PhotoCategory(
            id = o.optString("id"),
            code = o.optString("code"),
            title = o.optString("title"),
            driveFolderName = o.optString("driveFolderName"),
            requiresAssetId = o.optBoolean("requiresAssetId", false),
            assetIdLabel = o.optString("assetIdLabel", ""),
            sortOrder = o.optLong("sortOrder", 0L),
            active = o.optBoolean("active", true),
            items = items,
            itemDescriptions = descMap
        )
    }

    private fun rosterToJson(r: RosterEntry): JSONObject = JSONObject().apply {
        put("id", r.id)
        put("name", r.name)
        put("team", r.team)
        put("active", r.active)
    }

    private fun jsonToRoster(o: JSONObject): RosterEntry = RosterEntry(
        id = o.optString("id"),
        name = o.optString("name"),
        team = o.optString("team"),
        active = o.optBoolean("active", true)
    )

    private fun accountToJson(a: TechnicianProfile): JSONObject = JSONObject().apply {
        put("userId", a.userId)
        put("email", a.email)
        put("fullName", a.fullName)
        put("techCode", a.techCode)
        put("phone", a.phone)
        put("team", a.team)
        put("seatNumber", a.seatNumber)
        put("role", a.role)
        put("active", a.active)
        put("driveAccessGranted", a.driveAccessGranted)
        put("driveFolderUrl", a.driveFolderUrl)
        put("lastLoginText", a.lastLoginText)
        put("passwordSalt", a.passwordSalt)
        put("passwordHash", a.passwordHash)
    }

    private fun jsonToAccount(o: JSONObject): TechnicianProfile = TechnicianProfile(
        id = o.optString("userId"),
        userId = o.optString("userId"),
        email = o.optString("email"),
        fullName = o.optString("fullName"),
        techCode = o.optString("techCode"),
        phone = o.optString("phone"),
        team = o.optString("team"),
        seatNumber = o.optString("seatNumber", "1"),
        role = o.optString("role", UserRole.TEKNISI.name),
        active = o.optBoolean("active", true),
        driveAccessGranted = o.optBoolean("driveAccessGranted", true),
        driveFolderUrl = o.optString("driveFolderUrl", ""),
        lastLoginText = o.optString("lastLoginText", ""),
        passwordSalt = o.optString("passwordSalt", ""),
        passwordHash = o.optString("passwordHash", "")
    )

    private fun attendanceToJson(a: AttendanceRecord): JSONObject = JSONObject().apply {
        put("id", a.id)
        put("userId", a.userId)
        put("technicianName", a.technicianName)
        put("googleEmail", a.googleEmail)
        put("workLocation", a.workLocation)
        put("dateKey", a.dateKey)
        put("latitude", a.latitude)
        put("longitude", a.longitude)
        put("driveFileId", a.driveFileId.orEmpty())
        put("driveFolderPath", a.driveFolderPath)
        put("driveWebLink", a.driveWebLink.orEmpty())
        put("localPath", a.localPath)
        put("uploadStatus", a.uploadStatus)
        put("capturedAtText", a.capturedAtText)
    }

    private fun jsonToAttendance(o: JSONObject): AttendanceRecord = AttendanceRecord(
        id = o.optString("id"),
        userId = o.optString("userId"),
        technicianName = o.optString("technicianName"),
        googleEmail = o.optString("googleEmail"),
        workLocation = o.optString("workLocation"),
        dateKey = o.optString("dateKey"),
        latitude = o.optDouble("latitude", 0.0),
        longitude = o.optDouble("longitude", 0.0),
        driveFileId = o.optString("driveFileId").takeIf { it.isNotBlank() },
        driveFolderPath = o.optString("driveFolderPath"),
        driveWebLink = o.optString("driveWebLink").takeIf { it.isNotBlank() },
        localPath = o.optString("localPath"),
        uploadStatus = o.optString("uploadStatus", UploadStatus.PENDING.name),
        capturedAtText = o.optString("capturedAtText")
    )

    private fun photoToJson(p: PhotoRecord): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("userId", p.userId)
        put("technicianName", p.technicianName)
        put("googleEmail", p.googleEmail)
        put("workLocation", p.workLocation)
        put("categoryCode", p.categoryCode)
        put("categoryTitle", p.categoryTitle)
        put("assetId", p.assetId)
        put("itemTitle", p.itemTitle)
        put("driveFolderPath", p.driveFolderPath)
        put("driveFileId", p.driveFileId.orEmpty())
        put("driveWebLink", p.driveWebLink.orEmpty())
        put("localPath", p.localPath)
        put("uploadStatus", p.uploadStatus)
        put("latitude", p.latitude)
        put("longitude", p.longitude)
        put("capturedAtText", p.capturedAtText)
    }

    private fun jsonToPhoto(o: JSONObject): PhotoRecord = PhotoRecord(
        id = o.optString("id"),
        userId = o.optString("userId"),
        technicianName = o.optString("technicianName"),
        googleEmail = o.optString("googleEmail"),
        workLocation = o.optString("workLocation"),
        categoryCode = o.optString("categoryCode"),
        categoryTitle = o.optString("categoryTitle"),
        assetId = o.optString("assetId"),
        itemTitle = o.optString("itemTitle"),
        driveFolderPath = o.optString("driveFolderPath"),
        driveFileId = o.optString("driveFileId").takeIf { it.isNotBlank() },
        driveWebLink = o.optString("driveWebLink").takeIf { it.isNotBlank() },
        localPath = o.optString("localPath"),
        uploadStatus = o.optString("uploadStatus", UploadStatus.PENDING.name),
        latitude = o.optDouble("latitude", 0.0),
        longitude = o.optDouble("longitude", 0.0),
        capturedAtText = o.optString("capturedAtText")
    )

    companion object {
        const val STORE_FILE_NAME = "ftth_local_store.json"
        const val ADMIN_USERNAME = "admin"

        fun defaultAppSettings(): AppSettings = AppSettings(
            id = "global",
            appTitle = "Collect Data Foto FTTH",
            subtitle = "by mas jarot v1",
            driveRootFolderName = "Collect Data Foto FTTH",
            driveParentFolderId = "/DATA/Collect Data Foto FTTH",
            maxUsers = 13L,
            requireSelfieCheckIn = true
        )

        /**
         * Pre-seeded 13 accounts (1 Admin + 12 Teknisi) using pre-computed salted SHA-256 digests
         * so no plaintext passwords appear in source code or on-disk JSON.
         */
        fun defaultAccounts(): List<TechnicianProfile> = listOf(
            TechnicianProfile(
                id = "admin",
                userId = "admin",
                email = "admin@ftth.local",
                fullName = "Admin Mas Jarot",
                techCode = "ADM-01",
                team = "Pusat",
                seatNumber = "1",
                role = UserRole.ADMIN.name,
                active = true,
                driveAccessGranted = true,
                passwordSalt = "ftth-slot-01-admin",
                passwordHash = "dd112b75e2d5803aa97908d74b7e4b83ae1095a115f09aadbb0d248aa091dc6e"
            ),
            seedTech(2, "teknisi01", "Teknisi 01", "TKN-01", "ftth-slot-02-teknisi01", "ecec37b63469b9c1ce50e08970aa4b6c173d51d18e3968994c1fc255dff262ce"),
            seedTech(3, "teknisi02", "Teknisi 02", "TKN-02", "ftth-slot-03-teknisi02", "a2e9098c922fb1abe034f505993508268e754aeb3e7745266a819c2cb69b497e"),
            seedTech(4, "teknisi03", "Teknisi 03", "TKN-03", "ftth-slot-04-teknisi03", "0c289516f43150a6c4def63416714eb603e6716de030fc731f84ce7d3e87ad9d"),
            seedTech(5, "teknisi04", "Teknisi 04", "TKN-04", "ftth-slot-05-teknisi04", "cfc28b9b8a3df42eedcbb5885c418bbcbd6633ead42f08b6f97b831c7d03080d"),
            seedTech(6, "teknisi05", "Teknisi 05", "TKN-05", "ftth-slot-06-teknisi05", "5d4e72fbbba26380ec695e9af93bfb411b02306655648b8ce7f96d1036b08778"),
            seedTech(7, "teknisi06", "Teknisi 06", "TKN-06", "ftth-slot-07-teknisi06", "1dfd4658c220fbeea6c19be2e1b2cb0dd7f607b143b1d995e488565e060d16e6"),
            seedTech(8, "teknisi07", "Teknisi 07", "TKN-07", "ftth-slot-08-teknisi07", "8c873ace3888d76a143d41a1391462ac2dc5a91b38816c093c33487d676ad0a"),
            seedTech(9, "teknisi08", "Teknisi 08", "TKN-08", "ftth-slot-09-teknisi08", "0f8a246ed9dde9c31e24a294310d2dc139477a1a78473d0bac8bbf4aa6249caa"),
            seedTech(10, "teknisi09", "Teknisi 09", "TKN-09", "ftth-slot-10-teknisi09", "75e58585fb4903b2c9940885c5ca9923afc872cc368c26d7c3d4e50d8979afaa"),
            seedTech(11, "teknisi10", "Teknisi 10", "TKN-10", "ftth-slot-11-teknisi10", "a8e17b366c1d32aa0e3e67dfbdab43b5a303370364439ac5f79956161e204af5"),
            seedTech(12, "teknisi11", "Teknisi 11", "TKN-11", "ftth-slot-12-teknisi11", "b88c95eee61d425a63387fcaab2d2ea22eee66dfb9ab8dff4ee26cc1b3b34e3c"),
            seedTech(13, "teknisi12", "Teknisi 12", "TKN-12", "ftth-slot-13-teknisi12", "b70f0616b537a1db8dca45b1aa370a453c45b75ea59fd3ea6e084c161e67b82b")
        )

        private fun seedTech(
            slot: Int,
            username: String,
            name: String,
            code: String,
            salt: String,
            hash: String
        ): TechnicianProfile = TechnicianProfile(
            id = username,
            userId = username,
            email = "$username@ftth.local",
            fullName = name,
            techCode = code,
            team = "Tim FTTH",
            seatNumber = slot.toString(),
            role = UserRole.TEKNISI.name,
            active = true,
            driveAccessGranted = true,
            passwordSalt = salt,
            passwordHash = hash
        )
    }
}
