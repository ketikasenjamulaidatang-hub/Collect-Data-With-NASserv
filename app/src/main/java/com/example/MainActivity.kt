package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.LocalFtthStore
import com.example.data.model.CasaOsConfig
import com.example.data.nas.CasaOsService
import com.example.data.preferences.AppPreferences
import com.example.data.preferences.ThemePreference
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CameraWatermarkScreen
import com.example.ui.screens.PhotoHistoryScreen
import com.example.ui.screens.TechnicianDashboardScreen
import com.example.ui.theme.FtthCollectorTheme
import com.example.ui.theme.LocalFtthSemanticColors
import com.example.ui.theme.MonoTelemetrySmall
import com.example.ui.viewmodel.FtthViewModel
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val scope = rememberCoroutineScope()
            val themePreference by AppPreferences.observeThemePreference(applicationContext)
                .collectAsStateWithLifecycle(initialValue = ThemePreference.SYSTEM)
            val isDark = when (themePreference) {
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
                ThemePreference.LIGHT -> false
                ThemePreference.DARK -> true
            }
            val onSelectTheme: (ThemePreference) -> Unit = { pref ->
                scope.launch {
                    AppPreferences.setThemePreference(applicationContext, pref)
                }
            }
            val localStore = remember { LocalFtthStore(applicationContext) }
            val casaOsService = remember { CasaOsService() }

            FtthCollectorTheme(darkTheme = isDark) {
                FtthAppRoot(
                    store = localStore,
                    casaOsService = casaOsService,
                    themePreference = themePreference,
                    onSelectThemePreference = onSelectTheme
                )
            }
        }
    }
}

