package com.resqnet.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.resqnet.app.domain.model.UserRole
import com.resqnet.app.ui.navigation.Routes
import com.resqnet.app.ui.theme.ConnectedGreen
import com.resqnet.app.ui.theme.NavyBackground
import com.resqnet.app.ui.theme.NavyBorder
import com.resqnet.app.ui.theme.NavySurface
import com.resqnet.app.ui.theme.ResponderSky
import com.resqnet.app.ui.theme.SosRed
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
        delay(900)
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
            .background(NavyBackground),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .clip(CircleShape)
                    .background(SosRed.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Emergency,
                    contentDescription = "ResQNet",
                    tint = SosRed,
                    modifier = Modifier.size(48.dp)
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = "ResQNet",
                style = MaterialTheme.typography.headlineLarge,
                color = TextPrimary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Offline Emergency SOS Communication System",
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun WelcomeScreen(onContinue: () -> Unit) {
    Scaffold(containerColor = NavyBackground) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Stay Reachable When Networks Fail",
                    style = MaterialTheme.typography.headlineLarge,
                    color = TextPrimary
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "ResQNet lets citizens and first responders exchange SOS alerts even without mobile data, cellular coverage, or Wi-Fi routers.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextSecondary
                )
                Spacer(Modifier.height(24.dp))
                FeatureCard(
                    icon = Icons.Default.WifiTethering,
                    title = "Zero-Internet Wi-Fi Direct",
                    description = "Discovers nearby Android phones directly and sends SOS alerts over local TCP sockets."
                )
                Spacer(Modifier.height(12.dp))
                FeatureCard(
                    icon = Icons.Default.Emergency,
                    title = "Two-Way Acknowledgements",
                    description = "Responders triage alerts by severity and send instant RESPONDER_ACK and RESOLVED confirmations."
                )
                Spacer(Modifier.height(12.dp))
                FeatureCard(
                    icon = Icons.Default.CloudDone,
                    title = "Automatic AWS Sync",
                    description = "Locally queued emergencies automatically synchronize to AWS DynamoDB & SNS once connectivity returns."
                )
            }

            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onContinue,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SosRed, contentColor = TextPrimary),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Select Your Role", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun FeatureCard(icon: ImageVector, title: String, description: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = NavySurface),
        border = BorderStroke(1.dp, NavyBorder),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            Icon(icon, contentDescription = null, tint = ResponderSky, modifier = Modifier.size(28.dp))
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
    Scaffold(containerColor = NavyBackground) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Choose Operating Mode",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )
            Text(
                text = "You can switch between Citizen and Responder roles anytime from Settings.",
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary
            )
            Spacer(Modifier.height(8.dp))

            RoleCard(
                title = "Citizen",
                subtitle = "Create and broadcast emergency SOS alerts to nearby responders, even completely offline.",
                icon = Icons.Default.Person,
                accent = SosRed,
                isSelected = currentRole == UserRole.CITIZEN,
                onClick = { onSelectRole(UserRole.CITIZEN) }
            )

            RoleCard(
                title = "Responder",
                subtitle = "Discover nearby devices, receive priority-sorted SOS alerts, acknowledge and mark incidents resolved.",
                icon = Icons.Default.LocalHospital,
                accent = ConnectedGreen,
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
    accent: androidx.compose.ui.graphics.Color,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = NavySurface),
        border = BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) accent else NavyBorder),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(modifier = Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                Spacer(Modifier.height(4.dp))
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
        }
    }
}
