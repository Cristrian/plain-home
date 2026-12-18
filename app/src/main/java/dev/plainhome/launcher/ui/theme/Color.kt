package dev.plainhome.launcher.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

private val Pine = Color(0xFF2F4A3C)
private val PineInk = Color(0xFF163026)
private val Paper = Color(0xFFF4F1EA)
private val Ink = Color(0xFF1C1B19)
private val InkMuted = Color(0xFF4E4942)
private val Line = Color(0xFFD4CDBF)
private val PaperRaised = Color(0xFFE7E1D6)

private val Night = Color(0xFF141412)
private val NightInk = Color(0xFFE8E4DC)
private val NightMuted = Color(0xFFC9C2B6)
private val NightLine = Color(0xFF3A3833)
private val NightRaised = Color(0xFF2A2926)
private val Mist = Color(0xFFD5E3D8)

internal val LightColors = lightColorScheme(
    primary = Pine,
    onPrimary = Paper,
    secondary = InkMuted,
    onSecondary = Paper,
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = PaperRaised,
    onSurfaceVariant = InkMuted,
    outline = Line,
    primaryContainer = Color(0xFFD7E4DB),
    onPrimaryContainer = PineInk,
)

internal val DarkColors = darkColorScheme(
    primary = Mist,
    onPrimary = PineInk,
    secondary = NightMuted,
    onSecondary = Night,
    background = Night,
    onBackground = NightInk,
    surface = Night,
    onSurface = NightInk,
    surfaceVariant = NightRaised,
    onSurfaceVariant = NightMuted,
    outline = NightLine,
    primaryContainer = Color(0xFF24352C),
    onPrimaryContainer = Mist,
)
