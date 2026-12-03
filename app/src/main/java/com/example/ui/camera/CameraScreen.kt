package com.example.ui.camera

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.db.PhotoEntity
import com.example.ui.components.WatermarkCustomizerSheet
import com.example.util.Formatters
import com.example.util.WatermarkConfig
import com.example.util.WatermarkPlacement
import com.example.viewmodel.BalyaViewModel
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.abs

@Composable
fun CameraScreen(
    viewModel: BalyaViewModel,
    onOpenGallery: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val photos by viewModel.photos.collectAsStateWithLifecycle()
    val photoRenderVersion by viewModel.photoRenderVersion.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasLocationPermission = grants.values.any { it }
        if (hasLocationPermission) {
            viewModel.setLocationTagging(true)
        } else {
            viewModel.emitMessage("Location permission denied — photos will be saved without location")
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var isFrontCamera by remember { mutableStateOf(false) }
    var isCapturing by remember { mutableStateOf(false) }
    var capturedPhoto by remember { mutableStateOf<PhotoEntity?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var showCameraWatermarkSheet by remember { mutableStateOf(false) }

    val latestPhotoFile = remember(photos) {
        photos.firstOrNull()?.let { viewModel.resolvePhotoFile(it.fileName) }?.takeIf { it.exists() }
    }
    val latestPhotoRequest = remember(latestPhotoFile?.absolutePath, photoRenderVersion) {
        latestPhotoFile?.let { f ->
            ImageRequest.Builder(context)
                .data(f)
                .memoryCacheKey("${f.name}_$photoRenderVersion")
                .diskCacheKey("${f.name}_$photoRenderVersion")
                .build()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (!hasCameraPermission) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoCamera,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    Text(
                        text = "Camera Access Needed",
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Capture memories directly into your private, offline photo journal with customizable date & time watermarks.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(24.dp))
                    Button(
                        onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(52.dp).testTag("grant_camera_permission_button")
                    ) {
                        Text("Allow Camera")
                    }
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = onBack) {
                        Text("Go Back")
                    }
                }
            }
        } else {
            val previewView = remember { PreviewView(context) }

            LaunchedEffect(isFrontCamera) {
                val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                cameraProviderFuture.addListener({
                    runCatching {
                        val cameraProvider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        val capture = ImageCapture.Builder()
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                            .build()
                        val selector = if (isFrontCamera) {
                            CameraSelector.DEFAULT_FRONT_CAMERA
                        } else {
                            CameraSelector.DEFAULT_BACK_CAMERA
                        }
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                        imageCapture = capture
                    }.onFailure {
                        viewModel.emitMessage("Camera unavailable on this lens")
                    }
                }, ContextCompat.getMainExecutor(context))
            }

            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )

            // Top Controls Overlay
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close), tint = Color.White)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    // Watermark Style Pill
                    val wm = settings.watermarkConfig
                    Surface(
                        onClick = { showCameraWatermarkSheet = true },
                        shape = RoundedCornerShape(24.dp),
                        color = if (wm.enabled) Color(0xFF4D7261).copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.5f),
                        modifier = Modifier.testTag("camera_watermark_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = stringResource(R.string.cd_watermark_settings),
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (wm.enabled) wm.style.label else "Stamp Off",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                        }
                    }

                    // Location Tagging Pill
                    val locActive = settings.locationTaggingEnabled && hasLocationPermission
                    Surface(
                        onClick = {
                            if (!settings.locationTaggingEnabled || !hasLocationPermission) {
                                if (hasLocationPermission) {
                                    viewModel.setLocationTagging(true)
                                } else {
                                    locationPermissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_COARSE_LOCATION,
                                            Manifest.permission.ACCESS_FINE_LOCATION
                                        )
                                    )
                                }
                            } else {
                                viewModel.setLocationTagging(false)
                            }
                        },
                        shape = RoundedCornerShape(24.dp),
                        color = if (locActive) Color(0xFF4D7261).copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.5f),
                        modifier = Modifier.testTag("camera_location_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (locActive) Icons.Rounded.LocationOn else Icons.Rounded.LocationOff,
                                contentDescription = stringResource(R.string.cd_toggle_location),
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (locActive) "GPS" else "No GPS",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White
                            )
                        }
                    }
                }

                IconButton(
                    onClick = { isFrontCamera = !isFrontCamera },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .testTag("switch_camera_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cameraswitch,
                        contentDescription = stringResource(R.string.cd_switch_camera),
                        tint = Color.White
                    )
                }
            }

            // Live Watermark Placement Indicator inside Viewfinder
            if (settings.watermarkConfig.enabled) {
                val wmPlacement = settings.watermarkConfig.placement
                val previewAlignment = when (wmPlacement) {
                    WatermarkPlacement.TOP_LEFT -> Alignment.TopStart
                    WatermarkPlacement.TOP_RIGHT -> Alignment.TopEnd
                    WatermarkPlacement.BOTTOM_LEFT -> Alignment.BottomStart
                    WatermarkPlacement.BOTTOM_RIGHT -> Alignment.BottomEnd
                    WatermarkPlacement.BOTTOM_CENTER -> Alignment.BottomCenter
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(top = 74.dp, bottom = 136.dp, start = 18.dp, end = 18.dp)
                ) {
                    Surface(
                        onClick = { showCameraWatermarkSheet = true },
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Black.copy(alpha = 0.45f),
                        modifier = Modifier.align(previewAlignment)
                    ) {
                        Text(
                            text = Formatters.formatDateTime(System.currentTimeMillis()),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // Bottom Capture Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 28.dp, vertical = 28.dp)
                    .align(Alignment.BottomCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Private Gallery Shortcut Thumbnail
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.16f))
                        .border(1.5.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                        .clickable { onOpenGallery() }
                        .testTag("camera_open_gallery_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (latestPhotoRequest != null) {
                        AsyncImage(
                            model = latestPhotoRequest,
                            contentDescription = "Open private gallery",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Open private gallery", tint = Color.White)
                    }
                }

                // Shutter Button
                Box(
                    modifier = Modifier
                        .size(78.dp)
                        .clip(CircleShape)
                        .border(4.dp, Color.White, CircleShape)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(if (isCapturing) Color.Gray else Color.White)
                        .clickable(enabled = !isCapturing) {
                            val capture = imageCapture ?: return@clickable
                            isCapturing = true
                            val outFile = viewModel.createNewCaptureFile()
                            val options = ImageCapture.OutputFileOptions.Builder(outFile).build()
                            capture.takePicture(
                                options,
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                        scope.launch {
                                            val locResult = if (settings.locationTaggingEnabled && hasLocationPermission) {
                                                fetchBestAvailableLocation(context)
                                            } else null
                                            viewModel.saveCapturedPhoto(
                                                fileName = outFile.name,
                                                latitude = locResult?.first,
                                                longitude = locResult?.second,
                                                locationLabel = locResult?.third,
                                                isFrontCamera = isFrontCamera
                                            ) { saved ->
                                                capturedPhoto = saved
                                                isCapturing = false
                                            }
                                        }
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                        outFile.delete()
                                        isCapturing = false
                                        viewModel.emitMessage("Capture failed: ${exception.message ?: "Unknown error"}")
                                    }
                                }
                            )
                        }
                        .testTag("capture_shutter_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (isCapturing) {
                        CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.dp)
                    }
                }

                // Camera Lens Indicator
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isFrontCamera) "Front" else "Rear",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White
                    )
                }
            }
        }

        if (showCameraWatermarkSheet) {
            WatermarkCustomizerSheet(
                initialConfig = settings.watermarkConfig,
                actionLabel = "Save Camera Watermark",
                onDismiss = { showCameraWatermarkSheet = false },
                onApply = { cfg ->
                    viewModel.setWatermarkConfig(cfg)
                    showCameraWatermarkSheet = false
                }
            )
        }

        // Immediate Post-Capture Preview Modal
        capturedPhoto?.let { photo ->
            PostCaptureReviewOverlay(
                photo = photo,
                file = viewModel.resolvePhotoFile(photo.fileName),
                renderVersion = photoRenderVersion,
                watermarkConfig = settings.watermarkConfig,
                onUpdateWatermark = { cfg -> viewModel.reapplyWatermarkToPhoto(photo, cfg) },
                onShare = { viewModel.sharePhoto(photo) },
                onSaveToDeviceGallery = { viewModel.savePhotoToDeviceGallery(photo) },
                onKeep = { caption ->
                    if (caption.isNotBlank()) {
                        viewModel.updatePhoto(photo.copy(caption = caption.trim()))
                    }
                    capturedPhoto = null
                    viewModel.emitMessage("Saved to private gallery")
                },
                onOpenGallery = { caption ->
                    if (caption.isNotBlank()) {
                        viewModel.updatePhoto(photo.copy(caption = caption.trim()))
                    }
                    capturedPhoto = null
                    onOpenGallery()
                },
                onRetake = {
                    viewModel.deletePhoto(photo)
                    capturedPhoto = null
                }
            )
        }
    }
}

