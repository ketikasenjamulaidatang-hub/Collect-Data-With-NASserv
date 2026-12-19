package com.example.data.nas

import android.util.Base64
import com.example.data.model.CasaOsConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class CasaOsUploadResult(
    val remotePath: String,
    val folderPath: String,
    val fileName: String,
    val webViewUrl: String
)

private data class CasaOsSession(
    val baseUrl: String,
    val accessToken: String,
    val useBearerPrefix: Boolean
)

class CasaOsService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val jpegMediaType = "image/jpeg".toMediaType()
    private val plainJsonFileMediaType = "application/json".toMediaType()

    @Volatile
    private var cachedSession: CasaOsSession? = null

    @Volatile
    private var cachedSessionKey: String = ""

    fun invalidateSession() {
        cachedSession = null
        cachedSessionKey = ""
    }

    fun normalizeAndValidateBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isBlank()) return ""
        val lower = trimmed.lowercase()
        val hasExplicitHttpScheme = lower.startsWith("http://") || lower.startsWith("https://")
        val hasOtherScheme = (!hasExplicitHttpScheme && trimmed.contains("://")) ||
            Regex("^(javascript|data|vbscript|file|content|ftp|mailto|about|blob):", RegexOption.IGNORE_CASE)
                .containsMatchIn(trimmed)
        if (hasOtherScheme) {
            throw IllegalArgumentException("URL CasaOS hanya boleh memakai http:// atau https://")
        }
        val withScheme = if (hasExplicitHttpScheme) trimmed else "http://$trimmed"
        val uri = try {
            URI(withScheme)
        } catch (_: Exception) {
            throw IllegalArgumentException("Format URL CasaOS tidak valid. Contoh: http://192.168.1.100:80")
        }
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "http" && scheme != "https") {
            throw IllegalArgumentException("URL CasaOS hanya boleh memakai http:// atau https://")
        }
        val host = uri.host?.trim().orEmpty()
        if (host.isBlank()) {
            throw IllegalArgumentException("Host/IP CasaOS tidak valid. Contoh: http://192.168.1.100:80")
        }
        val portPart = if (uri.port != -1) ":${uri.port}" else ""
        return "$scheme://$host$portPart"
    }

    fun normalizeRootPath(raw: String): String {
        val cleaned = raw.trim().replace('\\', '/')
        if (cleaned.isBlank()) return DEFAULT_ROOT_PATH
        val segments = cleaned.split('/')
            .map { sanitizePathSegment(it) }
            .filter { it.isNotBlank() }
        return if (segments.isEmpty()) DEFAULT_ROOT_PATH else "/" + segments.joinToString("/")
    }

    fun sanitizePathSegment(raw: String): String {
        var cleaned = raw.trim()
        // Prevent path traversal and strip invalid NAS/POSIX characters
        cleaned = cleaned.replace("..", "_")
        cleaned = cleaned.replace(Regex("[/\\\\:*?\"<>|\\r\\n\\t\\u0000]"), "_")
        cleaned = cleaned.replace(Regex("\\s+"), " ").trim()
        return cleaned.take(100)
    }

    fun joinSafePath(rootPath: String, segments: List<String>): String {
        val normalizedRoot = normalizeRootPath(rootPath)
        val safeSegments = segments.map { sanitizePathSegment(it) }.filter { it.isNotBlank() }
        if (safeSegments.isEmpty()) return normalizedRoot
        val joined = "$normalizedRoot/${safeSegments.joinToString("/")}"
        // Guarantee path stays inside rootPath
        return if (joined == normalizedRoot || joined.startsWith("$normalizedRoot/")) {
            joined
        } else {
            normalizedRoot
        }
    }

    fun buildFilesWebUrl(baseUrl: String, remoteFolderPath: String): String {
        val cleanBase = runCatching { normalizeAndValidateBaseUrl(baseUrl) }.getOrDefault("")
        if (cleanBase.isBlank()) return ""
        return "$cleanBase/#/files"
    }

    fun encodeSetupCode(config: CasaOsConfig): String {
        val json = JSONObject().apply {
            put("u", config.serverUrl.trim())
            put("n", config.username.trim())
            put("p", config.password)
            put("r", normalizeRootPath(config.rootPath))
        }.toString()
        val encoded = Base64.encodeToString(json.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        return "$SETUP_CODE_PREFIX$encoded"
    }

    fun decodeSetupCode(rawCode: String): Result<CasaOsConfig> {
        return try {
            val trimmed = rawCode.trim()
            val payload = if (trimmed.startsWith(SETUP_CODE_PREFIX, ignoreCase = true)) {
                trimmed.substring(SETUP_CODE_PREFIX.length).trim()
            } else {
                throw IllegalArgumentException("Kode setup harus diawali dengan $SETUP_CODE_PREFIX")
            }
            val decodedBytes = Base64.decode(payload, Base64.DEFAULT)
            val json = JSONObject(String(decodedBytes, Charsets.UTF_8))
            val url = normalizeAndValidateBaseUrl(json.optString("u", ""))
            val user = json.optString("n", "").trim()
            val pass = json.optString("p", "")
            val root = normalizeRootPath(json.optString("r", DEFAULT_ROOT_PATH))
            if (url.isBlank() || user.isBlank() || pass.isBlank()) {
                return Result.failure(IllegalArgumentException("Kode setup CasaOS tidak lengkap"))
            }
            Result.success(
                CasaOsConfig(
                    serverUrl = url,
                    username = user,
                    password = pass,
                    rootPath = root
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Kode setup tidak valid: ${e.localizedMessage}"))
        }
    }

    suspend fun verifyConnection(config: CasaOsConfig): Result<String> = withContext(Dispatchers.IO) {
        try {
            val baseUrl = normalizeAndValidateBaseUrl(config.serverUrl)
            val rootPath = normalizeRootPath(config.rootPath)
            if (baseUrl.isBlank() || config.username.isBlank() || config.password.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("Lengkapi URL server, username, dan password CasaOS terlebih dahulu")
                )
            }
            invalidateSession()
            val session = authenticate(baseUrl, config.username.trim(), config.password)
            ensureFolderRecursive(session, rootPath)
            val encodedPath = URLEncoder.encode(rootPath, "UTF-8")
            val checkReq = buildAuthorizedRequest(
                url = "${session.baseUrl}/v1/folder?path=$encodedPath",
                session = session
            ).get().build()

            client.newCall(checkReq).execute().use { resp ->
                if (resp.isSuccessful || resp.code == 404) {
                    Result.success("Terhubung ke CasaOS ($baseUrl) • Folder: $rootPath")
                } else {
                    Result.failure(IllegalStateException("Cek folder CasaOS gagal (HTTP ${resp.code})"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun uploadFtthPhoto(
        config: CasaOsConfig,
        localFile: File,
        fileName: String,
        folderSegments: List<String>
    ): Result<CasaOsUploadResult> = withContext(Dispatchers.IO) {
        try {
            if (!localFile.exists()) {
                return@withContext Result.failure(IllegalStateException("File foto lokal tidak ditemukan"))
            }
            val baseUrl = normalizeAndValidateBaseUrl(config.serverUrl)
            val rootPath = normalizeRootPath(config.rootPath)
            if (baseUrl.isBlank() || config.username.isBlank() || config.password.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("Server CasaOS belum diatur. Buka Pengaturan CasaOS.")
                )
            }

            var session = getOrCreateSession(baseUrl, config.username.trim(), config.password)
            val cleanSegments = folderSegments.map { sanitizePathSegment(it) }.filter { it.isNotBlank() }
            val safeFileName = sanitizePathSegment(fileName).ifBlank { "foto_${System.currentTimeMillis()}.jpg" }
            val remoteFolder = joinSafePath(rootPath, cleanSegments)

            try {
                ensureFolderRecursive(session, remoteFolder)
            } catch (e: UnauthorizedException) {
                invalidateSession()
                session = authenticate(baseUrl, config.username.trim(), config.password)
                ensureFolderRecursive(session, remoteFolder)
            }

            val uploadAttempt = executeMultipartUpload(
                session = session,
                endpointPath = "/v1/file/upload",
                remoteDirPath = remoteFolder,
                fileName = safeFileName,
                fileBody = localFile.asRequestBody(jpegMediaType)
            )
            val finalCode = if (uploadAttempt == 401) {
                invalidateSession()
                session = authenticate(baseUrl, config.username.trim(), config.password)
                executeMultipartUpload(
                    session = session,
                    endpointPath = "/v1/file/upload",
                    remoteDirPath = remoteFolder,
                    fileName = safeFileName,
                    fileBody = localFile.asRequestBody(jpegMediaType)
                )
            } else {
                uploadAttempt
            }

            val resolvedCode = if (finalCode == 404 || finalCode == 405) {
                // Fallback for CasaOS versions exposing POST /v1/file
                executeMultipartUpload(
                    session = session,
                    endpointPath = "/v1/file",
                    remoteDirPath = remoteFolder,
                    fileName = safeFileName,
                    fileBody = localFile.asRequestBody(jpegMediaType)
                )
            } else {
                finalCode
            }

            if (resolvedCode !in 200..299) {
                return@withContext Result.failure(
                    IllegalStateException("Upload CasaOS gagal (HTTP $resolvedCode)")
                )
            }

            val relFolder = cleanSegments.joinToString("/")
            val fullRemotePath = "$remoteFolder/$safeFileName"
            Result.success(
                CasaOsUploadResult(
                    remotePath = fullRemotePath,
                    folderPath = relFolder,
                    fileName = safeFileName,
                    webViewUrl = buildFilesWebUrl(baseUrl, remoteFolder)
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun uploadJsonConfig(
        config: CasaOsConfig,
        subFolderSegments: List<String>,
        fileName: String,
        jsonContent: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val baseUrl = normalizeAndValidateBaseUrl(config.serverUrl)
            val rootPath = normalizeRootPath(config.rootPath)
            if (baseUrl.isBlank() || config.username.isBlank() || config.password.isBlank()) {
                return@withContext Result.failure(IllegalStateException("CasaOS belum dikonfigurasi"))
            }
            val session = getOrCreateSession(baseUrl, config.username.trim(), config.password)
            val remoteDir = joinSafePath(rootPath, subFolderSegments)
            ensureFolderRecursive(session, remoteDir)
            val safeFileName = sanitizePathSegment(fileName)
            val body = jsonContent.toByteArray(Charsets.UTF_8).toRequestBody(plainJsonFileMediaType)
            var code = executeMultipartUpload(session, "/v1/file/upload", remoteDir, safeFileName, body)
            if (code == 404 || code == 405) {
                code = executeMultipartUpload(session, "/v1/file", remoteDir, safeFileName, body)
            }
            if (code !in 200..299) {
                return@withContext Result.failure(IllegalStateException("Gagal upload config ke CasaOS (HTTP $code)"))
            }
            Result.success("$remoteDir/$safeFileName")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadJsonConfig(
        config: CasaOsConfig,
        subFolderSegments: List<String>,
        fileName: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val baseUrl = normalizeAndValidateBaseUrl(config.serverUrl)
            val rootPath = normalizeRootPath(config.rootPath)
            if (baseUrl.isBlank() || config.username.isBlank() || config.password.isBlank()) {
                return@withContext Result.failure(IllegalStateException("CasaOS belum dikonfigurasi"))
            }
            val session = getOrCreateSession(baseUrl, config.username.trim(), config.password)
            val remoteFile = "${joinSafePath(rootPath, subFolderSegments)}/${sanitizePathSegment(fileName)}"
            val encoded = URLEncoder.encode(remoteFile, "UTF-8")
            val req = buildAuthorizedRequest(
                url = "${session.baseUrl}/v1/file?path=$encoded",
                session = session
            ).get().build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("File config belum ada di CasaOS (HTTP ${resp.code})"))
                }
                val text = resp.body?.string().orEmpty()
                if (text.isBlank()) {
                    return@withContext Result.failure(IllegalStateException("Isi config di CasaOS kosong"))
                }
                Result.success(text)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun getOrCreateSession(baseUrl: String, username: String, password: String): CasaOsSession {
        val key = "$baseUrl|$username|${password.hashCode()}"
        val existing = cachedSession
        if (existing != null && cachedSessionKey == key) {
            return existing
        }
        return authenticate(baseUrl, username, password).also {
            cachedSession = it
            cachedSessionKey = key
        }
    }

    private fun authenticate(baseUrl: String, username: String, password: String): CasaOsSession {
        val payload = JSONObject().apply {
            put("username", username)
            put("password", password)
        }.toString()

        val req = Request.Builder()
            .url("$baseUrl/v1/users/login")
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        val token = client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Login CasaOS gagal (HTTP ${resp.code}). Periksa URL, username & password CasaOS.")
            }
            if (body.trimStart().startsWith("<")) {
                throw IllegalStateException("Server mengembalikan halaman web (HTML), bukan API CasaOS. Nonaktifkan Cloudflare Access/Bot Fight Mode untuk path API atau periksa URL tunnel.")
            }
            val json = try {
                JSONObject(body)
            } catch (_: Exception) {
                throw IllegalStateException("Respons login bukan JSON CasaOS yang valid. Pastikan URL tunnel mengarah langsung ke port CasaOS.")
            }
            val dataObj = json.optJSONObject("data")
            val dataTokenObj = dataObj?.optJSONObject("token")
            val topTokenObj = json.optJSONObject("token")
            val accessToken = dataTokenObj?.optString("access_token").orEmpty()
                .ifBlank { dataTokenObj?.optString("token").orEmpty() }
                .ifBlank { dataObj?.optString("access_token").orEmpty() }
                .ifBlank { dataObj?.optString("token").orEmpty() }
                .ifBlank { topTokenObj?.optString("access_token").orEmpty() }
                .ifBlank { topTokenObj?.optString("token").orEmpty() }
                .ifBlank { json.optString("access_token").orEmpty() }
                .ifBlank { json.optString("token").orEmpty() }
            if (accessToken.isBlank()) {
                throw IllegalStateException("Token login CasaOS tidak ditemukan pada respons server.")
            }
            accessToken
        }

        // Detect whether this CasaOS version accepts raw Authorization token or Bearer prefix
        val bearerSession = CasaOsSession(baseUrl = baseUrl, accessToken = token, useBearerPrefix = true)
        val probe = buildAuthorizedRequest("$baseUrl/v1/folder?path=%2FDATA", bearerSession).get().build()
        val finalSession = client.newCall(probe).execute().use { resp ->
            if (resp.code == 401) {
                CasaOsSession(baseUrl = baseUrl, accessToken = token, useBearerPrefix = false)
            } else {
                bearerSession
            }
        }
        cachedSession = finalSession
        return finalSession
    }

    private fun buildAuthorizedRequest(url: String, session: CasaOsSession): Request.Builder {
        val authHeader = if (session.useBearerPrefix) {
            "Bearer ${session.accessToken}"
        } else {
            session.accessToken
        }
        return Request.Builder()
            .url(url)
            .header("Authorization", authHeader)
    }

    private fun ensureFolderRecursive(session: CasaOsSession, targetPath: String) {
        val parts = targetPath.split('/').filter { it.isNotBlank() }
        var current = ""
        for (part in parts) {
            current += "/$part"
            if (current == "/DATA") continue
            val payload = JSONObject().apply {
                put("path", current)
            }.toString()
            var unauthorized = false
            var handled = false
            for (endpoint in listOf("/v1/folder", "/v1/folder/create", "/v1/file/mkdir")) {
                val req = buildAuthorizedRequest("${session.baseUrl}$endpoint", session)
                    .post(payload.toRequestBody(jsonMediaType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.code == 401) {
                        unauthorized = true
                    } else if (resp.isSuccessful || resp.code in listOf(400, 409, 500)) {
                        handled = true
                    }
                }
                if (unauthorized || handled) break
            }
            if (unauthorized) throw UnauthorizedException()
            // Existing or incompatible folder endpoints may return an unrecognized code;
            // let the subsequent file operation report a definitive result.
        }
    }

    private fun executeMultipartUpload(
        session: CasaOsSession,
        endpointPath: String,
        remoteDirPath: String,
        fileName: String,
        fileBody: okhttp3.RequestBody
    ): Int {
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("path", remoteDirPath)
            .addFormDataPart("relativePath", "")
            .addFormDataPart("filename", fileName)
            .addFormDataPart("file", fileName, fileBody)
            .build()

        val req = buildAuthorizedRequest("${session.baseUrl}$endpointPath", session)
            .post(multipart)
            .build()

        client.newCall(req).execute().use { resp ->
            return resp.code
        }
    }

    private class UnauthorizedException : Exception()

    companion object {
        const val DEFAULT_ROOT_PATH = "/DATA/Collect Data Foto FTTH"
        const val SETUP_CODE_PREFIX = "FTTH-CASA:"
        const val CONFIG_FOLDER_NAME = "_config"
        const val CONFIG_FILE_NAME = "ftth_config.json"
        const val LOGS_FOLDER_NAME = "_logs"
    }
}
