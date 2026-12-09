package com.resqnet.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.resqnet.app.domain.model.GeoLocation
import com.resqnet.app.ui.components.ResQNetTopBar
import com.resqnet.app.ui.components.SectionTitle
import com.resqnet.app.ui.components.SoftCard
import com.resqnet.app.ui.components.StatusPill
import com.resqnet.app.ui.theme.AppBackground
import com.resqnet.app.ui.theme.BrandBlue
import com.resqnet.app.ui.theme.BrandIndigo
import com.resqnet.app.ui.theme.BrandSoft
import com.resqnet.app.ui.theme.ConnectedGreen
import com.resqnet.app.ui.theme.PrimaryGradient
import com.resqnet.app.ui.theme.SosRed
import com.resqnet.app.ui.theme.SubtleSurface
import com.resqnet.app.ui.theme.TextPrimary
import com.resqnet.app.ui.theme.TextSecondary
import com.resqnet.app.ui.theme.WarningAmber

@Composable
fun LocationConfirmationScreen(
    initialLocation: GeoLocation?,
    onCaptureGps: () -> GeoLocation?,
    onResolveAddress: suspend (Double, Double) -> String?,
    onConfirmLocation: (GeoLocation?) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    fun hasLocPerm(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    var permissionGranted by remember { mutableStateOf(hasLocPerm()) }
    var latText by remember { mutableStateOf(initialLocation?.lat?.toString() ?: "") }
    var lngText by remember { mutableStateOf(initialLocation?.lng?.toString() ?: "") }
    var accText by remember { mutableStateOf(initialLocation?.acc?.toString() ?: "") }
    var resolvedAddress by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionGranted = hasLocPerm()
        if (permissionGranted) {
            onCaptureGps()?.let { gps ->
                latText = "%.6f".format(gps.lat)
                lngText = "%.6f".format(gps.lng)
                accText = gps.acc?.toString() ?: ""
                errorMsg = null
            }
        }
    }

    LaunchedEffect(Unit) {
        if (permissionGranted && latText.isBlank()) {
            onCaptureGps()?.let { gps ->
                latText = "%.6f".format(gps.lat)
                lngText = "%.6f".format(gps.lng)
                accText = gps.acc?.toString() ?: ""
            }
        }
    }

    val parsedLat = latText.trim().toDoubleOrNull()
    val parsedLng = lngText.trim().toDoubleOrNull()
    val parsedAcc = accText.trim().toFloatOrNull()
    val validCoords = parsedLat != null && parsedLng != null &&
        parsedLat in -90.0..90.0 && parsedLng in -180.0..180.0

    LaunchedEffect(parsedLat, parsedLng) {
        resolvedAddress = if (validCoords && parsedLat != null && parsedLng != null) {
            onResolveAddress(parsedLat, parsedLng)
        } else {
            null
        }
    }

    Scaffold(
        containerColor = AppBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            ResQNetTopBar(
                title = "Location Verification",
                subtitle = "GPS coordinates & accuracy radius",
                onBack = onBack
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SoftCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionTitle("Location Pin")
                        if (parsedAcc != null) {
                            StatusPill(text = "±${parsedAcc.toInt()} m radius", color = BrandBlue)
                        } else {
                            StatusPill(
                                text = if (permissionGranted) "GPS READY" else "NO PERMISSION",
                                color = if (permissionGranted) ConnectedGreen else WarningAmber
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(145.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(SubtleSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            drawLine(
                                color = BrandIndigo.copy(alpha = 0.08f),
                                start = Offset(0f, center.y),
                                end = Offset(size.width, center.y),
                                strokeWidth = 2f
                            )
                            drawLine(
                                color = BrandIndigo.copy(alpha = 0.08f),
                                start = Offset(center.x, 0f),
                                end = Offset(center.x, size.height),
                                strokeWidth = 2f
                            )
                            if (validCoords) {
                                drawCircle(color = BrandBlue.copy(alpha = 0.14f), radius = 52.dp.toPx(), center = center)
                                drawCircle(color = BrandIndigo.copy(alpha = 0.24f), radius = 30.dp.toPx(), center = center)
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(BrandSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.LocationOn,
                                    contentDescription = null,
                                    tint = if (validCoords) SosRed else BrandIndigo,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = if (validCoords) {
                                    "${"%.5f".format(parsedLat)}, ${"%.5f".format(parsedLng)}"
                                } else {
                                    "Tap Refresh GPS or enter manually"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }
                    }

                    Text(
                        text = when {
                            !validCoords -> "Address: Pending coordinates"
                            !resolvedAddress.isNullOrBlank() -> "Address: $resolvedAddress"
                            else -> "Address: Offline GPS only"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        if (!permissionGranted) {
                            Button(
                                onClick = {
                                    permLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = BrandIndigo),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Text("Grant GPS Access")
                            }
                        } else {
                            Button(
                                onClick = {
                                    val gps = onCaptureGps()
                                    if (gps != null) {
                                        latText = "%.6f".format(gps.lat)
                                        lngText = "%.6f".format(gps.lng)
                                        accText = gps.acc?.toString() ?: ""
                                        errorMsg = null
                                    } else {
                                        errorMsg = "No cached GPS fix yet — enter coordinates below or open Settings."
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = BrandIndigo),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Refresh GPS")
                            }
                        }

                        if (validCoords) {
                            OutlinedButton(
                                onClick = {
                                    val uri = Uri.parse("geo:$parsedLat,$parsedLng?q=$parsedLat,$parsedLng(ResQNet+Location)")
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                                },
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Icon(Icons.Default.Map, contentDescription = null, tint = BrandIndigo, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Maps", color = BrandIndigo)
                            }
                        }
                    }
                }
            }

            SectionTitle("Manual Coordinate Override")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = latText,
                    onValueChange = { latText = it; errorMsg = null },
                    modifier = Modifier.weight(1f),
                    label = { Text("Latitude") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedTextField(
                    value = lngText,
                    onValueChange = { lngText = it; errorMsg = null },
                    modifier = Modifier.weight(1f),
                    label = { Text("Longitude") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
            }

            if (errorMsg != null) {
                Text(errorMsg!!, color = SosRed, style = MaterialTheme.typography.bodyMedium)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(PrimaryGradient)
                    .clickable {
                        if (latText.isBlank() && lngText.isBlank()) {
                            onConfirmLocation(null)
                        } else if (!validCoords) {
                            errorMsg = "Enter valid Latitude (-90..90) and Longitude (-180..180), or clear both."
                        } else {
                            onConfirmLocation(GeoLocation(parsedLat!!, parsedLng!!, parsedAcc))
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("Confirm Location", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