@Composable
private fun PostCaptureReviewOverlay(
    photo: PhotoEntity,
    file: File,
    renderVersion: Long,
    watermarkConfig: WatermarkConfig,
    onUpdateWatermark: (WatermarkConfig) -> Unit,
    onShare: () -> Unit,
    onSaveToDeviceGallery: () -> Unit,
    onKeep: (String) -> Unit,
    onOpenGallery: (String) -> Unit,
    onRetake: () -> Unit
) {
    val context = LocalContext.current
    var caption by remember { mutableStateOf("") }
    var showWatermarkSheet by remember { mutableStateOf(false) }

    val imageRequest = remember(file.absolutePath, renderVersion) {
        ImageRequest.Builder(context)
            .data(file)
            .memoryCacheKey("${file.name}_$renderVersion")
            .diskCacheKey("${file.name}_$renderVersion")
            .build()
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color.Black
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Captured Memory", style = MaterialTheme.typography.titleLarge, color = Color.White)
                TextButton(onClick = onRetake) {
                    Text("Retake", color = Color(0xFFEB9B95))
                }
            }

            AsyncImage(
                model = imageRequest,
                contentDescription = "Captured baby photograph",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 8.dp)
                    .clip(RoundedCornerShape(18.dp))
            )

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { showWatermarkSheet = true },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("review_watermark_button")
                        ) {
                            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Style", style = MaterialTheme.typography.labelMedium)
                        }
                        FilledTonalButton(
                            onClick = onShare,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("review_share_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share", style = MaterialTheme.typography.labelMedium)
                        }
                        FilledTonalButton(
                            onClick = onSaveToDeviceGallery,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("review_save_gallery_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(Formatters.formatDateTime(photo.capturedAtMillis), style = MaterialTheme.typography.bodySmall)
                        photo.locationLabel?.let { loc ->
                            Text(" · $loc", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }

                    OutlinedTextField(
                        value = caption,
                        onValueChange = { caption = it },
                        label = { Text("Add a caption (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { onOpenGallery(caption) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("View Gallery")
                        }
                        Button(
                            onClick = { onKeep(caption) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Save & Shoot")
                        }
                    }
                }
            }
        }
    }

    if (showWatermarkSheet) {
        WatermarkCustomizerSheet(
            initialConfig = watermarkConfig,
            sampleTimestamp = photo.capturedAtMillis,
            sampleLocation = photo.locationLabel,
            actionLabel = "Update Photo Watermark",
            onDismiss = { showWatermarkSheet = false },
            onApply = { cfg ->
                onUpdateWatermark(cfg)
                showWatermarkSheet = false
            }
        )
    }
}

