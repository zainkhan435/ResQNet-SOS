package com.resqnet.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.resqnet.app.domain.model.GeoLocation
import com.resqnet.app.ui.components.ResQNetTopBar
import com.resqnet.app.ui.components.SectionTitle
import com.resqnet.app.ui.components.StatusPill
import com.resqnet.app.ui.theme.AppBackground
import com.resqnet.app.ui.theme.CardBorder
import com.resqnet.app.ui.theme.CardSurface
import com.resqnet.app.ui.theme.ConnectedGreen
import com.resqnet.app.ui.theme.SosRed
import com.resqnet.app.ui.theme.SubtleSurface
import com.resqnet.app.ui.theme.TealPrimary
import com.resqnet.app.ui.theme.TealSoft
import com.resqnet.app.ui.theme.TextPrimary
import com.resqnet.app.ui.theme.TextSecondary
import com.resqnet.app.ui.theme.WarningAmber

@Composable
fun LocationConfirmationScreen(
    initialLocation: GeoLocation?,
    onCaptureGps: () -> GeoLocation?,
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
    val validCoords = parsedLat != null && parsedLng != null &&
        parsedLat in -90.0..90.0 && parsedLng in -180.0..180.0

    Scaffold(
        containerColor = AppBackground,
        topBar = {
            ResQNetTopBar(
                title = "Location Confirmation",
                subtitle = "Verify GPS or edit coordinates manually",
                onBack = onBack
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                border = BorderStroke(1.dp, CardBorder),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("GPS Permission", style = MaterialTheme.typography.titleMedium)
                        StatusPill(
                            text = if (permissionGranted) "GRANTED" else "MISSING",
                            color = if (permissionGranted) ConnectedGreen else WarningAmber
                        )
                    }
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
                                colors = ButtonDefaults.buttonColors(containerColor = TealPrimary)
                            ) {
                                Text("Grant GPS Permission")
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
                                        errorMsg = "No cached GPS fix yet — enter coordinates manually or open Maps."
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = TealPrimary)
                            ) {
                                Icon(Icons.Default.MyLocation, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Fetch Current GPS")
                            }
                        }
                        OutlinedButton(
                            onClick = { openLocationSettings(context) },
                            border = BorderStroke(1.dp, CardBorder)
                        ) {
                            Text("Settings")
                        }
                    }
                }
            }

            // Visual Map Preview Card
            Card(
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                border = BorderStroke(1.dp, CardBorder),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("Coordinate Map Preview")
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(SubtleSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(TealSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.LocationOn, contentDescription = null, tint = TealPrimary, modifier = Modifier.size(26.dp))
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = if (validCoords) {
                                    "Pin: ${"%.5f".format(parsedLat)}, ${"%.5f".format(parsedLng)}"
                                } else {
                                    "Enter or fetch GPS coordinates below"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }
                    }

                    if (validCoords) {
                        OutlinedButton(
                            onClick = {
                                val uri = Uri.parse("geo:$parsedLat,$parsedLng?q=$parsedLat,$parsedLng(ResQNet+Location)")
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            border = BorderStroke(1.dp, CardBorder)
                        ) {
                            Icon(Icons.Default.Map, contentDescription = null, tint = TealPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Preview in Device Maps App", color = TealPrimary)
                        }
                    }
                }
            }

            SectionTitle("Manual Location Editing")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = latText,
                    onValueChange = { latText = it; errorMsg = null },
                    modifier = Modifier.weight(1f),
                    label = { Text("Latitude (-90..90)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(
                    value = lngText,
                    onValueChange = { lngText = it; errorMsg = null },
                    modifier = Modifier.weight(1f),
                    label = { Text("Longitude (-180..180)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
            }

            if (errorMsg != null) {
                Text(errorMsg!!, color = SosRed, style = MaterialTheme.typography.bodyMedium)
            }

            Button(
                onClick = {
                    if (latText.isBlank() && lngText.isBlank()) {
                        onConfirmLocation(null)
                    } else if (!validCoords) {
                        errorMsg = "Enter valid Latitude (-90..90) and Longitude (-180..180), or clear both to omit."
                    } else {
                        onConfirmLocation(GeoLocation(parsedLat!!, parsedLng!!, accText.toFloatOrNull()))
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                colors = ButtonDefaults.buttonColors(containerColor = TealPrimary, contentColor = Color.White),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Check, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Confirm Location", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}
