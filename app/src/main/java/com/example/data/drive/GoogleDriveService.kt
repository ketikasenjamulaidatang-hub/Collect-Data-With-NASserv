package com.example.data.drive

import android.util.Log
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
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class DriveUploadResult(
    val fileId: String,
    val webViewLink: String,
    val folderPath: String
)

class GoogleDriveService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val jpegMediaType = "image/jpeg".toMediaType()

    fun extractFolderId(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return ""
        val folderMatch = Regex("folders/([a-zA-Z0-9_\\-]+)").find(trimmed)
        if (folderMatch != null) return folderMatch.groupValues[1]
        val idParam = Regex("[?&]id=([a-zA-Z0-9_\\-]+)").find(trimmed)
        if (idParam != null) return idParam.groupValues[1]
        return trimmed
    }

    /**
     * Admin helper: creates (or locates) the central root folder in Admin's Google Drive
     * and shares Editor (writer) access automatically to all registered technician Gmail addresses.
     */
    suspend fun createOrGetCentralFolderAndShare(
        accessToken: String,
        folderName: String,
        existingFolderIdInput: String,
        technicianEmails: List<String>
    ): Result<Pair<String, Int>> = withContext(Dispatchers.IO) {
        try {
            val cleanExisting = extractFolderId(existingFolderIdInput)
            val folderId = if (cleanExisting.isNotBlank()) {
                cleanExisting
            } else {
                findOrCreateFolder(
                    accessToken = accessToken,
                    folderName = sanitizeDriveName(folderName.ifBlank { "Collect Data Foto FTTH" }),
                    parentId = null
                )
            }

            val sharedEmails = shareFolderWithEmails(accessToken, folderId, technicianEmails)
                .getOrDefault(emptyList())

            Result.success(folderId to sharedEmails.size)
        } catch (e: Exception) {
            Log.e("GoogleDriveService", "Failed creating/sharing admin Drive folder", e)
            Result.failure(e)
        }
    }

    suspend fun shareFolderWithEmails(
        accessToken: String,
        folderIdInput: String,
        emails: List<String>
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        try {
            val folderId = extractFolderId(folderIdInput)
            if (folderId.isBlank()) {
                return@withContext Result.success(emptyList())
            }
            val uniqueEmails = emails
                .map { it.trim().lowercase() }
                .filter { it.contains("@") }
                .distinct()
                .take(13)

            val succeeded = mutableListOf<String>()
            for (email in uniqueEmails) {
                val permJson = JSONObject().apply {
                    put("role", "writer")
                    put("type", "user")
                    put("emailAddress", email)
                }.toString()

                val req = Request.Builder()
                    .url("https://www.googleapis.com/drive/v3/files/$folderId/permissions?sendNotificationEmail=false&supportsAllDrives=true")
                    .header("Authorization", "Bearer $accessToken")
                    .post(permJson.toRequestBody(jsonMediaType))
                    .build()

                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        succeeded.add(email)
                    } else {
                        Log.w("GoogleDriveService", "Share permission warning for $email (${resp.code}): ${resp.body?.string()}")
                    }
                }
            }
            Result.success(succeeded)
        } catch (e: Exception) {
            Log.e("GoogleDriveService", "Failed sharing Drive folder permissions", e)
            Result.failure(e)
        }
    }

    suspend fun revokeFolderAccess(
        accessToken: String,
        folderIdInput: String,
        email: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val folderId = extractFolderId(folderIdInput)
            val targetEmail = email.trim().lowercase()
            if (folderId.isBlank() || !targetEmail.contains("@")) {
                return@withContext Result.success(false)
            }

            val listReq = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files/$folderId/permissions?fields=permissions(id,emailAddress,role)&supportsAllDrives=true")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            val permissionIds = mutableListOf<String>()
            client.newCall(listReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Drive list permissions gagal (${resp.code})"))
                }
                val perms = JSONObject(body).optJSONArray("permissions")
                if (perms != null) {
                    for (i in 0 until perms.length()) {
                        val item = perms.getJSONObject(i)
                        val permEmail = item.optString("emailAddress", "").trim().lowercase()
                        val role = item.optString("role", "")
                        if (permEmail == targetEmail && role != "owner") {
                            permissionIds.add(item.getString("id"))
                        }
                    }
                }
            }

            var revoked = false
            for (permId in permissionIds) {
                val delReq = Request.Builder()
                    .url("https://www.googleapis.com/drive/v3/files/$folderId/permissions/$permId?supportsAllDrives=true")
                    .header("Authorization", "Bearer $accessToken")
                    .delete()
                    .build()
                client.newCall(delReq).execute().use { resp ->
                    if (resp.isSuccessful || resp.code == 204 || resp.code == 404) {
                        revoked = true
                    } else {
                        Log.w("GoogleDriveService", "Revoke permission warning for $targetEmail (${resp.code}): ${resp.body?.string()}")
                    }
                }
            }
            Result.success(revoked)
        } catch (e: Exception) {
            Log.e("GoogleDriveService", "Failed revoking Drive folder permission", e)
            Result.failure(e)
        }
    }

    suspend fun verifyConnection(accessToken: String, targetFolderIdInput: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val folderId = extractFolderId(targetFolderIdInput)
                val url = if (folderId.isNotBlank()) {
                    "https://www.googleapis.com/drive/v3/files/$folderId?fields=id,name,mimeType&supportsAllDrives=true"
                } else {
                    "https://www.googleapis.com/drive/v3/about?fields=user(displayName,emailAddress)"
                }
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build()

                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("Drive API ${resp.code}: $body"))
                    }
                    val json = JSONObject(body)
                    val label = if (folderId.isNotBlank()) {
                        "Terhubung ke Folder Admin: ${json.optString("name", folderId)}"
                    } else {
                        val userObj = json.optJSONObject("user")
                        "Terhubung ke Drive: ${userObj?.optString("emailAddress") ?: "OK"}"
                    }
                    Result.success(label)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun uploadFtthPhoto(
        accessToken: String,
        localFile: File,
        fileName: String,
        rootFolderName: String,
        configuredParentFolderId: String,
        folderSegments: List<String>
    ): Result<DriveUploadResult> = withContext(Dispatchers.IO) {
        try {
            if (!localFile.exists()) {
                return@withContext Result.failure(IllegalStateException("File foto lokal tidak ditemukan"))
            }

            val cleanParentId = extractFolderId(configuredParentFolderId)
            var currentParentId = if (cleanParentId.isNotBlank()) {
                cleanParentId
            } else {
                findOrCreateFolder(accessToken, rootFolderName.ifBlank { "Collect Data Foto FTTH" }, null)
            }

            val cleanSegments = folderSegments.map { sanitizeDriveName(it) }.filter { it.isNotBlank() }
            for (segment in cleanSegments) {
                currentParentId = findOrCreateFolder(accessToken, segment, currentParentId)
            }

            val safeFileName = sanitizeDriveName(fileName)
            val metadataJson = JSONObject().apply {
                put("name", safeFileName)
                put("parents", org.json.JSONArray(listOf(currentParentId)))
            }.toString()

            val multipartBody = MultipartBody.Builder()
                .setType("multipart/related".toMediaType())
                .addPart(metadataJson.toRequestBody(jsonMediaType))
                .addPart(localFile.asRequestBody(jpegMediaType))
                .build()

            val uploadUrl = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,webViewLink&supportsAllDrives=true"
            val request = Request.Builder()
                .url(uploadUrl)
                .header("Authorization", "Bearer $accessToken")
                .post(multipartBody)
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    Log.e("GoogleDriveService", "Upload failed (${response.code}): $body")
                    return@withContext Result.failure(IllegalStateException("Upload Drive gagal (${response.code})"))
                }
                val json = JSONObject(body)
                val fileId = json.getString("id")
                val webLink = json.optString(
                    "webViewLink",
                    "https://drive.google.com/file/d/$fileId/view"
                )
                Result.success(
                    DriveUploadResult(
                        fileId = fileId,
                        webViewLink = webLink,
                        folderPath = cleanSegments.joinToString("/")
                    )
                )
            }
        } catch (e: Exception) {
            Log.e("GoogleDriveService", "Upload exception", e)
            Result.failure(e)
        }
    }

    private fun findOrCreateFolder(
        accessToken: String,
        folderName: String,
        parentId: String?
    ): String {
        val escapedName = folderName.replace("'", "\\'")
        val queryParts = mutableListOf(
            "mimeType='application/vnd.google-apps.folder'",
            "name='$escapedName'",
            "trashed=false"
        )
        if (!parentId.isNullOrBlank()) {
            queryParts.add("'$parentId' in parents")
        }
        val qEncoded = URLEncoder.encode(queryParts.joinToString(" and "), "UTF-8")
        val searchUrl = "https://www.googleapis.com/drive/v3/files?q=$qEncoded&fields=files(id,name)&supportsAllDrives=true&includeItemsFromAllDrives=true"

        val searchRequest = Request.Builder()
            .url(searchUrl)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        client.newCall(searchRequest).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (response.isSuccessful) {
                val files = JSONObject(body).optJSONArray("files")
                if (files != null && files.length() > 0) {
                    return files.getJSONObject(0).getString("id")
                }
            } else {
                Log.w("GoogleDriveService", "Folder search warning (${response.code}): $body")
            }
        }

        val createMeta = JSONObject().apply {
            put("name", folderName)
            put("mimeType", "application/vnd.google-apps.folder")
            if (!parentId.isNullOrBlank()) {
                put("parents", org.json.JSONArray(listOf(parentId)))
            }
        }.toString()

        val createRequest = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files?fields=id&supportsAllDrives=true")
            .header("Authorization", "Bearer $accessToken")
            .post(createMeta.toRequestBody(jsonMediaType))
            .build()

        client.newCall(createRequest).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("Gagal membuat folder Drive '$folderName' (${response.code}): $body")
            }
            return JSONObject(body).getString("id")
        }
    }

    private fun sanitizeDriveName(raw: String): String =
        raw.trim().replace(Regex("[/\\\\:*?\"<>|]"), "_")
}
