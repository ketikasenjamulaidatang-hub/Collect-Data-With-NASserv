package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.LocalFtthStore
import com.example.data.model.AppSettings
import com.example.data.model.AttendanceRecord
import com.example.data.model.CasaOsConfig
import com.example.data.model.PhotoCategory
import com.example.data.model.PhotoRecord
import com.example.data.model.RosterEntry
import com.example.data.model.SeatSlot
import com.example.data.model.TechnicianProfile
import com.example.data.model.UploadStatus
import com.example.data.model.UserRole
import com.example.data.nas.CasaOsService
import com.example.data.preferences.AppPreferences
import com.example.util.GeoPoint
import com.example.util.ImageWatermarkUtils
import com.example.util.LocationHelper
import com.example.util.WatermarkMetadata
import com.example.util.WeatherHelper
import com.example.util.WeatherInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class CameraCaptureRequest(
    val isSelfieAttendance: Boolean,
    val category: PhotoCategory? = null,
    val assetId: String = "",
    val itemTitle: String = ""
)

data class AdminTechAlert(
    val uid: String,
    val fullName: String,
    val email: String,
    val seatNumber: String,
    val eventLabel: String,
    val active: Boolean,
    val driveAccessGranted: Boolean
)

class FtthViewModel(
    private val appContext: Context,
    private val store: LocalFtthStore,
    private val casaOsService: CasaOsService,
    val currentUserId: String
) : ViewModel() {

    private companion object {
        const val TAG = "FtthViewModel"
        const val STOP_TIMEOUT_MS = 5000L
    }

    val profileState: StateFlow<UiState<TechnicianProfile?>> =
        store.accounts
            .map<List<TechnicianProfile>, UiState<TechnicianProfile?>> { list ->
                val found = list.firstOrNull { it.userId.equals(currentUserId, ignoreCase = true) }
                UiState.Success(found)
            }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                UiState.Success(store.findAccount(currentUserId))
            )

    val isAdmin: StateFlow<Boolean> =
        store.accounts
            .map { list ->
                val acc = list.firstOrNull { it.userId.equals(currentUserId, ignoreCase = true) }
                acc?.role == UserRole.ADMIN.name || currentUserId.equals(LocalFtthStore.ADMIN_USERNAME, ignoreCase = true)
            }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                currentUserId.equals(LocalFtthStore.ADMIN_USERNAME, ignoreCase = true)
            )

    val appSettings: StateFlow<AppSettings> = store.appSettings

    val activeCategories: StateFlow<List<PhotoCategory>> =
        store.categories
            .map { list -> list.filter { it.active } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), store.categories.value)

    val adminCategories: StateFlow<List<PhotoCategory>> = store.categories

    val activeRoster: StateFlow<List<RosterEntry>> =
        store.roster
            .map { list -> list.filter { it.active } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val adminRoster: StateFlow<List<RosterEntry>> = store.roster

    val adminTechnicians: StateFlow<List<TechnicianProfile>> = store.accounts

    val adminSeats: StateFlow<List<SeatSlot>> =
        store.accounts
            .map { list ->
                list.map { acc ->
                    SeatSlot(
                        id = acc.seatNumber,
                        seatNumber = acc.seatNumber,
                        uid = acc.userId,
                        fullName = acc.fullName,
                        email = acc.userId
                    )
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), store.seatsSnapshot())

    val todayAttendance: StateFlow<AttendanceRecord?> =
        store.attendances
            .map { list ->
                val today = ImageWatermarkUtils.todayDateKey()
                list.firstOrNull { it.userId == currentUserId && it.dateKey == today }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val userPhotos: StateFlow<List<PhotoRecord>> =
        store.photos
            .map { list ->
                if (isAdmin.value) list else list.filter { it.userId == currentUserId }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val _casaOsConfig = MutableStateFlow(CasaOsConfig())
    val casaOsConfig: StateFlow<CasaOsConfig> = _casaOsConfig.asStateFlow()

    private val _isCasaOsConnected = MutableStateFlow(false)
    val isCasaOsConnected: StateFlow<Boolean> = _isCasaOsConnected.asStateFlow()

    private val _casaOsStatusMessage = MutableStateFlow<String?>(null)
    val casaOsStatusMessage: StateFlow<String?> = _casaOsStatusMessage.asStateFlow()

    private val _selectedTechnicianName = MutableStateFlow(
        store.findAccount(currentUserId)?.fullName ?: currentUserId
    )
    val selectedTechnicianName: StateFlow<String> = _selectedTechnicianName.asStateFlow()

    private val _workLocation = MutableStateFlow("")
    val workLocation: StateFlow<String> = _workLocation.asStateFlow()

    private val _selectedCategoryId = MutableStateFlow(store.categories.value.firstOrNull()?.id.orEmpty())
    val selectedCategoryId: StateFlow<String> = _selectedCategoryId.asStateFlow()

    private val _assetIdInputs = MutableStateFlow<Map<String, String>>(emptyMap())
    val assetIdInputs: StateFlow<Map<String, String>> = _assetIdInputs.asStateFlow()

    private val _currentGeo = MutableStateFlow(GeoPoint())
    val currentGeo: StateFlow<GeoPoint> = _currentGeo.asStateFlow()

    private val _currentWeather = MutableStateFlow<WeatherInfo?>(null)
    val currentWeather: StateFlow<WeatherInfo?> = _currentWeather.asStateFlow()

    private var lastWeatherFetchMillis: Long = 0L
    private var isFetchingWeather: Boolean = false

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _pendingCameraRequest = MutableStateFlow<CameraCaptureRequest?>(null)
    val pendingCameraRequest: StateFlow<CameraCaptureRequest?> = _pendingCameraRequest.asStateFlow()

    private val _adminTechAlerts = MutableStateFlow<List<AdminTechAlert>>(emptyList())
    val adminTechAlerts: StateFlow<List<AdminTechAlert>> = _adminTechAlerts.asStateFlow()

    private val _adminNotificationEvents = MutableSharedFlow<AdminTechAlert>(extraBufferCapacity = 16)
    val adminNotificationEvents: SharedFlow<AdminTechAlert> = _adminNotificationEvents.asSharedFlow()

    private var autoCheckedConfig = false

    init {
        viewModelScope.launch {
            AppPreferences.observeCasaOsConfig(appContext).collect { cfg ->
                _casaOsConfig.value = cfg
                if (cfg.isConfigured && !autoCheckedConfig) {
                    autoCheckedConfig = true
                    verifyAndSyncOnStartup(cfg)
                } else if (!cfg.isConfigured) {
                    _isCasaOsConnected.value = false
                    _casaOsStatusMessage.value = "Server CasaOS belum diatur"
                }
            }
        }
    }

    private fun verifyAndSyncOnStartup(config: CasaOsConfig) {
        viewModelScope.launch {
            val res = casaOsService.verifyConnection(config)
            res.onSuccess { msg ->
                _isCasaOsConnected.value = true
                _casaOsStatusMessage.value = msg
                // Pull latest categories/descriptions/roster/accounts from CasaOS
                pullConfigFromCasaOsSilent(config)
                // Record login timestamp marker on CasaOS for Admin visibility
                val loginJson = JSONObject().apply {
                    put("username", currentUserId)
                    put("fullName", _selectedTechnicianName.value)
                    put("loginAt", ImageWatermarkUtils.nowTimestampDisplay())
                }.toString()
                casaOsService.uploadJsonConfig(
                    config = config,
                    subFolderSegments = listOf(CasaOsService.LOGS_FOLDER_NAME),
                    fileName = "${currentUserId}_login.json",
                    jsonContent = loginJson
                )
                retryAllPendingUploads()
            }.onFailure { err ->
                _isCasaOsConnected.value = false
                _casaOsStatusMessage.value = err.localizedMessage ?: "Gagal terhubung ke CasaOS"
            }
        }
    }

    private suspend fun pullConfigFromCasaOsSilent(config: CasaOsConfig) {
        val dl = casaOsService.downloadJsonConfig(
            config = config,
            subFolderSegments = listOf(CasaOsService.CONFIG_FOLDER_NAME),
            fileName = CasaOsService.CONFIG_FILE_NAME
        )
        dl.onSuccess { raw ->
            store.applySharedConfigJson(raw)
        }
    }

    private suspend fun pushConfigToCasaOsSilent() {
        val cfg = _casaOsConfig.value
        if (!isAdmin.value || !cfg.isConfigured) return
        val json = store.exportSharedConfigJson()
        casaOsService.uploadJsonConfig(
            config = cfg,
            subFolderSegments = listOf(CasaOsService.CONFIG_FOLDER_NAME),
            fileName = CasaOsService.CONFIG_FILE_NAME,
            jsonContent = json
        )
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun setSelectedTechnicianName(name: String) {
        _selectedTechnicianName.value = name
    }

    fun setWorkLocation(location: String) {
        _workLocation.value = location
    }

    fun setSelectedCategoryId(categoryId: String) {
        _selectedCategoryId.value = categoryId
    }

    fun setAssetIdForCategory(categoryId: String, assetId: String) {
        _assetIdInputs.value = _assetIdInputs.value.toMutableMap().apply {
            put(categoryId, assetId.uppercase())
        }
    }

    fun advanceToNextAssetId(categoryId: String) {
        _assetIdInputs.value = _assetIdInputs.value.toMutableMap().apply {
            put(categoryId, "")
        }
        _snackbarMessage.value = "Silakan input ID baru untuk dokumentasi berikutnya"
    }

    fun openCamera(request: CameraCaptureRequest) {
        _pendingCameraRequest.value = request
    }

    fun closeCamera() {
        _pendingCameraRequest.value = null
    }

    fun updateCurrentGeo(geo: GeoPoint) {
        if (geo.latitude != 0.0 || geo.longitude != 0.0) {
            _currentGeo.value = geo
            maybeFetchWeather(geo.latitude, geo.longitude)
        }
    }

    fun refreshGpsLocation(context: Context) {
        viewModelScope.launch {
            val geo = LocationHelper.getCurrentLocation(context)
            _currentGeo.value = geo
            if (geo.latitude != 0.0 || geo.longitude != 0.0) {
                maybeFetchWeather(geo.latitude, geo.longitude, force = true)
            }
        }
    }

    private fun maybeFetchWeather(latitude: Double, longitude: Double, force: Boolean = false) {
        if (latitude == 0.0 && longitude == 0.0) return
        if (isFetchingWeather) return
        val existing = _currentWeather.value
        val now = System.currentTimeMillis()
        val stale = (now - lastWeatherFetchMillis) >= 10 * 60 * 1000L
        val movedFar = existing == null ||
            LocationHelper.distanceMeters(existing.latitude, existing.longitude, latitude, longitude) >= 500f
        if (!force && !stale && !movedFar) return

        isFetchingWeather = true
        viewModelScope.launch {
            try {
                val info = WeatherHelper.fetchCurrentWeather(latitude, longitude)
                if (info != null) {
                    _currentWeather.value = info
                    lastWeatherFetchMillis = System.currentTimeMillis()
                }
            } finally {
                isFetchingWeather = false
            }
        }
    }

    fun saveAndTestCasaOsConfig(config: CasaOsConfig, pushConfigIfAdmin: Boolean = false) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val cleanUrl = casaOsService.normalizeAndValidateBaseUrl(config.serverUrl)
                val cleanRoot = casaOsService.normalizeRootPath(config.rootPath)
                val normalized = config.copy(
                    serverUrl = cleanUrl,
                    username = config.username.trim(),
                    rootPath = cleanRoot
                )
                AppPreferences.setCasaOsConfig(appContext, normalized)
                _casaOsConfig.value = normalized
                store.saveAppSettings(
                    store.appSettings.value.copy(
                        casaOsUrl = cleanUrl,
                        casaOsUsername = normalized.username,
                        driveParentFolderId = cleanRoot
                    )
                )

                val res = casaOsService.verifyConnection(normalized)
                res.onSuccess { msg ->
                    _isCasaOsConnected.value = true
                    _casaOsStatusMessage.value = msg
                    if (pushConfigIfAdmin && isAdmin.value) {
                        val syncRes = casaOsService.uploadJsonConfig(
                            config = normalized,
                            subFolderSegments = listOf(CasaOsService.CONFIG_FOLDER_NAME),
                            fileName = CasaOsService.CONFIG_FILE_NAME,
                            jsonContent = store.exportSharedConfigJson()
                        )
                        _snackbarMessage.value = if (syncRes.isSuccess) {
                            "CasaOS terhubung & konfigurasi kategori tersinkron!"
                        } else {
                            "CasaOS terhubung! Folder: $cleanRoot"
                        }
                    } else {
                        pullConfigFromCasaOsSilent(normalized)
                        _snackbarMessage.value = msg
                    }
                    retryAllPendingUploads()
                }.onFailure { err ->
                    _isCasaOsConnected.value = false
                    val msg = err.localizedMessage ?: "Gagal terhubung ke CasaOS"
                    _casaOsStatusMessage.value = msg
                    _snackbarMessage.value = "Koneksi CasaOS gagal: $msg"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _isCasaOsConnected.value = false
                _snackbarMessage.value = e.localizedMessage ?: "URL CasaOS tidak valid"
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun testCasaOsConnection(config: CasaOsConfig = _casaOsConfig.value) {
        saveAndTestCasaOsConfig(config, pushConfigIfAdmin = false)
    }

    fun syncConfigFromCasaOs() {
        val cfg = _casaOsConfig.value
        if (!cfg.isConfigured) {
            _snackbarMessage.value = "Atur server CasaOS terlebih dahulu"
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = casaOsService.downloadJsonConfig(
                config = cfg,
                subFolderSegments = listOf(CasaOsService.CONFIG_FOLDER_NAME),
                fileName = CasaOsService.CONFIG_FILE_NAME
            )
            res.onSuccess { raw ->
                store.applySharedConfigJson(raw)
                    .onSuccess {
                        _isCasaOsConnected.value = true
                        _snackbarMessage.value = "Kategori & daftar teknisi berhasil disinkron dari CasaOS!"
                    }
                    .onFailure { err ->
                        _snackbarMessage.value = "Gagal membaca config NAS: ${err.localizedMessage}"
                    }
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Config belum tersedia di CasaOS"
            }
            _isBusy.value = false
        }
    }

    fun exportCasaOsSetupCode(): String {
        val cfg = _casaOsConfig.value
        return if (cfg.isConfigured) casaOsService.encodeSetupCode(cfg) else ""
    }

    fun importCasaOsSetupCode(rawCode: String) {
        val decoded = casaOsService.decodeSetupCode(rawCode)
        decoded.onSuccess { cfg ->
            saveAndTestCasaOsConfig(cfg, pushConfigIfAdmin = false)
        }.onFailure { err ->
            _snackbarMessage.value = err.localizedMessage ?: "Kode setup CasaOS tidak valid"
        }
    }

    fun handlePickedGalleryPhoto(
        context: Context,
        uri: Uri,
        request: CameraCaptureRequest
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val tempFile = withContext(Dispatchers.IO) {
                    val file = File(context.cacheDir, "gallery_pick_${System.currentTimeMillis()}.jpg")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(file).use { output ->
                            input.copyTo(output)
                        }
                    } ?: throw IllegalStateException("Tidak dapat membuka file gambar dari galeri")
                    file
                }
                val geo = if (_currentGeo.value.latitude != 0.0 || _currentGeo.value.longitude != 0.0) {
                    _currentGeo.value
                } else if (LocationHelper.hasLocationPermission(context)) {
                    LocationHelper.getCurrentLocation(context)
                } else {
                    _currentGeo.value
                }
                handleCapturedPhoto(context, tempFile, request, geo)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _isBusy.value = false
                _snackbarMessage.value = "Gagal mengambil foto galeri: ${e.localizedMessage}"
            }
        }
    }

    fun handleCapturedPhoto(
        context: Context,
        rawFile: File,
        request: CameraCaptureRequest,
        capturedGeo: GeoPoint
    ) {
        updateCurrentGeo(capturedGeo)
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val techName = _selectedTechnicianName.value.ifBlank {
                    store.findAccount(currentUserId)?.fullName ?: currentUserId
                }
                val locationText = _workLocation.value.trim().ifBlank { "Lokasi Lapangan" }
                val nowDisplay = ImageWatermarkUtils.nowTimestampDisplay()
                val fileStamp = ImageWatermarkUtils.nowFileStamp()
                val safeTech = techName.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")

                val indexNumber = AppPreferences.nextPhotoIndexNumber(context)

                if (request.isSelfieAttendance) {
                    val dateKey = ImageWatermarkUtils.todayDateKey()
                    val fileName = "SELFIE_${safeTech}_${fileStamp}.jpg"
                    val watermarked = withContext(Dispatchers.IO) {
                        ImageWatermarkUtils.processAndSaveWatermarkedPhoto(
                            context = context,
                            rawImageFile = rawFile,
                            outputFileName = fileName,
                            metadata = WatermarkMetadata(
                                title = "ABSEN MASUK SELFIE",
                                subtitle = "Absen Harian Teknisi FTTH",
                                technicianName = techName,
                                workLocation = locationText,
                                latitude = capturedGeo.latitude,
                                longitude = capturedGeo.longitude,
                                altitudeMeters = capturedGeo.altitudeMeters,
                                speedKmh = capturedGeo.speedKmh,
                                bearingDegrees = capturedGeo.bearingDegrees,
                                addressLines = capturedGeo.addressLines,
                                indexNumber = indexNumber,
                                timestampText = nowDisplay
                            ),
                            mirrorHorizontal = true
                        )
                    }

                    val folderSegments = listOf("Absen_Selfie")
                    val savedRecord = store.saveAttendance(
                        AttendanceRecord(
                            userId = currentUserId,
                            technicianName = techName,
                            googleEmail = "$currentUserId@nas",
                            workLocation = locationText,
                            dateKey = dateKey,
                            latitude = capturedGeo.latitude,
                            longitude = capturedGeo.longitude,
                            driveFolderPath = folderSegments.joinToString("/"),
                            localPath = watermarked.absolutePath,
                            uploadStatus = UploadStatus.PENDING.name,
                            capturedAtText = nowDisplay
                        )
                    )
                    _pendingCameraRequest.value = null

                    if (_casaOsConfig.value.isConfigured) {
                        uploadAttendanceToCasaOs(savedRecord)
                    } else {
                        _snackbarMessage.value = "Selfie absen tersimpan lokal. Atur server CasaOS untuk upload otomatis."
                    }
                } else {
                    val category = request.category ?: return@launch
                    val cleanAssetId = request.assetId.trim()
                    val folderSegments = buildList {
                        add(category.driveFolderName.ifBlank { category.title })
                        if (cleanAssetId.isNotBlank()) {
                            add(cleanAssetId)
                        }
                    }
                    val safeItem = request.itemTitle.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                    val prefix = if (cleanAssetId.isNotBlank()) "${cleanAssetId}_" else ""
                    val fileName = "${prefix}${safeItem}_${fileStamp}.jpg"

                    val watermarked = withContext(Dispatchers.IO) {
                        ImageWatermarkUtils.processAndSaveWatermarkedPhoto(
                            context = context,
                            rawImageFile = rawFile,
                            outputFileName = fileName,
                            metadata = WatermarkMetadata(
                                title = "${category.code}. ${category.title}",
                                subtitle = if (cleanAssetId.isNotBlank()) {
                                    "${request.itemTitle} | ID: $cleanAssetId"
                                } else {
                                    request.itemTitle
                                },
                                technicianName = techName,
                                workLocation = locationText,
                                latitude = capturedGeo.latitude,
                                longitude = capturedGeo.longitude,
                                altitudeMeters = capturedGeo.altitudeMeters,
                                speedKmh = capturedGeo.speedKmh,
                                bearingDegrees = capturedGeo.bearingDegrees,
                                addressLines = capturedGeo.addressLines,
                                indexNumber = indexNumber,
                                timestampText = nowDisplay
                            ),
                            mirrorHorizontal = false
                        )
                    }

                    val savedRecord = store.createPhotoRecord(
                        PhotoRecord(
                            userId = currentUserId,
                            technicianName = techName,
                            googleEmail = "$currentUserId@nas",
                            workLocation = locationText,
                            categoryCode = category.code,
                            categoryTitle = category.title,
                            assetId = cleanAssetId,
                            itemTitle = request.itemTitle,
                            driveFolderPath = folderSegments.joinToString("/"),
                            localPath = watermarked.absolutePath,
                            uploadStatus = UploadStatus.PENDING.name,
                            latitude = capturedGeo.latitude,
                            longitude = capturedGeo.longitude,
                            capturedAtText = nowDisplay
                        )
                    )
                    _pendingCameraRequest.value = null

                    if (_casaOsConfig.value.isConfigured) {
                        uploadPhotoRecordToCasaOs(savedRecord)
                    } else {
                        _snackbarMessage.value = "Foto timestamp+peta tersimpan lokal. Atur server CasaOS untuk upload ke ${savedRecord.driveFolderPath}."
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to process captured photo", e)
                _snackbarMessage.value = "Gagal memproses foto: ${e.localizedMessage}"
            } finally {
                _isBusy.value = false
            }
        }
    }

    private suspend fun uploadAttendanceToCasaOs(record: AttendanceRecord) {
        val cfg = _casaOsConfig.value
        val file = File(record.localPath)
        val res = casaOsService.uploadFtthPhoto(
            config = cfg,
            localFile = file,
            fileName = file.name,
            folderSegments = listOf("Absen_Selfie")
        )
        res.onSuccess { uploaded ->
            _isCasaOsConnected.value = true
            store.updateAttendanceUploadStatus(
                recordId = record.id,
                status = UploadStatus.UPLOADED,
                remotePath = uploaded.remotePath,
                folderPath = uploaded.folderPath,
                webUrl = uploaded.webViewUrl
            )
            _snackbarMessage.value = "Absen selfie terupload ke CasaOS (${uploaded.folderPath})"
        }.onFailure { err ->
            store.updateAttendanceUploadStatus(
                recordId = record.id,
                status = UploadStatus.FAILED,
                remotePath = null,
                folderPath = record.driveFolderPath,
                webUrl = null
            )
            _snackbarMessage.value = "Upload selfie ke CasaOS tertunda: ${err.localizedMessage}"
        }
    }

    private suspend fun uploadPhotoRecordToCasaOs(record: PhotoRecord) {
        val cfg = _casaOsConfig.value
        val file = File(record.localPath)
        val segments = record.driveFolderPath.split("/").filter { it.isNotBlank() }
        val res = casaOsService.uploadFtthPhoto(
            config = cfg,
            localFile = file,
            fileName = file.name,
            folderSegments = segments
        )
        res.onSuccess { uploaded ->
            _isCasaOsConnected.value = true
            store.updatePhotoUploadStatus(
                recordId = record.id,
                status = UploadStatus.UPLOADED,
                remotePath = uploaded.remotePath,
                folderPath = uploaded.folderPath,
                webUrl = uploaded.webViewUrl
            )
            _snackbarMessage.value = "Terupload ke CasaOS: ${uploaded.folderPath}/${file.name}"
        }.onFailure { err ->
            store.updatePhotoUploadStatus(
                recordId = record.id,
                status = UploadStatus.FAILED,
                remotePath = null,
                folderPath = record.driveFolderPath,
                webUrl = null
            )
            _snackbarMessage.value = "Upload CasaOS tertunda: ${err.localizedMessage}"
        }
    }

    fun retrySinglePhoto(record: PhotoRecord) {
        if (!_casaOsConfig.value.isConfigured) {
            _snackbarMessage.value = "Atur koneksi server CasaOS terlebih dahulu"
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            uploadPhotoRecordToCasaOs(record)
            _isBusy.value = false
        }
    }

    fun retryAllPendingUploads() {
        if (!_casaOsConfig.value.isConfigured) return
        viewModelScope.launch {
            val att = todayAttendance.value
            if (att != null && att.uploadStatus != UploadStatus.UPLOADED.name) {
                uploadAttendanceToCasaOs(att)
            }
            val pendingPhotos = userPhotos.value.filter { it.uploadStatus != UploadStatus.UPLOADED.name }
            for (photo in pendingPhotos) {
                uploadPhotoRecordToCasaOs(photo)
            }
        }
    }

    fun deletePhotoRecord(recordId: String) {
        viewModelScope.launch {
            store.deletePhotoRecord(recordId)
            _snackbarMessage.value = "Data foto dihapus dari riwayat"
        }
    }

    // --- ADMIN ACTIONS ---

    fun saveAdminSettings(settings: AppSettings) {
        if (!isAdmin.value) return
        viewModelScope.launch {
            _isBusy.value = true
            store.saveAppSettings(settings)
            pushConfigToCasaOsSilent()
            _snackbarMessage.value = "Pengaturan aplikasi & CasaOS disimpan"
            _isBusy.value = false
        }
    }

    fun saveAdminCategory(category: PhotoCategory, isNew: Boolean) {
        if (!isAdmin.value) return
        viewModelScope.launch {
            _isBusy.value = true
            store.saveCategory(category, isNew)
            pushConfigToCasaOsSilent()
            _snackbarMessage.value = "Kategori '${category.title}' disimpan"
            _isBusy.value = false
        }
    }

    fun deleteAdminCategory(categoryId: String) {
        if (!isAdmin.value) return
        viewModelScope.launch {
            store.deleteCategory(categoryId)
            pushConfigToCasaOsSilent()
            _snackbarMessage.value = "Kategori dihapus"
        }
    }

    fun seedDefaultsByAdmin() {
        if (!isAdmin.value) return
        viewModelScope.launch {
            _isBusy.value = true
            store.resetDefaultCategories()
            pushConfigToCasaOsSilent()
            _snackbarMessage.value = "Kategori default A-E berhasil dimuat ulang"
            _isBusy.value = false
        }
    }

    fun addRosterByAdmin(name: String, team: String) {
        if (!isAdmin.value) return
        viewModelScope.launch {
            store.addRosterEntry(name, team)
            pushConfigToCasaOsSilent()
            _snackbarMessage.value = "Teknisi '$name' ditambahkan ke daftar"
        }
    }

    fun toggleRosterByAdmin(entryId: String, active: Boolean) {
        if (!isAdmin.value) return
        viewModelScope.launch {
            store.toggleRoster(entryId, active)
            pushConfigToCasaOsSilent()
        }
    }

    fun deleteRosterByAdmin(entryId: String) {
        if (!isAdmin.value) return
        viewModelScope.launch {
            store.deleteRoster(entryId)
            pushConfigToCasaOsSilent()
            _snackbarMessage.value = "Nama teknisi dihapus dari daftar"
        }
    }

    fun dismissAdminAlert(uid: String) {
        _adminTechAlerts.value = _adminTechAlerts.value.filterNot { it.uid == uid }
    }

    fun setTechnicianActiveByAdmin(uid: String, active: Boolean) {
        if (!isAdmin.value) return
        viewModelScope.launch {
            store.setAccountActive(uid, active)
            pushConfigToCasaOsSilent()
            _snackbarMessage.value = if (active) {
                "Akun '$uid' diaktifkan"
            } else {
                "Akun '$uid' dinonaktifkan"
            }
        }
    }

    fun resetAccountPasswordByAdmin(username: String, newPassword: String) {
        if (!isAdmin.value) return
        if (newPassword.length < 4) {
            _snackbarMessage.value = "Password minimal 4 karakter"
            return
        }
        viewModelScope.launch {
            store.resetAccountPassword(username, newPassword)
            pushConfigToCasaOsSilent()
            _snackbarMessage.value = "Password untuk '$username' berhasil diperbarui"
        }
    }

    fun setTechnicianAdminByAdmin(uid: String, email: String, makeAdmin: Boolean) {
        if (!isAdmin.value) return
        viewModelScope.launch {
            store.setAccountAdmin(uid, makeAdmin)
            pushConfigToCasaOsSilent()
            _snackbarMessage.value = if (makeAdmin) "$uid dijadikan Admin" else "Hak Admin '$uid' dicabut"
        }
    }
}
