package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.preferences.AppPreferences
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.OpticCyanBright
import com.example.ui.theme.SafetyAmber
import com.example.ui.viewmodel.CameraCaptureRequest
import com.example.util.GeoPoint
import com.example.util.ImageWatermarkUtils
import com.example.util.LocationHelper
import com.example.util.WatermarkMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

@Composable
fun CameraWatermarkScreen(
    request: CameraCaptureRequest,
    technicianName: String,
    workLocation: String,
    initialGeo: GeoPoint,
    isProcessing: Boolean,
    onClose: () -> Unit,
    onCaptured: (rawFile: File, geo: GeoPoint) -> Unit
) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasLocationPermission by remember {
        mutableStateOf(LocationHelper.hasLocationPermission(context))
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasCameraPermission = result[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        hasLocationPermission = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            LocationHelper.hasLocationPermission(context)
    }

    LaunchedEffect(Unit) {
        val needed = buildList {
            if (!hasCameraPermission) add(Manifest.permission.CAMERA)
            if (!hasLocationPermission) {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
        }
        if (needed.isNotEmpty()) {
            permissionsLauncher.launch(needed.toTypedArray())
        }
    }

    var liveTimestamp by remember { mutableStateOf(ImageWatermarkUtils.nowTimestampDisplay()) }
    var liveGeo by remember { mutableStateOf(initialGeo) }
    var compassDegrees by remember { mutableIntStateOf(initialGeo.bearingDegrees) }
    var previewIndexNumber by remember { mutableIntStateOf(1) }
    var liveMapBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var isTakingPhoto by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        previewIndexNumber = AppPreferences.peekNextPhotoIndex(context)
    }

    // Live device compass sensor (Azimuth in degrees 0..359)
    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val listener = object : SensorEventListener {
            private val rotMatrix = FloatArray(9)
            private val orientation = FloatArray(3)
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                    SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                    SensorManager.getOrientation(rotMatrix, orientation)
                    val azimuthDeg = Math.toDegrees(orientation[0].toDouble()).roundToInt()
                    compassDegrees = ((azimuthDeg % 360) + 360) % 360
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (sensorManager != null && rotationSensor != null) {
            sensorManager.registerListener(listener, rotationSensor, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose {
            sensorManager?.unregisterListener(listener)
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            liveTimestamp = ImageWatermarkUtils.nowTimestampDisplay()
            delay(1000L)
        }
    }

    LaunchedEffect(hasLocationPermission) {
        if (hasLocationPermission) {
            var lastTileLat = 0.0
            var lastTileLon = 0.0
            LocationHelper.observeLocationUpdates(context).collect { geo ->
                liveGeo = geo
                val moved = liveMapBitmap == null ||
                    LocationHelper.distanceMeters(lastTileLat, lastTileLon, geo.latitude, geo.longitude) >= 20f
                if ((geo.latitude != 0.0 || geo.longitude != 0.0) && moved) {
                    lastTileLat = geo.latitude
                    lastTileLon = geo.longitude
                    val tile = withContext(Dispatchers.IO) {
                        ImageWatermarkUtils.fetchStaticMapTile(geo.latitude, geo.longitude)
                    }
                    if (tile != null) {
                        liveMapBitmap = tile
                    }
                }
            }
        }
    }

    if (!hasCameraPermission) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(NavyDeep)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CameraAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = "Izin Kamera & GPS Diperlukan",
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Kamera digunakan untuk mengambil foto dokumentasi dengan stempel waktu & peta lokasi GPS otomatis.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = {
                            permissionsLauncher.launch(
                                arrayOf(
                                    Manifest.permission.CAMERA,
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        },
                        shape = RoundedCornerShape(50.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("grant_camera_permission_button")
                    ) {
                        Text("Izinkan Kamera & Lokasi")
                    }
                    androidx.compose.material3.OutlinedButton(
                        onClick = onClose,
                        shape = RoundedCornerShape(50.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("camera_cancel_button")
                    ) {
                        Text("Kembali")
                    }
                }
            }
        }
        return
    }

    val previewView = remember { PreviewView(context) }
    val imageCapture = remember(request.isSelfieAttendance, flashMode) {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setFlashMode(if (request.isSelfieAttendance) ImageCapture.FLASH_MODE_OFF else flashMode)
            .build()
    }

    DisposableEffect(request.isSelfieAttendance, imageCapture) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val selector = if (request.isSelfieAttendance) {
                    if (cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    } else CameraSelector.DEFAULT_BACK_CAMERA
                } else {
                    if (cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    } else CameraSelector.DEFAULT_FRONT_CAMERA
                }
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
            } catch (e: Exception) {
                Log.e("CameraWatermark", "Camera bind failed", e)
                cameraError = "Kamera tidak tersedia: ${e.localizedMessage}"
            }
        }, executor)

        onDispose {
            try {
                cameraProviderFuture.get().unbindAll()
            } catch (_: Exception) {
            }
        }
    }

    val targetChipText = if (request.isSelfieAttendance) {
        "Absen Selfie • Masuk"
    } else {
        val catTitle = request.category?.title ?: "FTTH"
        if (request.assetId.isNotBlank()) "$catTitle (${request.assetId}) • ${request.itemTitle}"
        else "$catTitle • ${request.itemTitle}"
    }

    val liveWatermarkLines = ImageWatermarkUtils.buildTimestampOverlayLines(
        WatermarkMetadata(
            title = "",
            subtitle = "",
            technicianName = technicianName,
            workLocation = workLocation,
            latitude = liveGeo.latitude,
            longitude = liveGeo.longitude,
            altitudeMeters = liveGeo.altitudeMeters,
            speedKmh = liveGeo.speedKmh,
            bearingDegrees = compassDegrees,
            addressLines = liveGeo.addressLines,
            indexNumber = previewIndexNumber,
            timestampText = liveTimestamp
        )
    )

    val overlayTextStyle = TextStyle(
        color = Color.White,
        fontSize = 12.sp,
        lineHeight = 15.sp,
        textAlign = TextAlign.End,
        shadow = Shadow(
            color = Color.Black,
            offset = Offset(1.5f, 1.5f),
            blurRadius = 4f
        )
    )

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.55f),
                shape = CircleShape
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("camera_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Tutup kamera",
                        tint = Color.White
                    )
                }
            }

            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = RoundedCornerShape(50.dp),
                modifier = Modifier.weight(1f, fill = false).padding(horizontal = 8.dp)
            ) {
                Text(
                    text = targetChipText,
                    style = MaterialTheme.typography.labelLarge,
                    color = OpticCyanBright,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }

            if (!request.isSelfieAttendance) {
                Surface(
                    color = Color.Black.copy(alpha = 0.55f),
                    shape = CircleShape
                ) {
                    IconButton(
                        onClick = {
                            flashMode = if (flashMode == ImageCapture.FLASH_MODE_ON) {
                                ImageCapture.FLASH_MODE_OFF
                            } else ImageCapture.FLASH_MODE_ON
                        },
                        modifier = Modifier.testTag("camera_flash_button")
                    ) {
                        Icon(
                            imageVector = if (flashMode == ImageCapture.FLASH_MODE_ON) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                            contentDescription = "Flash kamera",
                            tint = if (flashMode == ImageCapture.FLASH_MODE_ON) SafetyAmber else Color.White
                        )
                    }
                }
            } else {
                Spacer(Modifier.size(48.dp))
            }
        }

        // Bottom HUD: Timestamp Camera Live Overlay (Map left + White Shadow Text right) + Shutter
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!cameraError.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)
                ) {
                    Text(
                        text = cameraError.orEmpty(),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Live Timestamp Camera Layout (Left: Mini Map with Red Pin, Right: White Shadow Lines)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                // Bottom-Left Mini Map (flush left just like Timestamp Camera)
                Box(
                    modifier = Modifier
                        .size(width = 112.dp, height = 104.dp)
                ) {
                    val mapBmp = liveMapBitmap
                    if (mapBmp != null) {
                        Image(
                            bitmap = mapBmp.asImageBitmap(),
                            contentDescription = "Peta lokasi GPS",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Canvas(modifier = Modifier.fillMaxSize().background(Color(0xFFE3F5EC))) {
                            drawRect(
                                Color(0xFFCBEAD9),
                                topLeft = Offset(size.width * 0.52f, 0f),
                                size = androidx.compose.ui.geometry.Size(size.width * 0.48f, size.height * 0.45f)
                            )
                            drawLine(Color.White, Offset(size.width * 0.2f, 0f), Offset(size.width * 0.35f, size.height), 4f)
                            drawLine(Color.White, Offset(0f, size.height * 0.45f), Offset(size.width, size.height * 0.62f), 4f)
                            drawLine(Color(0xFFFDE68A), Offset(size.width * 0.65f, 0f), Offset(size.width * 0.78f, size.height), 7f)
                        }
                    }

                    // Red Teardrop Map Pin in Center
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = center.x
                        val cy = center.y
                        val r = 11.dp.toPx()
                        val circleY = cy - r * 1.1f
                        val pinPath = Path().apply {
                            moveTo(cx, cy + 2.dp.toPx())
                            cubicTo(cx - r * 0.4f, cy - r * 0.2f, cx - r, circleY + r * 0.5f, cx - r, circleY)
                            arcTo(Rect(cx - r, circleY - r, cx + r, circleY + r), 180f, 180f, false)
                            cubicTo(cx + r, circleY + r * 0.5f, cx + r * 0.4f, cy - r * 0.2f, cx, cy + 2.dp.toPx())
                            close()
                        }
                        drawPath(pinPath, Color(0xFFEA4335))
                        drawCircle(Color(0xFF8C1D18), radius = r * 0.36f, center = Offset(cx, circleY))
                    }
                }

                // Bottom-Right White Drop-Shadow Telemetry Lines
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 10.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    liveWatermarkLines.forEach { line ->
                        Text(
                            text = line,
                            style = overlayTextStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Capture Shutter Button
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(bottom = 14.dp)
            ) {
                Surface(
                    onClick = {
                        if (isTakingPhoto || isProcessing) return@Surface
                        isTakingPhoto = true
                        val tempFile = File(context.cacheDir, "raw_${System.currentTimeMillis()}.jpg")
                        val outputOptions = ImageCapture.OutputFileOptions.Builder(tempFile).build()
                        val captureGeo = liveGeo.copy(bearingDegrees = compassDegrees)
                        imageCapture.takePicture(
                            outputOptions,
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                    isTakingPhoto = false
                                    onCaptured(tempFile, captureGeo)
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    isTakingPhoto = false
                                    cameraError = "Gagal mengambil foto: ${exception.localizedMessage}"
                                }
                            }
                        )
                    },
                    enabled = !isTakingPhoto && !isProcessing,
                    shape = CircleShape,
                    color = Color.White,
                    modifier = Modifier
                        .size(74.dp)
                        .border(4.dp, OpticCyanBright, CircleShape)
                        .testTag("camera_shutter_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isTakingPhoto || isProcessing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(32.dp),
                                color = NavyDeep,
                                strokeWidth = 3.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.CameraAlt,
                                contentDescription = "Ambil Foto",
                                tint = NavyDeep,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
