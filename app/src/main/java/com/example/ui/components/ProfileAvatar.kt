package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.ui.theme.WaylineIcons
import com.example.ui.theme.WaylineTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class AvatarPreset(
    val id: String,
    val label: String,
    val startColor: Color,
    val endColor: Color,
    val icon: ImageVector
) {
    val storageToken: String get() = "avatar:$id"
}

val QuickMapAvatarPresets: List<AvatarPreset> = listOf(
    AvatarPreset(
        id = "azure",
        label = "Sky",
        startColor = Color(0xFF38BDF8),
        endColor = Color(0xFF1A73F7),
        icon = WaylineIcons.Compass
    ),
    AvatarPreset(
        id = "emerald",
        label = "Radar",
        startColor = Color(0xFF34D399),
        endColor = Color(0xFF0E9F4D),
        icon = WaylineIcons.Navigation
    ),
    AvatarPreset(
        id = "sunset",
        label = "Sunset",
        startColor = Color(0xFFFB923C),
        endColor = Color(0xFFEA580C),
        icon = WaylineIcons.Sparkles
    ),
    AvatarPreset(
        id = "ocean",
        label = "Lagoon",
        startColor = Color(0xFF2DD4BF),
        endColor = Color(0xFF0284C7),
        icon = WaylineIcons.Globe
    ),
    AvatarPreset(
        id = "berry",
        label = "Coral",
        startColor = Color(0xFFF472B6),
        endColor = Color(0xFFE11D48),
        icon = WaylineIcons.MapPin
    ),
    AvatarPreset(
        id = "midnight",
        label = "Night",
        startColor = Color(0xFF334155),
        endColor = Color(0xFF0F172A),
        icon = WaylineIcons.Route
    )
)

fun findAvatarPreset(photoUrl: String?): AvatarPreset? {
    if (photoUrl.isNullOrBlank() || !photoUrl.startsWith("avatar:")) return null
    val id = photoUrl.removePrefix("avatar:")
    return QuickMapAvatarPresets.firstOrNull { it.id == id }
}

/**
 * Universal Quick Map circular profile avatar:
 * - Renders cloud-synced illustrated preset tokens (`avatar:<id>`) identically on all devices
 * - Renders Android Photo Picker local files (`file://...`) and Google profile photos (`https://...`) via Coil
 * - Falls back crisply to balanced two-letter initials
 */
@Composable
fun ProfileAvatar(
    name: String,
    photoUrl: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    darkInitialsFallback: Boolean = false
) {
    val colors = WaylineTheme.colors
    val initials = name
        .trim()
        .split(" ")
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
        .take(2)
        .joinToString("")
        .ifBlank { "Y" }

    val preset = findAvatarPreset(photoUrl)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                if (darkInitialsFallback) colors.primaryButtonBg else colors.softFill
            ),
        contentAlignment = Alignment.Center
    ) {
        when {
            preset != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(preset.startColor, preset.endColor)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = preset.icon,
                        contentDescription = "$name avatar",
                        tint = Color.White,
                        modifier = Modifier.size(size * 0.48f)
                    )
                }
            }

            !photoUrl.isNullOrBlank() -> {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = (size.value * 0.36f).coerceIn(11f, 24f).sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = if (darkInitialsFallback) colors.primaryButtonText else colors.mainText
                )
                AsyncImage(
                    model = photoUrl,
                    contentDescription = "$name profile photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            else -> {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = (size.value * 0.36f).coerceIn(11f, 24f).sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = if (darkInitialsFallback) colors.primaryButtonText else colors.mainText
                )
            }
        }
    }
}

/**
 * Copies and downscales a photo chosen via Android's zero-permission Photo Picker
 * into app-private storage on Dispatchers.IO with two-pass inSampleSize decoding
 * so high-resolution photos never cause Main-thread ANRs or OutOfMemoryErrors.
 */
suspend fun copyPickedPhotoToInternalAvatar(
    context: Context,
    sourceUri: Uri,
    userKey: String
): String? = withContext(Dispatchers.IO) {
    runCatching {
        val resolver = context.contentResolver
        val maxDim = 256

        // Pass 1: Read image dimensions without allocating pixel memory
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(sourceUri)?.use { BitmapFactory.decodeStream(it, null, boundsOptions) }
            ?: return@withContext null

        val rawW = boundsOptions.outWidth.coerceAtLeast(1)
        val rawH = boundsOptions.outHeight.coerceAtLeast(1)
        var sampleSize = 1
        while ((rawW / (sampleSize * 2)) >= maxDim && (rawH / (sampleSize * 2)) >= maxDim) {
            sampleSize *= 2
        }

        // Pass 2: Decode downsampled bitmap safely
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val original = resolver.openInputStream(sourceUri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOptions)
        } ?: return@withContext null

        val scale = minOf(
            maxDim.toFloat() / original.width.coerceAtLeast(1),
            maxDim.toFloat() / original.height.coerceAtLeast(1),
            1f
        )
        val targetW = (original.width * scale).toInt().coerceAtLeast(1)
        val targetH = (original.height * scale).toInt().coerceAtLeast(1)
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(original, targetW, targetH, true)
        } else {
            original
        }

        val dir = File(context.filesDir, "avatars").apply { mkdirs() }
        val safeKey = userKey.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(32).ifBlank { "local" }
        val outFile = File(dir, "profile_${safeKey}.jpg")
        FileOutputStream(outFile).use { fos ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 88, fos)
        }
        if (scaled !== original) scaled.recycle()
        original.recycle()

        // Cache-busting query string so Coil reloads immediately when photo changes
        Uri.fromFile(outFile).toString() + "?v=${System.currentTimeMillis()}"
    }.getOrNull()
}
