package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Single consistent Lucide-style stroke icon family (24dp viewport, 1.9f round stroke)
 * rendered at 22dp inside 48dp touch targets across every screen.
 */
object WaylineIcons {

    private fun lucide(name: String, block: PathBuilder.() -> Unit): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = block
            )
        }.build()
    }

    val Users: ImageVector by lazy {
        lucide("lucide_users") {
            moveTo(16f, 21f); verticalLineToRelative(-2f)
            curveToRelative(0f, -2.21f, -1.79f, -4f, -4f, -4f)
            horizontalLineTo(6f)
            curveToRelative(-2.21f, 0f, -4f, 1.79f, -4f, 4f)
            verticalLineToRelative(2f)
            moveTo(9f, 11f)
            arcToRelative(4f, 4f, 0f, true, false, 0f, -8f)
            arcToRelative(4f, 4f, 0f, true, false, 0f, 8f)
            moveTo(22f, 21f); verticalLineToRelative(-2f)
            curveToRelative(0f, -1.86f, -1.28f, -3.41f, -3f, -3.87f)
            moveTo(16f, 3.13f)
            curveToRelative(1.72f, 0.46f, 3f, 2.01f, 3f, 3.87f)
            curveToRelative(0f, 1.86f, -1.28f, 3.41f, -3f, 3.87f)
        }
    }

    val MapPin: ImageVector by lazy {
        lucide("lucide_map_pin") {
            moveTo(20f, 10f)
            curveToRelative(0f, 4.99f, -5.54f, 10.19f, -7.4f, 11.73f)
            arcToRelative(1f, 1f, 0f, false, true, -1.2f, 0f)
            curveTo(9.54f, 20.19f, 4f, 14.99f, 4f, 10f)
            arcToRelative(8f, 8f, 0f, false, true, 16f, 0f)
            moveTo(12f, 13f)
            arcToRelative(3f, 3f, 0f, true, false, 0f, -6f)
            arcToRelative(3f, 3f, 0f, true, false, 0f, 6f)
        }
    }

    val Compass: ImageVector by lazy {
        lucide("lucide_compass") {
            moveTo(12f, 22f)
            arcToRelative(10f, 10f, 0f, true, false, 0f, -20f)
            arcToRelative(10f, 10f, 0f, true, false, 0f, 20f)
            moveTo(16.24f, 7.76f)
            lineToRelative(-2.12f, 6.36f)
            lineToRelative(-6.36f, 2.12f)
            lineToRelative(2.12f, -6.36f)
            close()
        }
    }

    val Navigation: ImageVector by lazy {
        lucide("lucide_navigation") {
            moveTo(3f, 11f)
            lineTo(22f, 2f)
            lineTo(13f, 21f)
            lineTo(11f, 13f)
            lineTo(3f, 11f)
            close()
        }
    }

    val MessageCircle: ImageVector by lazy {
        lucide("lucide_message_circle") {
            moveTo(7.9f, 20f)
            arcTo(9f, 9f, 0f, true, false, 4f, 16.1f)
            lineTo(2f, 22f)
            close()
        }
    }

    val Layers: ImageVector by lazy {
        lucide("lucide_layers") {
            moveTo(12f, 2f); lineTo(2f, 7f); lineTo(12f, 12f); lineTo(22f, 7f); close()
            moveTo(2f, 12f); lineTo(12f, 17f); lineTo(22f, 12f)
            moveTo(2f, 17f); lineTo(12f, 22f); lineTo(22f, 17f)
        }
    }

    val Crosshair: ImageVector by lazy {
        lucide("lucide_crosshair") {
            moveTo(12f, 20f)
            arcToRelative(8f, 8f, 0f, true, false, 0f, -16f)
            arcToRelative(8f, 8f, 0f, true, false, 0f, 16f)
            moveTo(22f, 12f); horizontalLineTo(18f)
            moveTo(6f, 12f); horizontalLineTo(2f)
            moveTo(12f, 6f); verticalLineTo(2f)
            moveTo(12f, 22f); verticalLineTo(18f)
        }
    }

    val ChevronDown: ImageVector by lazy {
        lucide("lucide_chevron_down") {
            moveTo(6f, 9f); lineTo(12f, 15f); lineTo(18f, 9f)
        }
    }

    val ArrowLeft: ImageVector by lazy {
        lucide("lucide_arrow_left") {
            moveTo(19f, 12f); horizontalLineTo(5f)
            moveTo(12f, 19f); lineTo(5f, 12f); lineTo(12f, 5f)
        }
    }

    val Close: ImageVector by lazy {
        lucide("lucide_x") {
            moveTo(18f, 6f); lineTo(6f, 18f)
            moveTo(6f, 6f); lineTo(18f, 18f)
        }
    }

    val Plus: ImageVector by lazy {
        lucide("lucide_plus") {
            moveTo(12f, 5f); verticalLineTo(19f)
            moveTo(5f, 12f); horizontalLineTo(19f)
        }
    }

    val Send: ImageVector by lazy {
        lucide("lucide_send") {
            moveTo(22f, 2f); lineTo(11f, 13f)
            moveTo(22f, 2f); lineTo(15f, 22f); lineTo(11f, 13f); lineTo(2f, 9f); close()
        }
    }

    val Map: ImageVector by lazy {
        lucide("lucide_map") {
            moveTo(1f, 6f); verticalLineTo(22f); lineTo(8f, 18f); lineTo(16f, 22f)
            lineTo(23f, 18f); verticalLineTo(2f); lineTo(16f, 6f); lineTo(8f, 2f); close()
            moveTo(8f, 2f); verticalLineTo(18f)
            moveTo(16f, 6f); verticalLineTo(22f)
        }
    }

    val Route: ImageVector by lazy {
        lucide("lucide_route") {
            moveTo(6f, 22f); arcToRelative(3f, 3f, 0f, true, false, 0f, -6f); arcToRelative(3f, 3f, 0f, true, false, 0f, 6f)
            moveTo(9f, 19f); horizontalLineTo(17.5f); arcToRelative(3.5f, 3.5f, 0f, false, false, 0f, -7f)
            horizontalLineTo(6.5f); arcToRelative(3.5f, 3.5f, 0f, false, true, 0f, -7f); horizontalLineTo(15f)
            moveTo(18f, 8f); arcToRelative(3f, 3f, 0f, true, false, 0f, -6f); arcToRelative(3f, 3f, 0f, true, false, 0f, 6f)
        }
    }

    val Timer: ImageVector by lazy {
        lucide("lucide_timer") {
            moveTo(10f, 2f); horizontalLineTo(14f)
            moveTo(12f, 14f); lineTo(15f, 11f)
            moveTo(12f, 22f); arcToRelative(8f, 8f, 0f, true, false, 0f, -16f); arcToRelative(8f, 8f, 0f, true, false, 0f, 16f)
        }
    }

    val Sparkles: ImageVector by lazy {
        lucide("lucide_sparkles") {
            moveTo(12f, 3f); lineTo(13.8f, 8.2f); lineTo(19f, 10f); lineTo(13.8f, 11.8f)
            lineTo(12f, 17f); lineTo(10.2f, 11.8f); lineTo(5f, 10f); lineTo(10.2f, 8.2f); close()
            moveTo(19f, 16f); verticalLineTo(20f); moveTo(17f, 18f); horizontalLineTo(21f)
        }
    }

    val Copy: ImageVector by lazy {
        lucide("lucide_copy") {
            moveTo(9f, 9f); horizontalLineTo(19f); verticalLineTo(19f); horizontalLineTo(9f); close()
            moveTo(5f, 15f); horizontalLineTo(4f); verticalLineTo(4f); horizontalLineTo(15f); verticalLineTo(5f)
        }
    }

    val Share: ImageVector by lazy {
        lucide("lucide_share") {
            moveTo(4f, 12f); verticalLineTo(20f); horizontalLineTo(20f); verticalLineTo(12f)
            moveTo(16f, 6f); lineTo(12f, 2f); lineTo(8f, 6f)
            moveTo(12f, 2f); verticalLineTo(15f)
        }
    }

    val UserPlus: ImageVector by lazy {
        lucide("lucide_user_plus") {
            moveTo(16f, 21f); verticalLineToRelative(-2f)
            curveToRelative(0f, -2.21f, -1.79f, -4f, -4f, -4f); horizontalLineTo(5f)
            curveToRelative(-2.21f, 0f, -4f, 1.79f, -4f, 4f); verticalLineToRelative(2f)
            moveTo(8.5f, 11f); arcToRelative(4f, 4f, 0f, true, false, 0f, -8f); arcToRelative(4f, 4f, 0f, true, false, 0f, 8f)
            moveTo(20f, 8f); verticalLineTo(14f); moveTo(17f, 11f); horizontalLineTo(23f)
        }
    }

    val Check: ImageVector by lazy {
        lucide("lucide_check") {
            moveTo(20f, 6f); lineTo(9f, 17f); lineTo(4f, 12f)
        }
    }

    val Trash: ImageVector by lazy {
        lucide("lucide_trash") {
            moveTo(3f, 6f); horizontalLineTo(21f)
            moveTo(8f, 6f); verticalLineTo(4f); horizontalLineTo(16f); verticalLineTo(6f)
            moveTo(19f, 6f); verticalLineTo(20f); horizontalLineTo(5f); verticalLineTo(6f)
        }
    }

    val Play: ImageVector by lazy {
        lucide("lucide_play") {
            moveTo(6f, 4f); lineTo(20f, 12f); lineTo(6f, 20f); close()
        }
    }

    val Pause: ImageVector by lazy {
        lucide("lucide_pause") {
            moveTo(6f, 4f); horizontalLineTo(10f); verticalLineTo(20f); horizontalLineTo(6f); close()
            moveTo(14f, 4f); horizontalLineTo(18f); verticalLineTo(20f); horizontalLineTo(14f); close()
        }
    }

    val RotateCcw: ImageVector by lazy {
        lucide("lucide_rotate_ccw") {
            moveTo(3f, 12f); arcToRelative(9f, 9f, 0f, true, false, 3f, -6.7f); lineTo(3f, 8f)
            moveTo(3f, 3f); verticalLineTo(8f); horizontalLineTo(8f)
        }
    }

    val Radio: ImageVector by lazy {
        lucide("lucide_radio") {
            moveTo(12f, 14f); arcToRelative(2f, 2f, 0f, true, false, 0f, -4f); arcToRelative(2f, 2f, 0f, true, false, 0f, 4f)
            moveTo(16.24f, 7.76f); arcToRelative(6f, 6f, 0f, false, true, 0f, 8.48f)
            moveTo(7.76f, 16.24f); arcToRelative(6f, 6f, 0f, false, true, 0f, -8.48f)
            moveTo(19.07f, 4.93f); arcToRelative(10f, 10f, 0f, false, true, 0f, 14.14f)
            moveTo(4.93f, 19.07f); arcToRelative(10f, 10f, 0f, false, true, 0f, -14.14f)
        }
    }

    val Battery: ImageVector by lazy {
        lucide("lucide_battery") {
            moveTo(2f, 7f); horizontalLineTo(18f); verticalLineTo(17f); horizontalLineTo(2f); close()
            moveTo(22f, 10f); verticalLineTo(14f)
            moveTo(6f, 10f); verticalLineTo(14f)
            moveTo(10f, 10f); verticalLineTo(14f)
        }
    }

    val Search: ImageVector by lazy {
        lucide("lucide_search") {
            moveTo(11f, 19f)
            arcToRelative(8f, 8f, 0f, true, false, 0f, -16f)
            arcToRelative(8f, 8f, 0f, true, false, 0f, 16f)
            moveTo(21f, 21f); lineToRelative(-4.35f, -4.35f)
        }
    }

    val Car: ImageVector by lazy {
        lucide("lucide_car") {
            moveTo(19f, 17f); horizontalLineToRelative(2f); verticalLineToRelative(-5f)
            lineToRelative(-2f, -4f); horizontalLineTo(5f); lineToRelative(-2f, 4f); verticalLineToRelative(5f); horizontalLineToRelative(2f)
            moveTo(7f, 17f); horizontalLineTo(17f)
            moveTo(7f, 19f); arcToRelative(2f, 2f, 0f, true, false, 0f, -4f); arcToRelative(2f, 2f, 0f, true, false, 0f, 4f)
            moveTo(17f, 19f); arcToRelative(2f, 2f, 0f, true, false, 0f, -4f); arcToRelative(2f, 2f, 0f, true, false, 0f, 4f)
        }
    }

    val Train: ImageVector by lazy {
        lucide("lucide_train") {
            moveTo(6f, 3f); horizontalLineTo(18f); curveToRelative(1.1f, 0f, 2f, 0.9f, 2f, 2f)
            verticalLineTo(15f); curveToRelative(0f, 1.1f, -0.9f, 2f, -2f, 2f); horizontalLineTo(6f)
            curveToRelative(-1.1f, 0f, -2f, -0.9f, -2f, -2f); verticalLineTo(5f); curveToRelative(0f, -1.1f, 0.9f, -2f, 2f, -2f)
            moveTo(4f, 11f); horizontalLineTo(20f)
            moveTo(12f, 3f); verticalLineTo(11f)
            moveTo(8f, 17f); lineTo(6f, 21f)
            moveTo(16f, 17f); lineTo(18f, 21f)
            moveTo(8f, 14f); horizontalLineTo(8.01f)
            moveTo(16f, 14f); horizontalLineTo(16.01f)
        }
    }

    val Bus: ImageVector by lazy {
        lucide("lucide_bus") {
            moveTo(5f, 4f); horizontalLineTo(19f); curveToRelative(1.1f, 0f, 2f, 0.9f, 2f, 2f)
            verticalLineTo(16f); curveToRelative(0f, 1.1f, -0.9f, 2f, -2f, 2f); horizontalLineTo(5f)
            curveToRelative(-1.1f, 0f, -2f, -0.9f, -2f, -2f); verticalLineTo(6f); curveToRelative(0f, -1.1f, 0.9f, -2f, 2f, -2f)
            moveTo(3f, 10f); horizontalLineTo(21f)
            moveTo(7f, 18f); verticalLineTo(21f)
            moveTo(17f, 18f); verticalLineTo(21f)
            moveTo(7f, 14f); horizontalLineTo(7.01f)
            moveTo(17f, 14f); horizontalLineTo(17.01f)
        }
    }

    val Bike: ImageVector by lazy {
        lucide("lucide_bike") {
            moveTo(5.5f, 20.5f); arcToRelative(3.5f, 3.5f, 0f, true, false, 0f, -7f); arcToRelative(3.5f, 3.5f, 0f, true, false, 0f, 7f)
            moveTo(18.5f, 20.5f); arcToRelative(3.5f, 3.5f, 0f, true, false, 0f, -7f); arcToRelative(3.5f, 3.5f, 0f, true, false, 0f, 7f)
            moveTo(15f, 6f); arcToRelative(1f, 1f, 0f, true, false, 0f, -2f); arcToRelative(1f, 1f, 0f, true, false, 0f, 2f)
            moveTo(12f, 17f); verticalLineTo(13f); lineTo(9f, 11f); lineTo(12f, 8f); lineTo(15f, 11f); horizontalLineTo(18f)
        }
    }

    val Walk: ImageVector by lazy {
        lucide("lucide_walk") {
            moveTo(13f, 5f); arcToRelative(1.5f, 1.5f, 0f, true, false, 0f, -3f); arcToRelative(1.5f, 1.5f, 0f, true, false, 0f, 3f)
            moveTo(11f, 8f); lineTo(14f, 10f); lineTo(17f, 12f)
            moveTo(12f, 9f); lineTo(10f, 15f); lineTo(7f, 21f)
            moveTo(11f, 14f); lineTo(14f, 17f); lineTo(15f, 21f)
        }
    }

    val Globe: ImageVector by lazy {
        lucide("lucide_globe") {
            moveTo(12f, 22f); arcToRelative(10f, 10f, 0f, true, false, 0f, -20f); arcToRelative(10f, 10f, 0f, true, false, 0f, 20f)
            moveTo(2f, 12f); horizontalLineTo(22f)
            moveTo(12f, 2f); curveToRelative(2.8f, 3f, 4f, 6.4f, 4f, 10f); curveToRelative(0f, 3.6f, -1.2f, 7f, -4f, 10f)
            curveToRelative(-2.8f, -3f, -4f, -6.4f, -4f, -10f); curveToRelative(0f, -3.6f, 1.2f, -7f, 4f, -10f)
        }
    }

    val ArrowUpRight: ImageVector by lazy {
        lucide("lucide_arrow_up_right") {
            moveTo(7f, 17f); lineTo(17f, 7f)
            moveTo(7f, 7f); horizontalLineTo(17f); verticalLineTo(17f)
        }
    }

    val Clock: ImageVector by lazy {
        lucide("lucide_clock") {
            moveTo(12f, 22f); arcToRelative(10f, 10f, 0f, true, false, 0f, -20f); arcToRelative(10f, 10f, 0f, true, false, 0f, 20f)
            moveTo(12f, 6f); verticalLineTo(12f); lineTo(16f, 14f)
        }
    }

    val Smartphone: ImageVector by lazy {
        lucide("lucide_smartphone") {
            moveTo(7f, 2f); horizontalLineTo(17f); curveToRelative(1.1f, 0f, 2f, 0.9f, 2f, 2f)
            verticalLineTo(20f); curveToRelative(0f, 1.1f, -0.9f, 2f, -2f, 2f); horizontalLineTo(7f)
            curveToRelative(-1.1f, 0f, -2f, -0.9f, -2f, -2f); verticalLineTo(4f); curveToRelative(0f, -1.1f, 0.9f, -2f, 2f, -2f)
            moveTo(12f, 18f); horizontalLineTo(12.01f)
        }
    }

    val Headphones: ImageVector by lazy {
        lucide("lucide_headphones") {
            moveTo(3f, 14f); horizontalLineTo(6f); curveToRelative(1.1f, 0f, 2f, 0.9f, 2f, 2f)
            verticalLineTo(19f); curveToRelative(0f, 1.1f, -0.9f, 2f, -2f, 2f); horizontalLineTo(5f)
            curveToRelative(-1.1f, 0f, -2f, -0.9f, -2f, -2f); verticalLineTo(12f)
            arcToRelative(9f, 9f, 0f, false, true, 18f, 0f); verticalLineTo(19f)
            curveToRelative(0f, 1.1f, -0.9f, 2f, -2f, 2f); horizontalLineTo(18f)
            curveToRelative(-1.1f, 0f, -2f, -0.9f, -2f, -2f); verticalLineTo(16f)
            curveToRelative(0f, -1.1f, 0.9f, -2f, 2f, -2f); horizontalLineTo(21f)
        }
    }

    val Tablet: ImageVector by lazy {
        lucide("lucide_tablet") {
            moveTo(6f, 2f); horizontalLineTo(18f); curveToRelative(1.1f, 0f, 2f, 0.9f, 2f, 2f)
            verticalLineTo(20f); curveToRelative(0f, 1.1f, -0.9f, 2f, -2f, 2f); horizontalLineTo(6f)
            curveToRelative(-1.1f, 0f, -2f, -0.9f, -2f, -2f); verticalLineTo(4f); curveToRelative(0f, -1.1f, 0.9f, -2f, 2f, -2f)
            moveTo(12f, 18f); horizontalLineTo(12.01f)
        }
    }

    val Watch: ImageVector by lazy {
        lucide("lucide_watch") {
            moveTo(12f, 18f); arcToRelative(6f, 6f, 0f, true, false, 0f, -12f); arcToRelative(6f, 6f, 0f, true, false, 0f, 12f)
            moveTo(12f, 9f); verticalLineTo(12f); lineTo(14f, 13.5f)
            moveTo(9f, 6f); lineTo(9.8f, 2.8f); horizontalLineTo(14.2f); lineTo(15f, 6f)
            moveTo(9f, 18f); lineTo(9.8f, 21.2f); horizontalLineTo(14.2f); lineTo(15f, 18f)
        }
    }

    val Tag: ImageVector by lazy {
        lucide("lucide_tag") {
            moveTo(12f, 2f); horizontalLineTo(5f); curveToRelative(-1.7f, 0f, -3f, 1.3f, -3f, 3f)
            verticalLineTo(12f); lineTo(11.3f, 21.3f); curveToRelative(0.8f, 0.8f, 2f, 0.8f, 2.8f, 0f)
            lineTo(21.3f, 14.1f); curveToRelative(0.8f, -0.8f, 0.8f, -2f, 0f, -2.8f); close()
            moveTo(7.5f, 7.5f); horizontalLineTo(7.51f)
        }
    }

    val Laptop: ImageVector by lazy {
        lucide("lucide_laptop") {
            moveTo(4f, 5f); horizontalLineTo(20f); curveToRelative(0.6f, 0f, 1f, 0.4f, 1f, 1f)
            verticalLineTo(16f); horizontalLineTo(3f); verticalLineTo(6f); curveToRelative(0f, -0.6f, 0.4f, -1f, 1f, -1f)
            moveTo(2f, 19f); horizontalLineTo(22f)
        }
    }

    val Volume2: ImageVector by lazy {
        lucide("lucide_volume_2") {
            moveTo(11f, 5f); lineTo(6f, 9f); horizontalLineTo(2f); verticalLineTo(15f); horizontalLineTo(6f); lineTo(11f, 19f); close()
            moveTo(15.54f, 8.46f); arcToRelative(5f, 5f, 0f, false, true, 0f, 7.07f)
            moveTo(19.07f, 4.93f); arcToRelative(10f, 10f, 0f, false, true, 0f, 14.14f)
        }
    }

    val ShieldAlert: ImageVector by lazy {
        lucide("lucide_shield_alert") {
            moveTo(12f, 22f); curveToRelative(0f, 0f, 8f, -4f, 8f, -10f); verticalLineTo(5f)
            lineTo(12f, 2f); lineTo(4f, 5f); verticalLineTo(12f); curveToRelative(0f, 6f, 8f, 10f, 8f, 10f)
            moveTo(12f, 8f); verticalLineTo(12f)
            moveTo(12f, 16f); horizontalLineTo(12.01f)
        }
    }

    val Bluetooth: ImageVector by lazy {
        lucide("lucide_bluetooth") {
            moveTo(6.5f, 6.5f); lineTo(17.5f, 17.5f); lineTo(12f, 22f); verticalLineTo(2f)
            lineTo(17.5f, 6.5f); lineTo(6.5f, 17.5f)
        }
    }

    val SlidersHorizontal: ImageVector by lazy {
        lucide("lucide_sliders_horizontal") {
            moveTo(21f, 6f); horizontalLineTo(14f); moveTo(10f, 6f); horizontalLineTo(3f)
            moveTo(21f, 12f); horizontalLineTo(12f); moveTo(8f, 12f); horizontalLineTo(3f)
            moveTo(21f, 18f); horizontalLineTo(16f); moveTo(12f, 18f); horizontalLineTo(3f)
            moveTo(14f, 4f); verticalLineTo(8f)
            moveTo(8f, 10f); verticalLineTo(14f)
            moveTo(16f, 16f); verticalLineTo(20f)
        }
    }

    val Wifi: ImageVector by lazy {
        lucide("lucide_wifi") {
            moveTo(5f, 12.55f); arcToRelative(11f, 11f, 0f, false, true, 14.08f, 0f)
            moveTo(1.42f, 9f); arcToRelative(16f, 16f, 0f, false, true, 21.16f, 0f)
            moveTo(8.53f, 16.11f); arcToRelative(6f, 6f, 0f, false, true, 6.95f, 0f)
            moveTo(12f, 20f); horizontalLineTo(12.01f)
        }
    }
}


