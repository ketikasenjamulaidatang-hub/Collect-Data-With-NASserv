package com.example.ui.screens

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.EditLocationAlt
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.SettingsInputComponent
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.AppSettings
import com.example.data.model.AttendanceRecord
import com.example.data.model.PhotoCategory
import com.example.data.model.PhotoRecord
import com.example.data.model.RosterEntry
import com.example.data.model.TechnicianProfile
import com.example.data.model.UploadStatus
import com.example.data.preferences.ThemePreference
import com.example.ui.components.FtthTopHeader
import com.example.ui.components.TonalSectionCard
import com.example.ui.components.nextCycle
import com.example.ui.theme.LocalFtthSemanticColors
import com.example.ui.theme.MonoTelemetrySmall
import com.example.ui.theme.SafetyAmber
import com.example.ui.viewmodel.CameraCaptureRequest
import com.example.util.GeoPoint
import com.example.util.LocationHelper
import com.example.util.WeatherConditionKind
import com.example.util.WeatherInfo
import java.io.File
import java.util.Locale

private fun categoryIcon(code: String): ImageVector = when (code.uppercase()) {
    "A" -> Icons.Rounded.CellTower
    "B" -> Icons.Rounded.Router
    "C" -> Icons.Rounded.Dns
    "D" -> Icons.Rounded.SettingsInputComponent
    "E" -> Icons.Rounded.Insights
    else -> Icons.Rounded.PhotoCamera
}

private fun weatherIcon(kind: WeatherConditionKind?): ImageVector = when (kind) {
    WeatherConditionKind.CLEAR -> Icons.Rounded.WbSunny
    WeatherConditionKind.PARTLY_CLOUDY -> Icons.Rounded.WbCloudy
    WeatherConditionKind.CLOUDY -> Icons.Rounded.Cloud
    WeatherConditionKind.FOG -> Icons.Rounded.Grain
    WeatherConditionKind.DRIZZLE -> Icons.Rounded.Grain
    WeatherConditionKind.RAIN -> Icons.Rounded.WaterDrop
    WeatherConditionKind.THUNDERSTORM -> Icons.Rounded.Thunderstorm
    null -> Icons.Rounded.WbCloudy
}

