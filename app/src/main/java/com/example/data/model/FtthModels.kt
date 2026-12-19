package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole {
    TEKNISI,
    ADMIN;

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TEKNISI
    }
}

enum class UploadStatus {
    PENDING,
    UPLOADED,
    FAILED;

    companion object {
        fun fromRaw(raw: String?): UploadStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class SeatSlot(
    @DocumentId val id: String = "",
    val seatNumber: String = "",
    val uid: String = "",
    val fullName: String = "",
    val email: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TechnicianProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val fullName: String = "",
    val techCode: String = "",
    val phone: String = "",
    val team: String = "",
    val seatNumber: String = "1",
    val role: String = UserRole.TEKNISI.name,
    val active: Boolean = true,
    val driveAccessGranted: Boolean = false,
    val driveFolderUrl: String = "",
    val lastLoginText: String = "",
    val passwordSalt: String = "",
    val passwordHash: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RosterEntry(
    @DocumentId val id: String = "",
    val name: String = "",
    val team: String = "",
    val active: Boolean = true,
    val linkedUid: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class CasaOsConfig(
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val rootPath: String = "/DATA/Collect Data Foto FTTH"
) {
    val isConfigured: Boolean
        get() = serverUrl.isNotBlank() && username.isNotBlank() && password.isNotBlank()
}

@Keep
@IgnoreExtraProperties
data class AppSettings(
    @DocumentId val id: String = "",
    val appTitle: String = "Collect Data Foto FTTH",
    val subtitle: String = "by mas jarot v1",
    val driveRootFolderName: String = "Collect Data Foto FTTH",
    val driveParentFolderId: String = "/DATA/Collect Data Foto FTTH",
    val casaOsUrl: String = "",
    val casaOsUsername: String = "",
    val maxUsers: Long = 13L,
    val requireSelfieCheckIn: Boolean = true,
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PhotoCategory(
    @DocumentId val id: String = "",
    val code: String = "",
    val title: String = "",
    val driveFolderName: String = "",
    val requiresAssetId: Boolean = false,
    val assetIdLabel: String = "",
    val sortOrder: Long = 0L,
    val active: Boolean = true,
    val items: List<String> = emptyList(),
    val itemDescriptions: Map<String, String> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AttendanceRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val technicianName: String = "",
    val googleEmail: String = "",
    val workLocation: String = "",
    val dateKey: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val driveFileId: String? = null,
    val driveFolderPath: String = "",
    val driveWebLink: String? = null,
    val localPath: String = "",
    val uploadStatus: String = UploadStatus.PENDING.name,
    val capturedAtText: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PhotoRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val technicianName: String = "",
    val googleEmail: String = "",
    val workLocation: String = "",
    val categoryCode: String = "",
    val categoryTitle: String = "",
    val assetId: String = "",
    val itemTitle: String = "",
    val driveFolderPath: String = "",
    val driveFileId: String? = null,
    val driveWebLink: String? = null,
    val localPath: String = "",
    val uploadStatus: String = UploadStatus.PENDING.name,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val capturedAtText: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object DefaultFtthCatalog {
    const val BOOTSTRAPPED_ADMIN_EMAIL = "ketikasenjamulaidatang@gmail.com"
    const val MAX_USER_SLOTS = 13

    val defaultCategories: List<PhotoCategory> = listOf(
        PhotoCategory(
            id = "cat_a_tiang",
            code = "A",
            title = "Foto Tiang",
            driveFolderName = "Foto Tiang",
            requiresAssetId = true,
            assetIdLabel = "ID Tiang",
            sortOrder = 1L,
            active = true,
            items = listOf(
                "Tinggi cor",
                "Lebar cor",
                "Tinggi cor + meteran",
                "Lebar cor + meteran",
                "Label tiang",
                "Foto tiang full",
                "Aksesoris tiang"
            )
        ),
        PhotoCategory(
            id = "cat_b_odp",
            code = "B",
            title = "ODP",
            driveFolderName = "ODP",
            requiresAssetId = false,
            assetIdLabel = "ID ODP (Opsional)",
            sortOrder = 2L,
            active = true,
            items = listOf(
                "ODP TERBUKA + OPM",
                "ODP TERTUTUP",
                "Port Input",
                "Port 1",
                "Port 2",
                "Port 3",
                "Port 4",
                "Port 5",
                "Port 6",
                "Port 7",
                "Port 8"
            )
        ),
        PhotoCategory(
            id = "cat_c_odc",
            code = "C",
            title = "ODC",
            driveFolderName = "ODC",
            requiresAssetId = false,
            assetIdLabel = "ID ODC (Opsional)",
            sortOrder = 3L,
            active = true,
            items = listOf(
                "ODC TERBUKA + OPM LDA 1550",
                "ODC TERTUTUP",
                "Port Input",
                "Port 1",
                "Port 2",
                "Port 3",
                "Port 4"
            )
        ),
        PhotoCategory(
            id = "cat_d_otb",
            code = "D",
            title = "OTB",
            driveFolderName = "OTB",
            requiresAssetId = false,
            assetIdLabel = "ID OTB (Opsional)",
            sortOrder = 4L,
            active = true,
            items = listOf(
                "OTB TERBUKA+OPM LAMDA 1550",
                "OTB TERTUTUP"
            )
        ),
        PhotoCategory(
            id = "cat_e_otdr",
            code = "E",
            title = "OTDR",
            driveFolderName = "OTDR",
            requiresAssetId = false,
            assetIdLabel = "ID Core / Link (Opsional)",
            sortOrder = 5L,
            active = true,
            items = listOf(
                "LAMDA 1550",
                "LAMDA 1310"
            )
        )
    )
}
