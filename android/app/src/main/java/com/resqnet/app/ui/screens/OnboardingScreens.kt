package com.resqnet.app.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.resqnet.app.domain.model.UserRole
import com.resqnet.app.ui.navigation.Routes
import com.resqnet.app.ui.theme.AppBackground
import com.resqnet.app.ui.theme.BrandIndigo
import com.resqnet.app.ui.theme.BrandSoft
import com.resqnet.app.ui.theme.CardSurface
import com.resqnet.app.ui.theme.ConnectedGreen
import com.resqnet.app.ui.theme.PrimaryGradient
import com.resqnet.app.ui.theme.SosRed
import com.resqnet.app.ui.theme.SosRedSoft
import com.resqnet.app.ui.theme.TextPrimary
import com.resqnet.app.ui.theme.TextSecondary
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onboardingCompleted: Boolean,
    savedRole: UserRole,
    onDone: (route: String) -> Unit
) {
    LaunchedEffect(onboardingCompleted, savedRole) {
        delay(650)
        val next = when {
            !onboardingCompleted -> Routes.WELCOME
            savedRole == UserRole.RESPONDER -> Routes.RESPONDER_DASHBOARD
            else -> Routes.CITIZEN_HOME
        }
        onDone(next)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CardSurface),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(28.dp)) {
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(PrimaryGradient),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.MedicalServices,
                    contentDescription = "ResQNet",
                    tint = Color.White,
                    modifier = Modifier.size(46.dp)
                )
            }
            Spacer(Modifier.height(22.dp))
            Text(
                text = "ResQNet",
                style = MaterialTheme.typography.headlineLarge,
                color = TextPrimary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Zero-Internet Emergency SOS & Multi-Hop Relay",
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun WelcomeScreen(onContinue: () -> Unit) {
    Scaffold(
        containerColor = AppBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(PrimaryGradient),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.MedicalServices, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    text = "Offline Help When Networks Fail",
                    style = MaterialTheme.typography.headlineLarge,
                    color = TextPrimary
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "ResQNet detects nearby emergencies automatically via BLE beacons and delivers complete SOS alerts across Device A → B → C using Wi-Fi Direct.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextSecondary
                )
                Spacer(Modifier.height(22.dp))
                FeatureCard(
                    icon = Icons.Default.NotificationsActive,
                    title = "Automatic BLE Emergency Alerts",
                    description = "Nearby ResQNet phones receive an instant emergency alert notification without manual pairing."
                )
                Spacer(Modifier.height(12.dp))
                FeatureCard(
                    icon = Icons.Default.Share,
                    title = "Device A → B → C Wi-Fi Direct Relay",
                    description = "Transfers full SOS details over TCP port 8888 and forwards unseen messages safely within hop limits."
                )
                Spacer(Modifier.height(12.dp))
                FeatureCard(
                    icon = Icons.Default.CloudDone,
                    title = "7-Service AWS Cloud Sync",
                    description = "Pending reports & scene photos sync automatically to AWS when internet connectivity returns."
                )
            }

            Spacer(Modifier.height(24.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(PrimaryGradient)
                    .clickable(onClick = onContinue),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Get Started",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun FeatureCard(icon: ImageVector, title: String, description: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(BrandSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = BrandIndigo, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(4.dp))
                Text(description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
        }
    }
}

@Composable
fun RoleSelectionScreen(
    currentRole: UserRole,
    onSelectRole: (UserRole) -> Unit
) {
    Scaffold(
        containerColor = AppBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Choose Primary Mode",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )
            Text(
                text = "Every ResQNet phone automatically scans BLE beacons and can send, receive, and relay emergency reports.",
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary
            )
            Spacer(Modifier.height(4.dp))

            RoleCard(
                title = "Citizen / Victim",
                subtitle = "Trigger instant SOS + BLE emergency beacon with GPS location and track relay delivery.",
                icon = Icons.Default.Person,
                accent = SosRed,
                softTint = SosRedSoft,
                isSelected = currentRole == UserRole.CITIZEN,
                onClick = { onSelectRole(UserRole.CITIZEN) }
            )

            RoleCard(
                title = "First Responder / Relay Node",
                subtitle = "Prioritize nearby SOS alerts, receive full messages, relay to Device C, and send RESPONDER_ACK / RESOLVED.",
                icon = Icons.Default.LocalHospital,
                accent = BrandIndigo,
                softTint = BrandSoft,
                isSelected = currentRole == UserRole.RESPONDER,
                onClick = { onSelectRole(UserRole.RESPONDER) }
            )
        }
    }
}

@Composable
private fun RoleCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    softTint: Color,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 4.dp else 2.dp),
        border = if (isSelected) BorderStroke(1.5.dp, accent) else null,
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(modifier = Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(softTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                Spacer(Modifier.height(4.dp))
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                if (isSelected) {
                    Spacer(Modifier.height(6.dp))
                    Text("Selected", style = MaterialTheme.typography.labelMedium, color = ConnectedGreen)
                }
            }
        }
    }
}