@Composable
fun FtthAppRoot(
    store: LocalFtthStore,
    casaOsService: CasaOsService,
    themePreference: ThemePreference,
    onSelectThemePreference: (ThemePreference) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sessionUsername by AppPreferences.observeSessionUsername(context)
        .collectAsStateWithLifecycle(initialValue = null)
    val savedCasaOsConfig by AppPreferences.observeCasaOsConfig(context)
        .collectAsStateWithLifecycle(initialValue = CasaOsConfig())

    var showAuthCasaDialog by remember { mutableStateOf(false) }
    var authCasaStatus by remember { mutableStateOf<String?>(null) }
    var isTestingAuthCasa by remember { mutableStateOf(false) }

    val activeUsername = sessionUsername
    if (activeUsername.isNullOrBlank()) {
        AuthScreen(
            store = store,
            casaOsConfig = savedCasaOsConfig,
            themePreference = themePreference,
            onSelectThemePreference = onSelectThemePreference,
            onOpenCasaOsSetup = {
                authCasaStatus = null
                showAuthCasaDialog = true
            },
            onLoginSuccess = { profile ->
                scope.launch {
                    AppPreferences.setSessionUsername(context, profile.userId)
                }
            }
        )
        if (showAuthCasaDialog) {
            CasaOsConnectionDialog(
                initialConfig = savedCasaOsConfig,
                casaOsService = casaOsService,
                isBusy = isTestingAuthCasa,
                statusText = authCasaStatus,
                onDismiss = { showAuthCasaDialog = false },
                onSaveAndTest = { newConfig ->
                    scope.launch {
                        isTestingAuthCasa = true
                        authCasaStatus = null
                        try {
                            val cleanUrl = casaOsService.normalizeAndValidateBaseUrl(newConfig.serverUrl)
                            val cleanRoot = casaOsService.normalizeRootPath(newConfig.rootPath)
                            val cleaned = newConfig.copy(
                                serverUrl = cleanUrl,
                                username = newConfig.username.trim(),
                                rootPath = cleanRoot
                            )
                            AppPreferences.setCasaOsConfig(context, cleaned)
                            val res = casaOsService.verifyConnection(cleaned)
                            res.onSuccess { msg ->
                                authCasaStatus = "✓ $msg"
                                casaOsService.downloadJsonConfig(
                                    config = cleaned,
                                    subFolderSegments = listOf(CasaOsService.CONFIG_FOLDER_NAME),
                                    fileName = CasaOsService.CONFIG_FILE_NAME
                                ).onSuccess { raw -> store.applySharedConfigJson(raw) }
                            }.onFailure { err ->
                                authCasaStatus = "Gagal: ${err.localizedMessage}"
                            }
                        } catch (e: Exception) {
                            authCasaStatus = "Gagal: ${e.localizedMessage}"
                        } finally {
                            isTestingAuthCasa = false
                        }
                    }
                }
            )
        }
    } else {
        key(activeUsername) {
            AuthenticatedFtthShell(
                currentUserId = activeUsername,
                store = store,
                casaOsService = casaOsService,
                themePreference = themePreference,
                onSelectThemePreference = onSelectThemePreference,
                onSignOut = {
                    scope.launch {
                        AppPreferences.setSessionUsername(context, null)
                    }
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedFtthShell(
    currentUserId: String,
    store: LocalFtthStore,
    casaOsService: CasaOsService,
    themePreference: ThemePreference,
    onSelectThemePreference: (ThemePreference) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val viewModel: FtthViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                FtthViewModel(
                    appContext = context.applicationContext,
                    store = store,
                    casaOsService = casaOsService,
                    currentUserId = currentUserId
                )
            }
        }
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
    val activeCategories by viewModel.activeCategories.collectAsStateWithLifecycle()
    val adminCategories by viewModel.adminCategories.collectAsStateWithLifecycle()
    val activeRoster by viewModel.activeRoster.collectAsStateWithLifecycle()
    val adminRoster by viewModel.adminRoster.collectAsStateWithLifecycle()
    val adminTechnicians by viewModel.adminTechnicians.collectAsStateWithLifecycle()
    val adminSeats by viewModel.adminSeats.collectAsStateWithLifecycle()
    val todayAttendance by viewModel.todayAttendance.collectAsStateWithLifecycle()
    val userPhotos by viewModel.userPhotos.collectAsStateWithLifecycle()
    val selectedTechName by viewModel.selectedTechnicianName.collectAsStateWithLifecycle()
    val workLocation by viewModel.workLocation.collectAsStateWithLifecycle()
    val selectedCategoryId by viewModel.selectedCategoryId.collectAsStateWithLifecycle()
    val assetIdInputs by viewModel.assetIdInputs.collectAsStateWithLifecycle()
    val currentGeo by viewModel.currentGeo.collectAsStateWithLifecycle()
    val currentWeather by viewModel.currentWeather.collectAsStateWithLifecycle()
    val casaOsConfig by viewModel.casaOsConfig.collectAsStateWithLifecycle()
    val isCasaOsConnected by viewModel.isCasaOsConnected.collectAsStateWithLifecycle()
    val casaOsStatusMessage by viewModel.casaOsStatusMessage.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val pendingCameraRequest by viewModel.pendingCameraRequest.collectAsStateWithLifecycle()
    val adminTechAlerts by viewModel.adminTechAlerts.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showCasaOsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val camReq = pendingCameraRequest
    if (camReq != null) {
        CameraWatermarkScreen(
            request = camReq,
            technicianName = selectedTechName.ifBlank { currentUserId },
            workLocation = workLocation,
            initialGeo = currentGeo,
            isProcessing = isBusy,
            onClose = { viewModel.closeCamera() },
            onCaptured = { rawFile, capturedGeo ->
                viewModel.handleCapturedPhoto(context, rawFile, camReq, capturedGeo)
            }
        )
        return
    }

    when (val pState = profileState) {
        UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Text(
                        text = "Memuat akun teknisi...",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
            }
        }

        is UiState.Error -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    modifier = Modifier.padding(24.dp).widthIn(max = 420.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(pState.message, color = MaterialTheme.colorScheme.error)
                    Button(onClick = onSignOut, modifier = Modifier.height(48.dp)) {
                        Text("Kembali ke Login")
                    }
                }
            }
        }

        is UiState.Success -> {
            val profile = pState.data
            if (profile == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Button(onClick = onSignOut, modifier = Modifier.height(48.dp)) {
                        Text("Login Ulang")
                    }
                }
                return
            }
            if (!profile.active && !isAdmin) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        modifier = Modifier.padding(24.dp).widthIn(max = 420.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Akun Dinonaktifkan", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Hubungi Admin Mas Jarot untuk mengaktifkan kembali akun '${profile.userId}'.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(onClick = onSignOut, modifier = Modifier.height(48.dp)) {
                            Text("Ganti Akun")
                        }
                    }
                }
                return
            }

            var navTab by remember { mutableIntStateOf(0) }
            if (!isAdmin && navTab == 2) navTab = 0
            BackHandler(enabled = navTab != 0) {
                navTab = 0
            }

            val semantic = LocalFtthSemanticColors.current
            Scaffold(
                containerColor = semantic.canvas,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = if (semantic.isDark) semantic.tonalCard else semantic.elevatedSurface,
                        tonalElevation = 0.dp
                    ) {
                        val navColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        NavigationBarItem(
                            selected = navTab == 0,
                            onClick = { navTab = 0 },
                            icon = { Icon(Icons.Rounded.PhotoCamera, contentDescription = null) },
                            label = { Text("Collect Foto") },
                            colors = navColors,
                            modifier = Modifier.testTag("nav_collect")
                        )
                        NavigationBarItem(
                            selected = navTab == 1,
                            onClick = { navTab = 1 },
                            icon = { Icon(Icons.Rounded.History, contentDescription = null) },
                            label = { Text("Riwayat") },
                            colors = navColors,
                            modifier = Modifier.testTag("nav_history")
                        )
                        if (isAdmin) {
                            NavigationBarItem(
                                selected = navTab == 2,
                                onClick = { navTab = 2 },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (adminTechAlerts.isNotEmpty()) {
                                                Badge { Text("${adminTechAlerts.size}") }
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null)
                                    }
                                },
                                label = { Text("Admin Panel") },
                                colors = navColors,
                                modifier = Modifier.testTag("nav_admin")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    when (navTab) {
                        0 -> TechnicianDashboardScreen(
                            appSettings = appSettings,
                            profile = profile,
                            roster = activeRoster,
                            selectedTechnicianName = selectedTechName,
                            workLocation = workLocation,
                            currentGeo = currentGeo,
                            categories = activeCategories,
                            selectedCategoryId = selectedCategoryId,
                            assetIdInputs = assetIdInputs,
                            todayAttendance = todayAttendance,
                            userPhotos = userPhotos,
                            isDriveConnected = isCasaOsConnected,
                            driveStatusMessage = casaOsStatusMessage,
                            casaOsUrl = casaOsConfig.serverUrl,
                            casaOsRootPath = casaOsConfig.rootPath,
                            themePreference = themePreference,
                            onSelectThemePreference = onSelectThemePreference,
                            onSelectTechnicianName = viewModel::setSelectedTechnicianName,
                            onWorkLocationChange = viewModel::setWorkLocation,
                            onUpdateGeo = viewModel::updateCurrentGeo,
                            onRefreshGps = { viewModel.refreshGpsLocation(context) },
                            onSelectCategory = viewModel::setSelectedCategoryId,
                            onAssetIdChange = viewModel::setAssetIdForCategory,
                            onNextAssetId = viewModel::advanceToNextAssetId,
                            onConnectDrive = { showCasaOsDialog = true },
                            onOpenCamera = viewModel::openCamera,
                            onShowMessage = viewModel::showMessage,
                            onSignOut = onSignOut,
                            currentWeather = currentWeather,
                            onPickGalleryPhoto = { uri, req ->
                                viewModel.handlePickedGalleryPhoto(context, uri, req)
                            }
                        )

                        1 -> PhotoHistoryScreen(
                            photos = userPhotos,
                            isDriveConnected = isCasaOsConnected,
                            isBusy = isBusy,
                            onConnectDrive = { showCasaOsDialog = true },
                            onRetryAll = viewModel::retryAllPendingUploads,
                            onRetrySingle = viewModel::retrySinglePhoto,
                            onDeleteRecord = viewModel::deletePhotoRecord,
                            technicianName = selectedTechName.ifBlank { profile.fullName },
                            email = profile.userId,
                            themePreference = themePreference,
                            onSelectThemePreference = onSelectThemePreference,
                            onSignOut = onSignOut
                        )

                        2 -> if (isAdmin) {
                            AdminPanelScreen(
                                appSettings = appSettings,
                                categories = if (adminCategories.isEmpty()) activeCategories else adminCategories,
                                roster = adminRoster,
                                technicians = adminTechnicians,
                                seats = adminSeats,
                                casaOsConfig = casaOsConfig,
                                isCasaOsConnected = isCasaOsConnected,
                                isBusy = isBusy,
                                onSaveSettings = viewModel::saveAdminSettings,
                                onSaveCasaOsConfig = { cfg ->
                                    viewModel.saveAndTestCasaOsConfig(cfg, pushConfigIfAdmin = true)
                                },
                                onTestCasaOs = { cfg -> viewModel.testCasaOsConnection(cfg) },
                                onSyncFromCasaOs = viewModel::syncConfigFromCasaOs,
                                onGenerateSetupCode = viewModel::exportCasaOsSetupCode,
                                onSaveCategory = viewModel::saveAdminCategory,
                                onDeleteCategory = viewModel::deleteAdminCategory,
                                onSeedDefaults = viewModel::seedDefaultsByAdmin,
                                onAddRoster = viewModel::addRosterByAdmin,
                                onToggleRoster = viewModel::toggleRosterByAdmin,
                                onDeleteRoster = viewModel::deleteRosterByAdmin,
                                onSetTechActive = viewModel::setTechnicianActiveByAdmin,
                                onResetTechPassword = viewModel::resetAccountPasswordByAdmin,
                                onSetTechAdmin = viewModel::setTechnicianAdminByAdmin,
                                technicianName = selectedTechName.ifBlank { profile.fullName },
                                email = profile.userId,
                                themePreference = themePreference,
                                onSelectThemePreference = onSelectThemePreference,
                                onSignOut = onSignOut,
                                adminTechAlerts = adminTechAlerts,
                                onDismissAdminAlert = viewModel::dismissAdminAlert
                            )
                        }
                    }
                }
            }

            if (showCasaOsDialog) {
                CasaOsConnectionDialog(
                    initialConfig = casaOsConfig,
                    casaOsService = casaOsService,
                    isBusy = isBusy,
                    statusText = casaOsStatusMessage,
                    onDismiss = { showCasaOsDialog = false },
                    onSaveAndTest = { cfg ->
                        viewModel.saveAndTestCasaOsConfig(cfg, pushConfigIfAdmin = isAdmin)
                        showCasaOsDialog = false
                    }
                )
            }
        }
    }
}

