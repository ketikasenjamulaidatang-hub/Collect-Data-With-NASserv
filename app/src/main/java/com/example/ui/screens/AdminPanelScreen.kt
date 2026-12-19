package com.example.ui.screens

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.ListAlt
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppSettings
import com.example.data.model.CasaOsConfig
import com.example.data.model.DefaultFtthCatalog
import com.example.data.model.PhotoCategory
import com.example.data.model.RosterEntry
import com.example.data.model.SeatSlot
import com.example.data.model.TechnicianProfile
import com.example.data.nas.CasaOsService
import com.example.data.preferences.ThemePreference
import com.example.ui.components.FtthTopHeader
import com.example.ui.components.TonalSectionCard
import com.example.ui.components.nextCycle
import com.example.ui.theme.LocalFtthSemanticColors
import com.example.ui.theme.MonoTelemetrySmall
import com.example.ui.theme.SafetyAmber
import com.example.ui.viewmodel.AdminTechAlert

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPanelScreen(
    appSettings: AppSettings,
    categories: List<PhotoCategory>,
    roster: List<RosterEntry>,
    technicians: List<TechnicianProfile>,
    seats: List<SeatSlot>,
    casaOsConfig: CasaOsConfig,
    isCasaOsConnected: Boolean,
    isBusy: Boolean,
    onSaveSettings: (AppSettings) -> Unit,
    onSaveCasaOsConfig: (CasaOsConfig) -> Unit,
    onTestCasaOs: (CasaOsConfig) -> Unit,
    onSyncFromCasaOs: () -> Unit,
    onGenerateSetupCode: () -> String,
    onSaveCategory: (PhotoCategory, Boolean) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onSeedDefaults: () -> Unit,
    onAddRoster: (String, String) -> Unit,
    onToggleRoster: (String, Boolean) -> Unit,
    onDeleteRoster: (String) -> Unit,
    onSetTechActive: (String, Boolean) -> Unit,
    onResetTechPassword: (String, String) -> Unit,
    onSetTechAdmin: (String, String, Boolean) -> Unit,
    technicianName: String = "Admin",
    email: String = "admin",
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    onSelectThemePreference: (ThemePreference) -> Unit = {},
    onSignOut: () -> Unit = {},
    adminTechAlerts: List<AdminTechAlert> = emptyList(),
    onDismissAdminAlert: (String) -> Unit = {}
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var editingCategory by remember { mutableStateOf<PhotoCategory?>(null) }
    var isCreatingCategory by remember { mutableStateOf(false) }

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

        SecondaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.background,
            modifier = Modifier.widthIn(max = 680.dp)
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Pilihan Foto", maxLines = 1) },
                icon = { Icon(Icons.Rounded.ListAlt, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("admin_tab_categories")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Teknisi (13)", maxLines = 1) },
                icon = { Icon(Icons.Rounded.Group, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("admin_tab_technicians")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("CasaOS NAS", maxLines = 1) },
                icon = { Icon(Icons.Rounded.Dns, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("admin_tab_casaos")
            )
        }

        if (adminTechAlerts.isNotEmpty()) {
            AdminTechAlertsBanner(
                alerts = adminTechAlerts,
                isCasaOsConnected = isCasaOsConnected,
                onApprove = { alert ->
                    onSetTechActive(alert.uid, true)
                    if (!isCasaOsConnected) {
                        selectedTab = 2
                    }
                    onDismissAdminAlert(alert.uid)
                },
                onDisableTech = { alert ->
                    onSetTechActive(alert.uid, false)
                    onDismissAdminAlert(alert.uid)
                },
                onDismissAlert = onDismissAdminAlert,
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            when (selectedTab) {
                0 -> AdminCategoriesTab(
                    categories = categories,
                    isBusy = isBusy,
                    onAddClick = {
                        editingCategory = PhotoCategory(
                            code = ('A' + categories.size).toString(),
                            sortOrder = (categories.size + 1).toLong(),
                            active = true,
                            items = listOf("Foto 1")
                        )
                        isCreatingCategory = true
                    },
                    onEditClick = { cat ->
                        editingCategory = cat
                        isCreatingCategory = false
                    },
                    onDeleteClick = onDeleteCategory,
                    onSeedDefaults = onSeedDefaults
                )

                1 -> AdminTechniciansTab(
                    roster = roster,
                    technicians = technicians,
                    seats = seats,
                    onAddRoster = onAddRoster,
                    onToggleRoster = onToggleRoster,
                    onDeleteRoster = onDeleteRoster,
                    onSetTechActive = onSetTechActive,
                    onResetTechPassword = onResetTechPassword,
                    onSetTechAdmin = onSetTechAdmin
                )

                2 -> AdminCasaOsSettingsTab(
                    appSettings = appSettings,
                    casaOsConfig = casaOsConfig,
                    isCasaOsConnected = isCasaOsConnected,
                    isBusy = isBusy,
                    onSaveSettings = onSaveSettings,
                    onSaveCasaOsConfig = onSaveCasaOsConfig,
                    onTestCasaOs = onTestCasaOs,
                    onSyncFromCasaOs = onSyncFromCasaOs,
                    onGenerateSetupCode = onGenerateSetupCode
                )
            }
        }
    }

    if (editingCategory != null) {
        CategoryEditorDialog(
            initialCategory = editingCategory!!,
            isNew = isCreatingCategory,
            onDismiss = { editingCategory = null },
            onSave = { updated ->
                onSaveCategory(updated, isCreatingCategory)
                editingCategory = null
            }
        )
    }
}

@Composable
private fun AdminTechAlertsBanner(
    alerts: List<AdminTechAlert>,
    isCasaOsConnected: Boolean,
    onApprove: (AdminTechAlert) -> Unit,
    onDisableTech: (AdminTechAlert) -> Unit,
    onDismissAlert: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalFtthSemanticColors.current
    TonalSectionCard(
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = SafetyAmber,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Notifikasi Teknisi Masuk / Login (${alerts.size})",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
            }

            alerts.take(3).forEach { alert ->
                Surface(
                    color = semantic.elevatedSurface,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${alert.fullName} (Slot #${alert.seatNumber})",
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${alert.email} • ${alert.eventLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onDismissAlert(alert.uid) },
                                modifier = Modifier.testTag("dismiss_alert_${alert.uid}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Tutup notifikasi ${alert.fullName}"
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onApprove(alert) },
                                shape = RoundedCornerShape(50.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = semantic.success,
                                    contentColor = semantic.onSuccess
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("approve_alert_${alert.uid}")
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (!isCasaOsConnected) "Aktifkan & Atur CasaOS" else "Aktifkan Teknisi",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            OutlinedButton(
                                onClick = { onDisableTech(alert) },
                                shape = RoundedCornerShape(50.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("reject_alert_${alert.uid}")
                            ) {
                                Text("Nonaktifkan", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminCategoriesTab(
    categories: List<PhotoCategory>,
    isBusy: Boolean,
    onAddClick: () -> Unit,
    onEditClick: (PhotoCategory) -> Unit,
    onDeleteClick: (String) -> Unit,
    onSeedDefaults: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onAddClick,
                    shape = RoundedCornerShape(50.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("admin_add_category_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Tambah Kategori")
                }
                OutlinedButton(
                    onClick = onSeedDefaults,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(50.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("admin_seed_defaults_button")
                ) {
                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Default A-E")
                }
            }
        }

        item {
            TonalSectionCard(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ListAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text("Kategori Dokumentasi (${categories.size})", style = MaterialTheme.typography.titleMedium)
                    }

                    categories.forEachIndexed { idx, cat ->
                        if (idx > 0) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "${cat.code}. ${cat.title} (${cat.items.size} foto)",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                val descInfo = if (cat.itemDescriptions.isNotEmpty()) {
                                    " • ${cat.itemDescriptions.size} deskripsi"
                                } else ""
                                Text(
                                    text = "Folder NAS: ${cat.driveFolderName} • ${if (cat.requiresAssetId) "Wajib ${cat.assetIdLabel}" else "Opsional ID"}$descInfo",
                                    style = MonoTelemetrySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = cat.items.joinToString(", "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onEditClick(cat) },
                                    modifier = Modifier.testTag("edit_category_${cat.code}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Settings,
                                        contentDescription = "Edit kategori",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteClick(cat.id) },
                                    modifier = Modifier.testTag("delete_category_${cat.code}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Hapus kategori",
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

private data class EditablePhotoItem(
    val title: String,
    val description: String
)

@Composable
private fun CategoryEditorDialog(
    initialCategory: PhotoCategory,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (PhotoCategory) -> Unit
) {
    val semantic = LocalFtthSemanticColors.current
    var code by remember { mutableStateOf(initialCategory.code) }
    var title by remember { mutableStateOf(initialCategory.title) }
    var driveFolderName by remember { mutableStateOf(initialCategory.driveFolderName) }
    var requiresAssetId by remember { mutableStateOf(initialCategory.requiresAssetId) }
    var assetIdLabel by remember { mutableStateOf(initialCategory.assetIdLabel) }
    var active by remember { mutableStateOf(initialCategory.active) }
    var newItemText by remember { mutableStateOf("") }
    var newItemDescription by remember { mutableStateOf("") }
    val editableItems = remember {
        mutableStateListOf<EditablePhotoItem>().apply {
            initialCategory.items.forEach { itemTitle ->
                add(
                    EditablePhotoItem(
                        title = itemTitle,
                        description = initialCategory.itemDescriptions[itemTitle].orEmpty()
                    )
                )
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text(if (isNew) "Tambah Kategori Foto" else "Edit Kategori ${initialCategory.code}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it.uppercase().take(4) },
                        label = { Text("Kode") },
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        modifier = Modifier.weight(0.3f)
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = {
                            title = it
                            if (driveFolderName.isBlank() || driveFolderName == initialCategory.title) {
                                driveFolderName = it
                            }
                        },
                        label = { Text("Judul Kategori") },
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        modifier = Modifier.weight(0.7f)
                    )
                }

                OutlinedTextField(
                    value = driveFolderName,
                    onValueChange = { driveFolderName = it },
                    label = { Text("Nama Folder di CasaOS NAS") },
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Wajib input ID (buat subfolder ID)", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = requiresAssetId, onCheckedChange = { requiresAssetId = it })
                }

                OutlinedTextField(
                    value = assetIdLabel,
                    onValueChange = { assetIdLabel = it },
                    label = { Text("Label Kolom ID (mis. ID Tiang)") },
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Kategori Aktif", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = active, onCheckedChange = { active = it })
                }

                Text("Daftar Pilihan & Deskripsi Foto:", style = MaterialTheme.typography.titleMedium)

                editableItems.forEachIndexed { idx, entry ->
                    Surface(
                        color = semantic.elevatedSurface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedTextField(
                                    value = entry.title,
                                    onValueChange = { newTitle ->
                                        editableItems[idx] = entry.copy(title = newTitle.take(80))
                                    },
                                    label = { Text("Pilihan ${idx + 1}") },
                                    shape = RoundedCornerShape(10.dp),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { editableItems.removeAt(idx) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Hapus pilihan foto")
                                }
                            }
                            OutlinedTextField(
                                value = entry.description,
                                onValueChange = { newDesc ->
                                    editableItems[idx] = entry.copy(description = newDesc.take(160))
                                },
                                label = { Text("Deskripsi / Panduan Foto (Opsional)") },
                                placeholder = { Text("Misal: Ambil tampak depan + label terlihat jelas") },
                                shape = RoundedCornerShape(10.dp),
                                maxLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                OutlinedTextField(
                    value = newItemText,
                    onValueChange = { newItemText = it },
                    label = { Text("Tambah Pilihan Foto Baru") },
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newItemDescription,
                    onValueChange = { newItemDescription = it },
                    label = { Text("Deskripsi Pilihan Baru (Opsional)") },
                    shape = RoundedCornerShape(12.dp),
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        val cleanTitle = newItemText.trim().take(80)
                        if (cleanTitle.isNotBlank()) {
                            editableItems.add(
                                EditablePhotoItem(
                                    title = cleanTitle,
                                    description = newItemDescription.trim().take(160)
                                )
                            )
                            newItemText = ""
                            newItemDescription = ""
                        }
                    },
                    shape = RoundedCornerShape(50.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("add_category_item_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Tambah Pilihan ke Daftar")
                }
            }
        },
        confirmButton = {
            val cleanedItems = editableItems.map { it.title.trim().take(80) }.filter { it.isNotBlank() }
            Button(
                onClick = {
                    val descMap = editableItems
                        .filter { it.title.trim().isNotBlank() && it.description.trim().isNotBlank() }
                        .associate { it.title.trim().take(80) to it.description.trim().take(160) }
                    onSave(
                        initialCategory.copy(
                            code = code.ifBlank { "X" },
                            title = title.ifBlank { "Kategori Baru" },
                            driveFolderName = driveFolderName.ifBlank { title.ifBlank { "Kategori" } },
                            requiresAssetId = requiresAssetId,
                            assetIdLabel = assetIdLabel,
                            active = active,
                            items = cleanedItems,
                            itemDescriptions = descMap
                        )
                    )
                },
                enabled = title.isNotBlank() && cleanedItems.isNotEmpty(),
                shape = RoundedCornerShape(50.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(50.dp),
                modifier = Modifier.height(48.dp)
            ) { Text("Batal") }
        }
    )
}

@Composable
private fun AdminTechniciansTab(
    roster: List<RosterEntry>,
    technicians: List<TechnicianProfile>,
    seats: List<SeatSlot>,
    onAddRoster: (String, String) -> Unit,
    onToggleRoster: (String, Boolean) -> Unit,
    onDeleteRoster: (String) -> Unit,
    onSetTechActive: (String, Boolean) -> Unit,
    onResetTechPassword: (String, String) -> Unit,
    onSetTechAdmin: (String, String, Boolean) -> Unit
) {
    val semantic = LocalFtthSemanticColors.current
    var newTechName by remember { mutableStateOf("") }
    var newTechTeam by remember { mutableStateOf("Tim FTTH") }
    var pendingResetTech by remember { mutableStateOf<TechnicianProfile?>(null) }
    var newPasswordInput by remember { mutableStateOf("") }
    var showNewPassword by remember { mutableStateOf(false) }
    val occupiedCount = maxOf(seats.size, technicians.size)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TonalSectionCard(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Group, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Text("Daftar & Kuota User", style = MaterialTheme.typography.titleMedium)
                        }
                        Surface(
                            color = semantic.successContainer,
                            shape = RoundedCornerShape(50.dp)
                        ) {
                            Text(
                                text = "$occupiedCount / ${DefaultFtthCatalog.MAX_USER_SLOTS} Akun",
                                style = MonoTelemetrySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = semantic.success,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = "13 akun tetap sudah tersedia: 1 Admin (username: admin) dan 12 Client (teknisi01 sampai teknisi12). Admin dapat mengaktifkan, menonaktifkan, atau reset password setiap akun.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newTechName,
                            onValueChange = { newTechName = it },
                            label = { Text("Nama Teknisi (Dropdown)") },
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("admin_new_roster_name")
                        )
                        OutlinedTextField(
                            value = newTechTeam,
                            onValueChange = { newTechTeam = it },
                            label = { Text("Tim") },
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                            modifier = Modifier.weight(0.6f)
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            if (newTechName.trim().length >= 2) {
                                onAddRoster(newTechName.trim(), newTechTeam.trim())
                                newTechName = ""
                            }
                        },
                        shape = RoundedCornerShape(50.dp),
                        modifier = Modifier.height(48.dp).testTag("admin_add_roster_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Tambah Nama Dropdown")
                    }
                }
            }
        }

        if (roster.isNotEmpty()) {
            item {
                TonalSectionCard(shape = RoundedCornerShape(16.dp)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Nama di Dropdown (${roster.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
                        roster.forEachIndexed { idx, entry ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                    modifier = Modifier.padding(vertical = 6.dp)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.name, style = MaterialTheme.typography.titleMedium)
                                    Text(entry.team, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(
                                        checked = entry.active,
                                        onCheckedChange = { onToggleRoster(entry.id, it) }
                                    )
                                    IconButton(onClick = { onDeleteRoster(entry.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus nama", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                "13 Akun Tetap (${technicians.size}/${DefaultFtthCatalog.MAX_USER_SLOTS})",
                style = MaterialTheme.typography.titleMedium
            )
        }

        items(technicians, key = { it.id }) { tech ->
            val isPrimaryAdmin = tech.userId.equals("admin", ignoreCase = true)
            val isTechAdmin = tech.role == "ADMIN" || isPrimaryAdmin

            TonalSectionCard(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Slot #${tech.seatNumber} • ${tech.fullName} (${tech.techCode})",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Username: ${tech.userId}",
                                style = MonoTelemetrySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Tim: ${tech.team.ifBlank { "Tim FTTH" }} • Upload ke CasaOS NAS",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (tech.lastLoginText.isNotBlank()) {
                                Text("Login terakhir: ${tech.lastLoginText}", style = MonoTelemetrySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Surface(
                            color = if (isTechAdmin) SafetyAmber.copy(alpha = 0.2f) else semantic.successContainer,
                            shape = RoundedCornerShape(50.dp)
                        ) {
                            Text(
                                text = if (isTechAdmin) "ADMIN" else "TEKNISI",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isTechAdmin) SafetyAmber else semantic.success,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isPrimaryAdmin) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Aktif", style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.width(6.dp))
                                Switch(
                                    checked = tech.active,
                                    onCheckedChange = { onSetTechActive(tech.userId, it) },
                                    modifier = Modifier.testTag("toggle_active_${tech.userId}")
                                )
                            }
                        } else {
                            Text(
                                text = "Akun Admin Utama",
                                style = MaterialTheme.typography.labelSmall,
                                color = SafetyAmber
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (!isPrimaryAdmin) {
                                OutlinedButton(
                                    onClick = { onSetTechAdmin(tech.userId, tech.userId, !isTechAdmin) },
                                    shape = RoundedCornerShape(50.dp),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(if (isTechAdmin) "Cabut Admin" else "Admin")
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    pendingResetTech = tech
                                    newPasswordInput = ""
                                    showNewPassword = false
                                },
                                shape = RoundedCornerShape(50.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("reset_password_${tech.userId}")
                            ) {
                                Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Password")
                            }
                        }
                    }
                }
            }
        }
    }

    val resetTarget = pendingResetTech
    if (resetTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingResetTech = null },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Ubah Password ${resetTarget.userId}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Masukkan password baru untuk akun ${resetTarget.fullName} (${resetTarget.userId}). Minimal 4 karakter.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newPasswordInput,
                        onValueChange = { newPasswordInput = it },
                        label = { Text("Password Baru") },
                        singleLine = true,
                        visualTransformation = if (showNewPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showNewPassword = !showNewPassword }) {
                                Icon(
                                    imageVector = if (showNewPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showNewPassword) "Sembunyikan password" else "Tampilkan password"
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reset_password_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onResetTechPassword(resetTarget.userId, newPasswordInput)
                        pendingResetTech = null
                    },
                    enabled = newPasswordInput.length >= 4,
                    shape = RoundedCornerShape(50.dp),
                    modifier = Modifier.height(48.dp).testTag("reset_password_confirm_button")
                ) {
                    Text("Simpan Password")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingResetTech = null },
                    shape = RoundedCornerShape(50.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun AdminCasaOsSettingsTab(
    appSettings: AppSettings,
    casaOsConfig: CasaOsConfig,
    isCasaOsConnected: Boolean,
    isBusy: Boolean,
    onSaveSettings: (AppSettings) -> Unit,
    onSaveCasaOsConfig: (CasaOsConfig) -> Unit,
    onTestCasaOs: (CasaOsConfig) -> Unit,
    onSyncFromCasaOs: () -> Unit,
    onGenerateSetupCode: () -> String
) {
    val semantic = LocalFtthSemanticColors.current
    val clipboardManager = LocalClipboardManager.current

    var appTitle by remember(appSettings) { mutableStateOf(appSettings.appTitle) }
    var subtitle by remember(appSettings) { mutableStateOf(appSettings.subtitle) }
    var requireSelfie by remember(appSettings) { mutableStateOf(appSettings.requireSelfieCheckIn) }

    var serverUrl by remember(casaOsConfig) { mutableStateOf(casaOsConfig.serverUrl) }
    var nasUsername by remember(casaOsConfig) { mutableStateOf(casaOsConfig.username) }
    var nasPassword by remember(casaOsConfig) { mutableStateOf(casaOsConfig.password) }
    var rootPath by remember(casaOsConfig) {
        mutableStateOf(casaOsConfig.rootPath.ifBlank { CasaOsService.DEFAULT_ROOT_PATH })
    }
    var showNasPassword by remember { mutableStateOf(false) }
    var setupNotice by remember { mutableStateOf<String?>(null) }

    val draftConfig = CasaOsConfig(
        serverUrl = serverUrl.trim(),
        username = nasUsername.trim(),
        password = nasPassword,
        rootPath = rootPath.trim().ifBlank { CasaOsService.DEFAULT_ROOT_PATH }
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TonalSectionCard(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Dns, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Text("Server CasaOS NAS", style = MaterialTheme.typography.titleMedium)
                        }
                        Surface(
                            color = if (isCasaOsConnected) semantic.successContainer else SafetyAmber.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(50.dp)
                        ) {
                            Text(
                                text = if (isCasaOsConnected) "✓ Terhubung" else "Belum Aktif",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isCasaOsConnected) semantic.success else SafetyAmber,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        "Semua foto teknisi (1 Admin + 12 Client) diupload langsung ke server CasaOS Anda melalui jaringan LAN, Tailscale, atau domain Cloudflare Tunnel.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it; setupNotice = null },
                        label = { Text("URL Server CasaOS (Cloudflare / LAN)") },
                        placeholder = { Text("https://nas.domainanda.com") },
                        shape = RoundedCornerShape(12.dp),
                        textStyle = MonoTelemetrySmall,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_casaos_url_input")
                    )

                    OutlinedTextField(
                        value = nasUsername,
                        onValueChange = { nasUsername = it; setupNotice = null },
                        label = { Text("Username CasaOS") },
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_casaos_user_input")
                    )

                    OutlinedTextField(
                        value = nasPassword,
                        onValueChange = { nasPassword = it; setupNotice = null },
                        label = { Text("Password CasaOS") },
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        visualTransformation = if (showNasPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showNasPassword = !showNasPassword }) {
                                Icon(
                                    imageVector = if (showNasPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showNasPassword) "Sembunyikan password" else "Tampilkan password"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("admin_casaos_pass_input")
                    )

                    OutlinedTextField(
                        value = rootPath,
                        onValueChange = { rootPath = it; setupNotice = null },
                        label = { Text("Folder Tujuan di CasaOS") },
                        placeholder = { Text("/DATA/Collect Data Foto FTTH") },
                        shape = RoundedCornerShape(12.dp),
                        textStyle = MonoTelemetrySmall,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_casaos_root_input")
                    )

                    Button(
                        onClick = {
                            if (draftConfig.isConfigured) {
                                onSaveCasaOsConfig(draftConfig)
                                setupNotice = "Menyimpan & menguji koneksi CasaOS..."
                            } else {
                                setupNotice = "Lengkapi URL, username, dan password CasaOS dulu"
                            }
                        },
                        enabled = !isBusy,
                        shape = RoundedCornerShape(50.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = semantic.success,
                            contentColor = semantic.onSuccess
                        ),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_save_test_casaos_button")
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Simpan & Tes CasaOS")
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (draftConfig.isConfigured) {
                                    onTestCasaOs(draftConfig)
                                } else {
                                    setupNotice = "Isi data CasaOS sebelum mengetes"
                                }
                            },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(50.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("admin_test_casaos_button")
                        ) {
                            Text("Tes Ulang", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onSyncFromCasaOs,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(50.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("admin_sync_casaos_button")
                        ) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sinkron NAS", maxLines = 1)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            val code = onGenerateSetupCode()
                            if (code.isNotBlank()) {
                                clipboardManager.setText(AnnotatedString(code))
                                setupNotice = "✓ Kode Setup CasaOS disalin! Tempel di HP 12 teknisi."
                            } else {
                                setupNotice = "Simpan & tes konfigurasi CasaOS dulu sebelum menyalin kode."
                            }
                        },
                        shape = RoundedCornerShape(50.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_copy_setup_code_button")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Salin Kode Setup Teknisi")
                    }

                    if (!setupNotice.isNullOrBlank()) {
                        Text(
                            text = setupNotice.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (setupNotice?.startsWith("✓") == true) semantic.success else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            TonalSectionCard(shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Identitas & Kontrol Aplikasi", style = MaterialTheme.typography.titleMedium)

                    OutlinedTextField(
                        value = appTitle,
                        onValueChange = { appTitle = it },
                        label = { Text("Judul Aplikasi") },
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = subtitle,
                        onValueChange = { subtitle = it },
                        label = { Text("Subjudul / Versi") },
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tampilkan Kartu Selfie Absen Masuk", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = requireSelfie, onCheckedChange = { requireSelfie = it })
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(
                            onClick = {
                                onSaveSettings(
                                    appSettings.copy(
                                        appTitle = appTitle,
                                        subtitle = subtitle,
                                        driveRootFolderName = rootPath.trim().substringAfterLast('/').ifBlank { "Collect Data Foto FTTH" },
                                        driveParentFolderId = rootPath.trim().ifBlank { CasaOsService.DEFAULT_ROOT_PATH },
                                        casaOsUrl = serverUrl.trim(),
                                        casaOsUsername = nasUsername.trim(),
                                        maxUsers = 13L,
                                        requireSelfieCheckIn = requireSelfie
                                    )
                                )
                            },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(50.dp),
                            modifier = Modifier.height(48.dp).testTag("admin_save_settings_button")
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Simpan")
                        }
                    }
                }
            }
        }
    }
}
