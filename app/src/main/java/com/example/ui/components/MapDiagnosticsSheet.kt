package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.service.DiagnosticStatus
import com.example.data.service.MapDiagnosticReport
import com.example.data.service.MapDiagnostics
import com.example.ui.theme.WaylineDimens
import com.example.ui.theme.WaylineTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapDiagnosticsSheet(
    preferFreeStreetMap: Boolean,
    hasGoogleKey: Boolean,
    activeEngineName: String,
    googleMapLoaded: Boolean,
    googleMapTimedOut: Boolean,
    googleRendererStatus: String,
    freeTilesLoadedCount: Int,
    lastFreeTileError: String?,
    onSelectFreeStreetMap: () -> Unit,
    onSelectGoogleMaps: () -> Unit,
    onCopiedNotice: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = WaylineTheme.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var runId by remember { mutableIntStateOf(0) }
    var isRunning by remember { mutableStateOf(true) }
    var report by remember { mutableStateOf<MapDiagnosticReport?>(null) }

    LaunchedEffect(runId, preferFreeStreetMap, activeEngineName, googleMapLoaded, freeTilesLoadedCount) {
        isRunning = true
        report = MapDiagnostics.runFullDiagnostics(
            context = context,
            activeEngineName = activeEngineName,
            googleMapLoaded = googleMapLoaded,
            googleMapTimedOut = googleMapTimedOut,
            googleRendererStatus = googleRendererStatus,
            freeTilesLoadedCount = freeTilesLoadedCount,
            lastFreeTileError = lastFreeTileError
        )
        isRunning = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.sheetSurface,
        scrimColor = Color(0x52151719)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = WaylineDimens.ScreenGutter)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Map Diagnostics",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.mainText
                )
                TextButton(
                    onClick = { runId += 1 },
                    enabled = !isRunning
                ) {
                    Text(
                        text = if (isRunning) "Checking…" else "Re-check",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.actionBlue
                    )
                }
            }

            // 1-tap Map Engine Switcher (so user never gets stuck on a blank map)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.softFill)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (preferFreeStreetMap) colors.sheetSurface else Color.Transparent)
                        .clickable { onSelectFreeStreetMap() }
                        .testTag("diag_engine_free_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Free Street Map",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (preferFreeStreetMap) colors.actionBlue else colors.secondaryText
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (!preferFreeStreetMap && hasGoogleKey) colors.sheetSurface else Color.Transparent)
                        .clickable(enabled = hasGoogleKey) { onSelectGoogleMaps() }
                        .testTag("diag_engine_google_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (hasGoogleKey) "Google Maps" else "Google (No Key)",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (!preferFreeStreetMap && hasGoogleKey) colors.actionBlue else colors.secondaryText
                    )
                }
            }

            if (isRunning && report == null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = colors.actionBlue,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.size(10.dp))
                    Text(
                        text = "Running live map & network checks…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.secondaryText
                    )
                }
            } else {
                report?.let { r ->
                    val bannerBg = when (r.overallStatus) {
                        DiagnosticStatus.OK -> Color(0xFFEAF7EE)
                        DiagnosticStatus.WARN -> Color(0xFFFFF6E5)
                        DiagnosticStatus.ERROR -> Color(0xFFFDECEC)
                    }
                    val bannerTint = when (r.overallStatus) {
                        DiagnosticStatus.OK -> Color(0xFF1E7E45)
                        DiagnosticStatus.WARN -> Color(0xFF9A5B00)
                        DiagnosticStatus.ERROR -> Color(0xFFB42318)
                    }

                    Surface(
                        color = bannerBg,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = r.summaryHeadline,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = bannerTint
                            )
                            Text(
                                text = r.summaryDetail,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.mainText
                            )
                        }
                    }

                    // Detailed Live Checks
                    Surface(
                        color = colors.sheetSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(0.6.dp, colors.hairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            r.checks.forEachIndexed { idx, item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 5.dp)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when (item.status) {
                                                    DiagnosticStatus.OK -> Color(0xFF22A06B)
                                                    DiagnosticStatus.WARN -> Color(0xFFE29B2E)
                                                    DiagnosticStatus.ERROR -> Color(0xFFD92D20)
                                                }
                                            )
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = colors.mainText
                                        )
                                        Text(
                                            text = item.detail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.secondaryText
                                        )
                                    }
                                }
                                if (idx < r.checks.lastIndex) {
                                    HorizontalDivider(
                                        thickness = WaylineDimens.DividerThickness,
                                        color = colors.divider
                                    )
                                }
                            }
                        }
                    }

                    // Live Installed APK Identity (Package + SHA-1 for Google Cloud Console)
                    Surface(
                        color = colors.softFill,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Installed APK identity (for Google Cloud key)",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.secondaryText
                            )
                            Text(
                                text = "Package: ${r.packageName}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = colors.mainText
                            )
                            Text(
                                text = "SHA-1: ${r.appSha1}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp
                                ),
                                color = colors.mainText
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                UberSecondaryButton(
                                    text = "Copy SHA-1",
                                    onClick = {
                                        clipboard.setText(AnnotatedString(r.appSha1))
                                        onCopiedNotice("Copied SHA-1 fingerprint")
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                UberSecondaryButton(
                                    text = "Copy report",
                                    onClick = {
                                        clipboard.setText(AnnotatedString(r.toShareableText()))
                                        onCopiedNotice("Copied diagnostics report")
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