@Composable
fun TechnicianDashboardScreen(
    appSettings: AppSettings,
    profile: TechnicianProfile,
    roster: List<RosterEntry>,
    selectedTechnicianName: String,
    workLocation: String,
    currentGeo: GeoPoint,
    categories: List<PhotoCategory>,
    selectedCategoryId: String,
    assetIdInputs: Map<String, String>,
    todayAttendance: AttendanceRecord?,
    userPhotos: List<PhotoRecord>,
    isDriveConnected: Boolean,
    driveStatusMessage: String?,
    themePreference: ThemePreference,
    onSelectThemePreference: (ThemePreference) -> Unit,
    onSelectTechnicianName: (String) -> Unit,
    onWorkLocationChange: (String) -> Unit,
    onUpdateGeo: (GeoPoint) -> Unit,
    onRefreshGps: () -> Unit,
    onSelectCategory: (String) -> Unit,
    onAssetIdChange: (String, String) -> Unit,
    onNextAssetId: (String) -> Unit,
    onConnectDrive: () -> Unit,
    onOpenCamera: (CameraCaptureRequest) -> Unit,
    onShowMessage: (String) -> Unit,
    onSignOut: () -> Unit,
    currentWeather: WeatherInfo? = null,
    onPickGalleryPhoto: (Uri, CameraCaptureRequest) -> Unit = { _, _ -> },
    casaOsUrl: String = "",
    casaOsRootPath: String = "/DATA/Collect Data Foto FTTH"
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val semantic = LocalFtthSemanticColors.current

    var pendingGalleryRequest by remember { mutableStateOf<CameraCaptureRequest?>(null) }
    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val req = pendingGalleryRequest
        pendingGalleryRequest = null
        if (uri != null && req != null) {
            onPickGalleryPhoto(uri, req)
        }
    }

    var hasLocationPermission by remember {
        mutableStateOf(LocationHelper.hasLocationPermission(context))
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            LocationHelper.hasLocationPermission(context)
        hasLocationPermission = granted
        if (granted) {
            onRefreshGps()
        } else {
            onShowMessage("Izin GPS diperlukan agar timestamp & cuaca lokasi otomatis akurat")
        }
    }

    LaunchedEffect(hasLocationPermission) {
        if (hasLocationPermission) {
            LocationHelper.observeLocationUpdates(context).collect { geo ->
                onUpdateGeo(geo)
            }
        }
    }

    val activeCategory = categories.firstOrNull { it.id == selectedCategoryId } ?: categories.firstOrNull()
    val currentAssetId = activeCategory?.let { assetIdInputs[it.id].orEmpty() }.orEmpty()
    val trimmedId = currentAssetId.trim()

    val totalCategoryItems = activeCategory?.items?.size ?: 0
    val capturedItemCount = if (activeCategory != null && trimmedId.isNotBlank()) {
        activeCategory.items.count { itemTitle ->
            userPhotos.any {
                it.categoryCode == activeCategory.code &&
                    it.itemTitle == itemTitle &&
                    it.assetId.equals(trimmedId, ignoreCase = true)
            }
        }
    } else 0
    val uploadedItemCount = if (activeCategory != null && trimmedId.isNotBlank()) {
        activeCategory.items.count { itemTitle ->
            userPhotos.any {
                it.categoryCode == activeCategory.code &&
                    it.itemTitle == itemTitle &&
                    it.assetId.equals(trimmedId, ignoreCase = true) &&
                    it.uploadStatus == UploadStatus.UPLOADED.name
            }
        }
    } else 0

    val hasStartedIdBatch = trimmedId.isNotBlank() && capturedItemCount > 0
    val allItemsCapturedAndUploaded = trimmedId.isNotBlank() &&
        totalCategoryItems > 0 &&
        capturedItemCount == totalCategoryItems &&
        uploadedItemCount == totalCategoryItems

    val rosterOptions = remember(roster, profile) {
        val names = roster.map { it.name }.toMutableList()
        if (profile.fullName.isNotBlank() && names.none { it.equals(profile.fullName, ignoreCase = true) }) {
            names.add(0, profile.fullName)
        }
        names.distinct()
    }

    var dropdownExpanded by remember { mutableStateOf(false) }

    val displayTechName = selectedTechnicianName.ifBlank { profile.fullName }
    val cityLabel = remember(currentGeo.addressLines) {
        currentGeo.addressLines.firstOrNull {
            !it.startsWith("Jalan", ignoreCase = true) && !it.startsWith("Jl.", ignoreCase = true)
        } ?: currentGeo.addressLines.lastOrNull()
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Ultra-Compact Unified Header
        FtthTopHeader(
            technicianName = displayTechName,
            email = profile.email,
            themePreference = themePreference,
            onCycleTheme = { onSelectThemePreference(themePreference.nextCycle()) },
            onSignOut = onSignOut,
            modifier = Modifier.widthIn(max = 680.dp)
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .testTag("dashboard_photo_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 2.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 2. Single-Line Status Strip (Real-time GPS Weather + Compact Green Drive Pill)
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = semantic.tonalCard,
                    border = if (!semantic.isDark) BorderStroke(1.dp, semantic.cardBorder) else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = weatherIcon(currentWeather?.conditionKind),
                                contentDescription = "Cuaca realtime",
                                tint = SafetyAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            val weatherText = when {
                                currentWeather != null -> {
                                    val locPart = if (!cityLabel.isNullOrBlank()) " • $cityLabel" else ""
                                    "${currentWeather.temperatureCelsius}°C ${currentWeather.conditionIndonesian}$locPart"
                                }
                                currentGeo.latitude != 0.0 || currentGeo.longitude != 0.0 -> "Memuat cuaca..."
                                else -> "Cuaca GPS • Aktifkan lokasi"
                            }
                            Text(
                                text = weatherText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(Modifier.width(8.dp))

                        Surface(
                            onClick = onConnectDrive,
                            color = if (isDriveConnected) semantic.successContainer else SafetyAmber.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(50.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("connect_drive_banner")
                        ) {
                            Text(
                                text = if (isDriveConnected) "✓ CasaOS Aktif" else "Atur CasaOS",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isDriveConnected) semantic.success else SafetyAmber,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            // 3. Compact Horizontal Selfie Absen Masuk Row
            if (appSettings.requireSelfieCheckIn) {
                item {
                    TonalSectionCard(shape = RoundedCornerShape(16.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (todayAttendance != null) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    val file = File(todayAttendance.localPath)
                                    if (file.exists()) {
                                        AsyncImage(
                                            model = file,
                                            contentDescription = "Foto selfie absen masuk",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Absen Masuk • ${todayAttendance.technicianName}",
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = todayAttendance.capturedAtText,
                                            style = MonoTelemetrySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                                Surface(
                                    color = semantic.successContainer,
                                    shape = RoundedCornerShape(50.dp)
                                ) {
                                    Text(
                                        text = if (todayAttendance.uploadStatus == UploadStatus.UPLOADED.name) {
                                            "✓ Sudah Absen"
                                        } else "Tersimpan",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semantic.success,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            } else {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Absen Masuk Teknisi (Selfie)",
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "1x per hari",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedIconButton(
                                        onClick = {
                                            pendingGalleryRequest = CameraCaptureRequest(isSelfieAttendance = true)
                                            galleryPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("gallery_selfie_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PhotoLibrary,
                                            contentDescription = "Pilih foto selfie dari galeri",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = { onOpenCamera(CameraCaptureRequest(isSelfieAttendance = true)) },
                                        shape = RoundedCornerShape(50.dp),
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("selfie_attendance_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PhotoCamera,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Ambil Selfie", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Compact Data Pekerjaan Lapangan + Live GPS Bar
            item {
                TonalSectionCard(shape = RoundedCornerShape(16.dp)) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Data Pekerjaan Lapangan",
                            style = MaterialTheme.typography.titleMedium
                        )

                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = displayTechName,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Nama Teknisi yang Jalan") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.PersonOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { dropdownExpanded = true },
                                        modifier = Modifier.testTag("technician_dropdown_button")
                                    ) {
                                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Pilih teknisi")
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { dropdownExpanded = true }
                            )
                            DropdownMenu(
                                expanded = dropdownExpanded,
                                onDismissRequest = { dropdownExpanded = false }
                            ) {
                                rosterOptions.forEach { name ->
                                    DropdownMenuItem(
                                        text = { Text(name) },
                                        onClick = {
                                            onSelectTechnicianName(name)
                                            dropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = workLocation,
                            onValueChange = onWorkLocationChange,
                            label = { Text("Lokasi Pekerjaan *") },
                            placeholder = { Text("Contoh: Cluster Melati / Jl. Merdeka") },
                            leadingIcon = {
                                Icon(Icons.Rounded.EditLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("work_location_input")
                        )

                        Surface(
                            color = semantic.elevatedSurface,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MyLocation,
                                        contentDescription = null,
                                        tint = if (currentGeo.latitude != 0.0 || currentGeo.longitude != 0.0) {
                                            semantic.success
                                        } else SafetyAmber,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    val geoText = if (currentGeo.latitude == 0.0 && currentGeo.longitude == 0.0) {
                                        "Aktifkan GPS untuk koordinat"
                                    } else {
                                        String.format(Locale.US, "GPS Live: %.4f, %.4f", currentGeo.latitude, currentGeo.longitude)
                                    }
                                    Text(
                                        text = geoText,
                                        style = MonoTelemetrySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        if (!hasLocationPermission) {
                                            locationPermissionLauncher.launch(
                                                arrayOf(
                                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                                )
                                            )
                                        } else {
                                            onRefreshGps()
                                        }
                                    },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("refresh_gps_button")
                                ) {
                                    Text(
                                        text = if (hasLocationPermission) "Cek GPS" else "Aktifkan GPS",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Category Filter Chips (with leading checkmark on active chip) + Compact ID Input
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Pilih Jenis Dokumentasi Foto FTTH",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        categories.forEach { cat ->
                            val selected = cat.id == activeCategory?.id
                            val labelSuffix = if (selected && trimmedId.isNotBlank()) {
                                " ($capturedItemCount/${cat.items.size})"
                            } else ""
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectCategory(cat.id) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (selected) Icons.Rounded.Check else categoryIcon(cat.code),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = "${cat.code}. ${cat.title}$labelSuffix",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("category_chip_${cat.code}")
                            )
                        }
                    }
                }
            }

            if (activeCategory != null) {
                item {
                    TonalSectionCard(shape = RoundedCornerShape(16.dp)) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = currentAssetId,
                                    onValueChange = {
                                        if (!hasStartedIdBatch) {
                                            onAssetIdChange(activeCategory.id, it)
                                        }
                                    },
                                    readOnly = hasStartedIdBatch,
                                    label = {
                                        val lbl = activeCategory.assetIdLabel.ifBlank {
                                            if (activeCategory.requiresAssetId) "ID ${activeCategory.title}" else "ID ${activeCategory.title} (Opsional)"
                                        }
                                        Text(if (activeCategory.requiresAssetId) "$lbl *" else lbl)
                                    },
                                    placeholder = {
                                        Text("Contoh: TG-001 (isi 1x)")
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Badge, contentDescription = null, modifier = Modifier.size(18.dp))
                                    },
                                    trailingIcon = if (hasStartedIdBatch) {
                                        {
                                            Icon(
                                                imageVector = Icons.Rounded.Lock,
                                                contentDescription = "ID terkunci",
                                                tint = if (allItemsCapturedAndUploaded) semantic.success else MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    } else null,
                                    shape = RoundedCornerShape(12.dp),
                                    singleLine = true,
                                    textStyle = MonoTelemetrySmall,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("asset_id_input")
                                )

                                if (trimmedId.isNotBlank() && totalCategoryItems > 0) {
                                    Button(
                                        onClick = { onNextAssetId(activeCategory.id) },
                                        enabled = allItemsCapturedAndUploaded,
                                        shape = RoundedCornerShape(50.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (allItemsCapturedAndUploaded) semantic.success else semantic.elevatedSurface,
                                            contentColor = if (allItemsCapturedAndUploaded) semantic.onSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("next_id_button")
                                    ) {
                                        Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "Next ID",
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }

                            if (trimmedId.isNotBlank() && totalCategoryItems > 0) {
                                val progress = uploadedItemCount.toFloat() / totalCategoryItems.toFloat()
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(50.dp)),
                                    color = if (allItemsCapturedAndUploaded) semantic.success else MaterialTheme.colorScheme.primary,
                                    trackColor = semantic.elevatedSurface
                                )
                            }

                            val folderPreview = buildString {
                                append(casaOsRootPath.ifBlank { "/DATA/Collect Data Foto FTTH" })
                                append("/")
                                append(activeCategory.driveFolderName.ifBlank { activeCategory.title })
                                if (trimmedId.isNotBlank()) {
                                    append("/")
                                    append(trimmedId)
                                }
                            }
                            val targetNasUrl = remember(casaOsUrl) {
                                val clean = casaOsUrl.trim().trimEnd('/')
                                if (clean.startsWith("http://") || clean.startsWith("https://")) "$clean/#/files" else ""
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (trimmedId.isNotBlank()) Icons.Rounded.CreateNewFolder else Icons.Rounded.FolderOpen,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (isDriveConnected) {
                                            "✓ CasaOS: $folderPreview"
                                        } else {
                                            "NAS: $folderPreview"
                                        },
                                        style = MonoTelemetrySmall,
                                        color = if (isDriveConnected) {
                                            semantic.success
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (targetNasUrl.isNotBlank()) {
                                    TextButton(
                                        onClick = { uriHandler.openUri(targetNasUrl) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("open_target_drive_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                            contentDescription = "Buka CasaOS Files",
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Buka NAS", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }

                // 6. Sleek, Compact M3 Photo Checklist Cards
                itemsIndexed(activeCategory.items) { index, itemTitle ->
                    val matchingPhotos = userPhotos.filter {
                        it.categoryCode == activeCategory.code &&
                            it.itemTitle == itemTitle &&
                            (trimmedId.isBlank() || it.assetId.equals(trimmedId, ignoreCase = true))
                    }
                    val capturedCount = matchingPhotos.size
                    val uploadedCount = matchingPhotos.count { it.uploadStatus == UploadStatus.UPLOADED.name }
                    val isCompleted = capturedCount > 0
                    val isAllUploaded = isCompleted && uploadedCount == capturedCount
                    val itemDesc = activeCategory.itemDescriptions[itemTitle].orEmpty().trim()

                    TonalSectionCard(shape = RoundedCornerShape(16.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                if (isCompleted) {
                                    Surface(
                                        color = if (isAllUploaded) semantic.success else SafetyAmber,
                                        shape = CircleShape,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = if (isAllUploaded) semantic.onSuccess else Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                } else {
                                    Surface(
                                        color = semantic.elevatedSurface,
                                        shape = CircleShape,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "${index + 1}",
                                                style = MonoTelemetrySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${index + 1}. $itemTitle",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (itemDesc.isNotBlank()) {
                                        Text(
                                            text = itemDesc,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = when {
                                            capturedCount == 0 -> "Belum diambil"
                                            isAllUploaded -> "$capturedCount foto • Terupload ke CasaOS"
                                            else -> "$capturedCount foto diambil ($uploadedCount terupload)"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = when {
                                            capturedCount == 0 -> MaterialTheme.colorScheme.onSurfaceVariant
                                            isAllUploaded -> semantic.success
                                            else -> SafetyAmber
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Spacer(Modifier.width(8.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedIconButton(
                                    onClick = {
                                        if (activeCategory.requiresAssetId && trimmedId.isBlank()) {
                                            val lbl = activeCategory.assetIdLabel.ifBlank { "ID ${activeCategory.title}" }
                                            onShowMessage("Isi $lbl terlebih dahulu agar folder CasaOS terbuat otomatis")
                                            return@OutlinedIconButton
                                        }
                                        if (workLocation.isBlank()) {
                                            onShowMessage("Isi kolom Lokasi Pekerjaan terlebih dahulu")
                                            return@OutlinedIconButton
                                        }
                                        pendingGalleryRequest = CameraCaptureRequest(
                                            isSelfieAttendance = false,
                                            category = activeCategory,
                                            assetId = trimmedId,
                                            itemTitle = itemTitle
                                        )
                                        galleryPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("gallery_item_${activeCategory.code}_$index")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PhotoLibrary,
                                        contentDescription = "Upload $itemTitle dari galeri",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                if (isCompleted) {
                                    OutlinedButton(
                                        onClick = {
                                            if (activeCategory.requiresAssetId && trimmedId.isBlank()) {
                                                val lbl = activeCategory.assetIdLabel.ifBlank { "ID ${activeCategory.title}" }
                                                onShowMessage("Isi $lbl terlebih dahulu agar folder CasaOS terbuat otomatis")
                                                return@OutlinedButton
                                            }
                                            if (workLocation.isBlank()) {
                                                onShowMessage("Isi kolom Lokasi Pekerjaan terlebih dahulu")
                                                return@OutlinedButton
                                            }
                                            onOpenCamera(
                                                CameraCaptureRequest(
                                                    isSelfieAttendance = false,
                                                    category = activeCategory,
                                                    assetId = trimmedId,
                                                    itemTitle = itemTitle
                                                )
                                            )
                                        },
                                        shape = RoundedCornerShape(50.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("capture_item_${activeCategory.code}_$index")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = "Ambil ulang foto $itemTitle",
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Ulang", style = MaterialTheme.typography.labelLarge)
                                    }
                                } else {
                                    Button(
                                        onClick = {
                                            if (activeCategory.requiresAssetId && trimmedId.isBlank()) {
                                                val lbl = activeCategory.assetIdLabel.ifBlank { "ID ${activeCategory.title}" }
                                                onShowMessage("Isi $lbl terlebih dahulu agar folder CasaOS terbuat otomatis")
                                                return@Button
                                            }
                                            if (workLocation.isBlank()) {
                                                onShowMessage("Isi kolom Lokasi Pekerjaan terlebih dahulu")
                                                return@Button
                                            }
                                            onOpenCamera(
                                                CameraCaptureRequest(
                                                    isSelfieAttendance = false,
                                                    category = activeCategory,
                                                    assetId = trimmedId,
                                                    itemTitle = itemTitle
                                                )
                                            )
                                        },
                                        shape = RoundedCornerShape(50.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("capture_item_${activeCategory.code}_$index")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PhotoCamera,
                                            contentDescription = "Ambil foto $itemTitle",
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text("Foto", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(6.dp)) }
        }
    }
}