@SuppressLint("MissingPermission")
private suspend fun fetchBestAvailableLocation(context: Context): Triple<Double, Double, String>? =
    withContext(Dispatchers.IO) {
        val loc: Location? = runCatching {
            val fused = LocationServices.getFusedLocationProviderClient(context)
            suspendCancellableCoroutine<Location?> { cont ->
                fused.lastLocation
                    .addOnSuccessListener { if (cont.isActive) cont.resume(it) }
                    .addOnFailureListener { if (cont.isActive) cont.resume(null) }
            }
        }.getOrNull() ?: runCatching {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
        }.getOrNull()

        if (loc == null) return@withContext null

        val lat = loc.latitude
        val lng = loc.longitude
        val coordFallback = formatCoords(lat, lng)

        @Suppress("DEPRECATION")
        val placeLabel = runCatching {
            val geocoder = Geocoder(context, Locale("en", "IN"))
            val addresses = geocoder.getFromLocation(lat, lng, 1)
            val addr = addresses?.firstOrNull()
            listOfNotNull(addr?.subLocality, addr?.locality, addr?.adminArea)
                .distinct()
                .take(2)
                .joinToString(", ")
                .ifBlank { coordFallback }
        }.getOrDefault(coordFallback)

        Triple(lat, lng, placeLabel)
    }

private fun formatCoords(lat: Double, lng: Double): String {
    val latDir = if (lat >= 0) "N" else "S"
    val lngDir = if (lng >= 0) "E" else "W"
    return String.format(Locale.US, "%.4f° %s, %.4f° %s", abs(lat), latDir, abs(lng), lngDir)
}
