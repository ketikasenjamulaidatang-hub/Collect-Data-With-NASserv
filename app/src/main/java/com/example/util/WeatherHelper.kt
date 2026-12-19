package com.example.util

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

enum class WeatherConditionKind {
    CLEAR,
    PARTLY_CLOUDY,
    CLOUDY,
    FOG,
    DRIZZLE,
    RAIN,
    THUNDERSTORM
}

data class WeatherInfo(
    val temperatureCelsius: Int,
    val conditionIndonesian: String,
    val conditionKind: WeatherConditionKind,
    val latitude: Double,
    val longitude: Double,
    val fetchedAtMillis: Long = System.currentTimeMillis()
)

object WeatherHelper {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    suspend fun fetchCurrentWeather(latitude: Double, longitude: Double): WeatherInfo? =
        withContext(Dispatchers.IO) {
            if (latitude == 0.0 && longitude == 0.0) return@withContext null
            try {
                val url = String.format(
                    Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.6f&longitude=%.6f&current_weather=true",
                    latitude,
                    longitude
                )
                val req = Request.Builder().url(url).get().build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    val body = resp.body?.string().orEmpty()
                    if (body.isBlank()) return@withContext null
                    val root = JSONObject(body)
                    val current = root.optJSONObject("current_weather") ?: return@withContext null
                    val temp = current.optDouble("temperature", Double.NaN)
                    val code = current.optInt("weathercode", 1)
                    if (temp.isNaN()) return@withContext null
                    val (label, kind) = mapWmoCodeToIndonesian(code)
                    WeatherInfo(
                        temperatureCelsius = temp.roundToInt(),
                        conditionIndonesian = label,
                        conditionKind = kind,
                        latitude = latitude,
                        longitude = longitude
                    )
                }
            } catch (_: Exception) {
                null
            }
        }

    fun mapWmoCodeToIndonesian(code: Int): Pair<String, WeatherConditionKind> = when (code) {
        0 -> "Cerah" to WeatherConditionKind.CLEAR
        1, 2 -> "Cerah Berawan" to WeatherConditionKind.PARTLY_CLOUDY
        3 -> "Berawan" to WeatherConditionKind.CLOUDY
        45, 48 -> "Berkabut" to WeatherConditionKind.FOG
        51, 53, 55, 56, 57 -> "Gerimis" to WeatherConditionKind.DRIZZLE
        61, 63, 66 -> "Hujan" to WeatherConditionKind.RAIN
        65, 67, 80, 81, 82 -> "Hujan Deras" to WeatherConditionKind.RAIN
        71, 73, 75, 77, 85, 86 -> "Berawan Dingin" to WeatherConditionKind.CLOUDY
        95, 96, 99 -> "Hujan Petir" to WeatherConditionKind.THUNDERSTORM
        else -> "Cerah Berawan" to WeatherConditionKind.PARTLY_CLOUDY
    }
}