@Composable
fun CasaOsConnectionDialog(
    initialConfig: CasaOsConfig,
    casaOsService: CasaOsService,
    isBusy: Boolean,
    statusText: String?,
    onDismiss: () -> Unit,
    onSaveAndTest: (CasaOsConfig) -> Unit
) {
    var serverUrl by remember(initialConfig) { mutableStateOf(initialConfig.serverUrl) }
    var username by remember(initialConfig) { mutableStateOf(initialConfig.username) }
    var password by remember(initialConfig) { mutableStateOf(initialConfig.password) }
    var rootPath by remember(initialConfig) { mutableStateOf(initialConfig.rootPath) }
    var setupCode by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }
    var showPassword by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        icon = { Icon(Icons.Rounded.Dns, contentDescription = null) },
        title = { Text("Koneksi Server CasaOS NAS") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Isi alamat IP/domain CasaOS Anda (LAN / Tailscale / Cloudflare) atau tempel Kode Setup dari Admin.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = setupCode,
                    onValueChange = { setupCode = it; localError = null },
                    label = { Text("Tempel Kode Setup Admin (Opsional)") },
                    placeholder = { Text("FTTH-CASA:...") },
                    textStyle = MonoTelemetrySmall,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("casaos_setup_code_input")
                )
                if (setupCode.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            casaOsService.decodeSetupCode(setupCode).onSuccess { cfg ->
                                serverUrl = cfg.serverUrl
                                username = cfg.username
                                password = cfg.password
                                rootPath = cfg.rootPath
                                setupCode = ""
                                localError = null
                            }.onFailure { err ->
                                localError = err.localizedMessage
                            }
                        },
                        shape = RoundedCornerShape(50.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Terapkan Kode Setup")
                    }
                }

                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it; localError = null },
                    label = { Text("URL Server CasaOS (Cloudflare / LAN) *") },
                    placeholder = { Text("https://nas.domainanda.com") },
                    textStyle = MonoTelemetrySmall,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("casaos_url_input")
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it; localError = null },
                    label = { Text("Username CasaOS *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("casaos_user_input")
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; localError = null },
                    label = { Text("Password CasaOS *") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPassword) "Sembunyikan password" else "Tampilkan password"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("casaos_pass_input")
                )
                OutlinedTextField(
                    value = rootPath,
                    onValueChange = { rootPath = it },
                    label = { Text("Folder Tujuan di CasaOS") },
                    placeholder = { Text("/DATA/Collect Data Foto FTTH") },
                    textStyle = MonoTelemetrySmall,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("casaos_root_input")
                )

                val shownMsg = localError ?: statusText
                if (!shownMsg.isNullOrBlank()) {
                    Text(
                        text = shownMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (shownMsg.startsWith("✓")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (serverUrl.isBlank() || username.isBlank() || password.isBlank()) {
                        localError = "Lengkapi URL server, username, dan password CasaOS"
                    } else {
                        onSaveAndTest(
                            CasaOsConfig(
                                serverUrl = serverUrl.trim(),
                                username = username.trim(),
                                password = password,
                                rootPath = rootPath.trim().ifBlank { CasaOsService.DEFAULT_ROOT_PATH }
                            )
                        )
                    }
                },
                enabled = !isBusy,
                shape = RoundedCornerShape(50.dp),
                modifier = Modifier.height(48.dp).testTag("casaos_save_test_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(Modifier.height(18.dp).width(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(8.dp))
                }
                Text("Simpan & Tes")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(50.dp),
                modifier = Modifier.height(48.dp)
            ) { Text("Tutup") }
        }
    )
}
