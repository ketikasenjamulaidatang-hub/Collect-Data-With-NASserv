package com.example

import android.content.Context
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LocalFtthStore
import com.example.data.model.AppSettings
import com.example.data.model.CasaOsConfig
import com.example.data.model.DefaultFtthCatalog
import com.example.data.model.TechnicianProfile
import com.example.data.nas.CasaOsService
import com.example.data.preferences.ThemePreference
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.PhotoHistoryScreen
import com.example.ui.screens.TechnicianDashboardScreen
import com.example.ui.theme.FtthCollectorTheme
import com.example.ui.viewmodel.AdminTechAlert
import com.example.util.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertTrue("Expected non-blank app_name", appName.isNotBlank())
    }

    @Test
    fun `login screen starts empty and hides nas setup`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = LocalFtthStore(context)

        composeTestRule.setContent {
            FtthCollectorTheme(darkTheme = false) {
                AuthScreen(
                    store = store,
                    themePreference = ThemePreference.LIGHT,
                    onSelectThemePreference = {},
                    onLoginSuccess = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("login_username_input").assertTextEquals("")
        composeTestRule.onNodeWithTag("login_password_input").assertTextEquals("")
        composeTestRule.onNodeWithText("Atur Server CasaOS NAS").assertDoesNotExist()
        composeTestRule.onNodeWithText("Server CasaOS Terkonfigurasi").assertDoesNotExist()
    }

    @Test
    fun `local store seeds 13 fixed accounts and verifies passwords`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = LocalFtthStore(context)
        assertEquals(13, store.accounts.value.size)

        val adminRes = store.authenticate("admin", "adminftth")
        assertTrue("Expected admin login to succeed", adminRes.isSuccess)
        assertEquals("ADMIN", adminRes.getOrThrow().role)

        val wrongAdmin = store.authenticate("admin", "salah")
        assertTrue("Expected wrong admin password to fail", wrongAdmin.isFailure)

        val t01 = store.authenticate("teknisi01", "12345678")
        assertTrue("Expected teknisi01 login to succeed", t01.isSuccess)
        assertEquals("TEKNISI", t01.getOrThrow().role)

        val t12 = store.authenticate("teknisi12", "12345678")
        assertTrue("Expected teknisi12 login to succeed", t12.isSuccess)
        assertEquals("TEKNISI", t12.getOrThrow().role)

        val unknown = store.authenticate("teknisi13", "12345678")
        assertTrue("Expected teknisi13 to be rejected", unknown.isFailure)
    }

    @Test
    fun `casaos service validates urls sanitizes paths and roundtrips setup code`() {
        val service = CasaOsService()
        assertEquals("http://192.168.1.50:80", service.normalizeAndValidateBaseUrl("192.168.1.50:80/"))
        assertEquals("https://nas.example.com", service.normalizeAndValidateBaseUrl("https://nas.example.com/"))

        for (bad in listOf("javascript:alert(1)", "file:///etc/passwd", "ftp://192.168.1.1")) {
            try {
                service.normalizeAndValidateBaseUrl(bad)
                fail("Expected invalid scheme to throw for $bad")
            } catch (_: IllegalArgumentException) {
                // expected
            }
        }

        val joined = service.joinSafePath("/DATA/Collect Data Foto FTTH", listOf("../../etc", "Tiang 01"))
        assertTrue("Path must stay inside root", joined.startsWith("/DATA/Collect Data Foto FTTH/"))
        assertFalse("Path must not contain '..'", joined.contains(".."))

        val original = CasaOsConfig(
            serverUrl = "http://192.168.1.100:80",
            username = "masjarot",
            password = "secret-password-test",
            rootPath = "/DATA/FTTH"
        )
        val encoded = service.encodeSetupCode(original)
        assertTrue(encoded.startsWith(CasaOsService.SETUP_CODE_PREFIX))
        val decoded = service.decodeSetupCode(encoded)
        assertTrue(decoded.isSuccess)
        assertEquals(original, decoded.getOrThrow())
    }

    @Test
    fun `render dashboard screen with casaos selfie gallery and item description`() {
        val profile = TechnicianProfile(
            id = "admin",
            userId = "admin",
            email = "admin",
            fullName = "Admin Utama",
            techCode = "ADM-01",
            team = "Pusat",
            seatNumber = "1",
            role = "ADMIN",
            driveAccessGranted = true,
            active = true
        )
        val categoriesWithDesc = DefaultFtthCatalog.defaultCategories.mapIndexed { idx, cat ->
            if (idx == 0) cat.copy(itemDescriptions = mapOf("Tinggi cor" to "Foto cor tiang dengan meteran jelas"))
            else cat
        }

        composeTestRule.setContent {
            FtthCollectorTheme(darkTheme = false) {
                TechnicianDashboardScreen(
                    appSettings = AppSettings(id = "global", driveParentFolderId = "/DATA/FTTH"),
                    profile = profile,
                    roster = emptyList(),
                    selectedTechnicianName = "Admin Utama",
                    workLocation = "Blora",
                    currentGeo = GeoPoint(),
                    categories = categoriesWithDesc,
                    selectedCategoryId = categoriesWithDesc.first().id,
                    assetIdInputs = emptyMap(),
                    todayAttendance = null,
                    userPhotos = emptyList(),
                    isDriveConnected = true,
                    driveStatusMessage = null,
                    casaOsUrl = "http://192.168.1.100:80",
                    casaOsRootPath = "/DATA/FTTH",
                    themePreference = ThemePreference.LIGHT,
                    onSelectThemePreference = {},
                    onSelectTechnicianName = {},
                    onWorkLocationChange = {},
                    onUpdateGeo = {},
                    onRefreshGps = {},
                    onSelectCategory = {},
                    onAssetIdChange = { _, _ -> },
                    onNextAssetId = {},
                    onConnectDrive = {},
                    onOpenCamera = {},
                    onShowMessage = {},
                    onSignOut = {}
                )
            }
        }
        composeTestRule.onNodeWithText("Collect Foto FTTH").assertExists()
        composeTestRule.onNodeWithTag("dashboard_photo_list").performScrollToNode(hasTestTag("gallery_selfie_button"))
        composeTestRule.onNodeWithTag("gallery_selfie_button").assertExists()
        composeTestRule.onNodeWithTag("dashboard_photo_list").performScrollToNode(hasTestTag("open_target_drive_button"))
        composeTestRule.onNodeWithTag("open_target_drive_button").assertExists()
        composeTestRule.onNodeWithTag("dashboard_photo_list").performScrollToNode(hasText("Foto cor tiang dengan meteran jelas"))
        composeTestRule.onNodeWithText("Foto cor tiang dengan meteran jelas").assertExists()
        composeTestRule.onNodeWithTag("dashboard_photo_list").performScrollToNode(hasTestTag("gallery_item_A_0"))
        composeTestRule.onNodeWithTag("gallery_item_A_0").assertExists()
    }

    @Test
    fun `render admin panel screen with casaos tab and 13 accounts`() {
        val profile = TechnicianProfile(
            id = "admin",
            userId = "admin",
            email = "admin",
            fullName = "Admin Utama",
            techCode = "ADM-01",
            team = "Pusat",
            seatNumber = "1",
            role = "ADMIN",
            active = true
        )
        val alerts = listOf(
            AdminTechAlert(
                uid = "teknisi01",
                fullName = "Teknisi 01",
                email = "teknisi01",
                seatNumber = "2",
                eventLabel = "Teknisi login (Slot #2)",
                active = true,
                driveAccessGranted = true
            )
        )

        composeTestRule.setContent {
            FtthCollectorTheme(darkTheme = true) {
                AdminPanelScreen(
                    appSettings = AppSettings(id = "global"),
                    categories = DefaultFtthCatalog.defaultCategories,
                    roster = emptyList(),
                    technicians = listOf(profile),
                    seats = emptyList(),
                    casaOsConfig = CasaOsConfig(),
                    isCasaOsConnected = true,
                    isBusy = false,
                    onSaveSettings = {},
                    onSaveCasaOsConfig = {},
                    onTestCasaOs = {},
                    onSyncFromCasaOs = {},
                    onGenerateSetupCode = { "" },
                    onSaveCategory = { _, _ -> },
                    onDeleteCategory = {},
                    onSeedDefaults = {},
                    onAddRoster = { _, _ -> },
                    onToggleRoster = { _, _ -> },
                    onDeleteRoster = {},
                    onSetTechActive = { _, _ -> },
                    onResetTechPassword = { _, _ -> },
                    onSetTechAdmin = { _, _, _ -> },
                    adminTechAlerts = alerts
                )
            }
        }
        composeTestRule.onNodeWithText("Pilihan Foto").assertExists()
        composeTestRule.onNodeWithText("Teknisi (13)").assertExists()
        composeTestRule.onNodeWithText("CasaOS NAS").assertExists()
        composeTestRule.onNodeWithText("Notifikasi Teknisi Masuk / Login (1)").assertExists()
        composeTestRule.onNodeWithTag("approve_alert_teknisi01").assertExists()
        composeTestRule.onNodeWithTag("reject_alert_teknisi01").assertExists()
    }

    @Test
    fun `render photo history screen with new typography`() {
        composeTestRule.setContent {
            FtthCollectorTheme(darkTheme = false) {
                PhotoHistoryScreen(
                    photos = emptyList(),
                    isDriveConnected = false,
                    isBusy = false,
                    onConnectDrive = {},
                    onRetryAll = {},
                    onRetrySingle = {},
                    onDeleteRecord = {}
                )
            }
        }
        composeTestRule.onNodeWithText("Belum Ada Foto Diambil").assertExists()
    }
}
