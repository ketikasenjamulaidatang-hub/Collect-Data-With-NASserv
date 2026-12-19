package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.data.model.PhotoRecord
import com.example.data.model.UploadStatus
import com.example.data.preferences.ThemePreference
import com.example.ui.components.FtthTopHeader
import com.example.ui.components.TonalSectionCard
import com.example.ui.components.nextCycle
import com.example.ui.theme.AlertRed
import com.example.ui.theme.LocalFtthSemanticColors
import com.example.ui.theme.MonoTelemetrySmall
import com.example.ui.theme.SafetyAmber
import java.io.File
import java.util.Locale

@Composable
fun PhotoHistoryScreen(
    photos: List<PhotoRecord>,
    isDriveConnected: Boolean,
    isBusy: Boolean,
    onConnectDrive: () -> Unit,
    onRetryAll: () -> Unit,
    onRetrySingle: (PhotoRecord) -> Unit,
    onDeleteRecord: (String) -> Unit,
    technicianName: String = "",
    email: String = "",
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    onSelectThemePreference: (ThemePreference) -> Unit = {},
    onSignOut: () -> Unit = {}
) {
    val context = LocalContext.current
    val semantic = LocalFtthSemanticColors.current
    val pendingCount = photos.count { it.uploadStatus != UploadStatus.UPLOADED.name }

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilterCategory by remember { mutableStateOf("Semua") }
    var previewPhoto by remember { mutableStateOf<PhotoRecord?>(null) }
    var confirmDeletePhoto by remember { mutableStateOf<PhotoRecord?>(null) }

    val filterOptions = remember(photos) {
        val base = mutableListOf("Semua", "Foto Tiang", "ODP", "ODC", "OTB", "OTDR")
        photos.map { it.categoryTitle }.distinct().forEach { title ->
            if (title.isNotBlank() && base.none { it.equals(title, ignoreCase = true) }) {
                base.add(title)
            }
        }
        base
    }

    val filteredPhotos = remember(photos, searchQuery, selectedFilterCategory) {
        photos.filter { photo ->
            val matchesCat = selectedFilterCategory == "Semua" ||
                photo.categoryTitle.equals(selectedFilterCategory, ignoreCase = true)
            val q = searchQuery.trim()
            val matchesQuery = q.isBlank() ||
                photo.itemTitle.contains(q, ignoreCase = true) ||
                photo.assetId.contains(q, ignoreCase = true) ||
                photo.categoryTitle.contains(q, ignoreCase = true) ||
                photo.workLocation.contains(q, ignoreCase = true) ||
                photo.technicianName.contains(q, ignoreCase = true)
            matchesCat && matchesQuery
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FtthTopHeader(
            technicianName = technicianName,
            email = email,
            themePreference = themePreference,
            onCycleTheme = { onSelectThemePreference(themePreference.nextCycle()) },
            onSignOut = onSignOut,
            modifier = Modifier.widthIn(max = 680.dp)
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 2.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Material 3 Pill Search Bar
            item {
                Surface(
                    shape = RoundedCornerShape(50.dp),
                    color = semantic.elevatedSurface,
                    border = if (!semantic.isDark) BorderStroke(1.dp, semantic.cardBorder) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 16.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Cari riwayat",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Cari riwayat foto atau ID...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("history_search_input")
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Hapus pencarian",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Category Filter Chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filterOptions.forEach { category ->
                        val selected = selectedFilterCategory == category
                        FilterChip(
                            selected = selected,
                            onClick = { selectedFilterCategory = category },
                            leadingIcon = if (selected) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            label = {
                                Text(category, style = MaterialTheme.typography.labelLarge)
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }
            }

            // Compact Upload Status Action Bar (only if disconnected or pending uploads exist)
            if (!isDriveConnected || pendingCount > 0) {
                item {
                    TonalSectionCard(shape = RoundedCornerShape(16.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${photos.size} Foto • $pendingCount Menunggu Upload",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (isDriveConnected) "Siap sinkron ke CasaOS NAS" else "Atur server CasaOS untuk upload otomatis",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            if (!isDriveConnected) {
                                Button(
                                    onClick = onConnectDrive,
                                    shape = RoundedCornerShape(50.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("history_connect_drive_button")
                                ) {
                                    Text("Atur CasaOS")
                                }
                            } else if (pendingCount > 0) {
                                Button(
                                    onClick = onRetryAll,
                                    enabled = !isBusy,
                                    shape = RoundedCornerShape(50.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("history_upload_all_button")
                                ) {
                                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Upload ($pendingCount)")
                                }
                            }
                        }
                    }
                }
            }

            if (filteredPhotos.isEmpty()) {
                item {
                    TonalSectionCard(shape = RoundedCornerShape(16.dp)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CollectionsBookmark,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = if (photos.isEmpty()) "Belum Ada Foto Diambil" else "Tidak Ada Hasil Cocok",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (photos.isEmpty()) {
                                    "Buka tab Collect Foto untuk mengambil dokumentasi Tiang, ODP, ODC, OTB, atau OTDR."
                                } else {
                                    "Coba kata kunci ID atau pilih filter kategori lain."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredPhotos, key = { it.id }) { photo ->
                    val status = UploadStatus.fromRaw(photo.uploadStatus)
                    val statusColor = when (status) {
                        UploadStatus.UPLOADED -> semantic.success
                        UploadStatus.PENDING -> SafetyAmber
                        UploadStatus.FAILED -> AlertRed
                    }
                    val statusContainer = when (status) {
                        UploadStatus.UPLOADED -> semantic.successContainer
                        UploadStatus.PENDING -> SafetyAmber.copy(alpha = 0.16f)
                        UploadStatus.FAILED -> AlertRed.copy(alpha = 0.16f)
                    }

                    TonalSectionCard(shape = RoundedCornerShape(16.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val file = File(photo.localPath)
                            if (file.exists()) {
                                AsyncImage(
                                    model = file,
                                    contentDescription = photo.itemTitle,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(76.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { previewPhoto = photo }
                                )
                            } else {
                                Surface(
                                    color = semantic.elevatedSurface,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.size(76.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.CollectionsBookmark,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                val heading = buildString {
                                    append("${photo.categoryCode}. ${photo.itemTitle}")
                                    if (photo.assetId.isNotBlank()) {
                                        append(" • ${photo.assetId}")
                                    }
                                }
                                Text(
                                    text = heading,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Text(
                                    text = photo.capturedAtText,
                                    style = MonoTelemetrySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )

                                if (photo.latitude != 0.0 || photo.longitude != 0.0) {
                                    Text(
                                        text = String.format(Locale.US, "%.4f, %.4f", photo.latitude, photo.longitude),
                                        style = MonoTelemetrySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = statusContainer,
                                        shape = RoundedCornerShape(50.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (status == UploadStatus.UPLOADED) {
                                                    Icons.Rounded.CloudDone
                                                } else Icons.Rounded.CloudUpload,
                                                contentDescription = null,
                                                tint = statusColor,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = when (status) {
                                                    UploadStatus.UPLOADED -> "Terupload"
                                                    UploadStatus.PENDING -> "Tertunda"
                                                    UploadStatus.FAILED -> "Gagal"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = statusColor
                                            )
                                        }
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { previewPhoto = photo }) {
                                            Icon(
                                                imageVector = Icons.Rounded.Visibility,
                                                contentDescription = "Pratinjau foto",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        if (status != UploadStatus.UPLOADED) {
                                            IconButton(
                                                onClick = { onRetrySingle(photo) },
                                                enabled = !isBusy
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.CloudUpload,
                                                    contentDescription = "Upload ke CasaOS",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        } else if (!photo.driveWebLink.isNullOrBlank()) {
                                            IconButton(
                                                onClick = {
                                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(photo.driveWebLink))
                                                    context.startActivity(intent)
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.OpenInNew,
                                                    contentDescription = "Buka di CasaOS Files",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { confirmDeletePhoto = photo },
                                            modifier = Modifier.testTag("delete_photo_${photo.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Hapus catatan foto",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Material 3 Rounded-3xl Image Preview Dialog
    val activePreview = previewPhoto
    if (activePreview != null) {
        Dialog(onDismissRequest = { previewPhoto = null }) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "${activePreview.categoryCode}. ${activePreview.itemTitle}",
                        style = MaterialTheme.typography.titleLarge
                    )
                    val file = File(activePreview.localPath)
                    if (file.exists()) {
                        AsyncImage(
                            model = file,
                            contentDescription = activePreview.itemTitle,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(300.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (activePreview.assetId.isNotBlank()) {
                            Text("ID: ${activePreview.assetId}", style = MonoTelemetrySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(activePreview.capturedAtText, style = MonoTelemetrySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(activePreview.driveFolderPath, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                    ) {
                        if (!activePreview.driveWebLink.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(activePreview.driveWebLink))
                                    context.startActivity(intent)
                                },
                                shape = RoundedCornerShape(50.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Lihat CasaOS")
                            }
                        }
                        Button(
                            onClick = { previewPhoto = null },
                            shape = RoundedCornerShape(50.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Tutup")
                        }
                    }
                }
            }
        }
    }

    // Material 3 Rounded-3xl Delete Confirmation Dialog
    val deleteTarget = confirmDeletePhoto
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { confirmDeletePhoto = null },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Hapus Riwayat Foto?") },
            text = {
                Text("Catatan '${deleteTarget.itemTitle}' akan dihapus dari riwayat aplikasi.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteRecord(deleteTarget.id)
                        confirmDeletePhoto = null
                    },
                    shape = RoundedCornerShape(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmDeletePhoto = null },
                    shape = RoundedCornerShape(50.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Batal")
                }
            }
        )
    }
}
