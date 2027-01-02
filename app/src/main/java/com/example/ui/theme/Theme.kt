package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color

private val ColorElevatedHighest = androidx.compose.ui.graphics.Color(0xFF2B354C)
private val ColorOutlineSubtle = androidx.compose.ui.graphics.Color(0xFF1E2638)

private val CrimsonReelColorScheme = darkColorScheme(
    primary = SoftCrimson,
    onPrimary = OnCrimson,
    primaryContainer = CrimsonContainer,
    onPrimaryContainer = OnCrimsonContainer,
    secondary = SkyStream,
    onSecondary = MidnightSlate,
    secondaryContainer = ElevatedSlate,
    onSecondaryContainer = IceWhite,
    tertiary = EmeraldReady,
    onTertiary = MidnightSlate,
    background = MidnightSlate,
    onBackground = IceWhite,
    surface = DeepSlate,
    onSurface = IceWhite,
    surfaceVariant = GraphiteSlate,
    onSurfaceVariant = CoolSilver,
    surfaceContainerLowest = MidnightSlate,
    surfaceContainerLow = DeepSlate,
    surfaceContainer = GraphiteSlate,
    surfaceContainerHigh = ElevatedSlate,
    surfaceContainerHighest = ColorElevatedHighest,
    outline = HairlineSlate,
    outlineVariant = ColorOutlineSubtle,
    error = DangerRed,
    onError = MidnightSlate,
    errorContainer = DangerContainer,
    onErrorContainer = OnCrimsonContainer
)

private val CrimsonReelShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun CrimsonReelTheme(content: @Composable () -> Unit) {
    val palette = when (com.example.reelApp().options.theme) {
        1 -> CrimsonReelColorScheme.copy(background = Color.Black, surface = Color.Black,
            surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xff0c0c0c),
            surfaceContainer = Color(0xff151515), surfaceContainerHigh = Color(0xff202020),
            surfaceContainerHighest = Color(0xff292929), outline = Color(0xff303030),
            surfaceVariant = Color(0xff151515), outlineVariant = Color(0xff202020))
        2 -> CrimsonReelColorScheme.copy(primary = Color(0xff80caff), primaryContainer = Color(0xff153550),
            onPrimaryContainer = Color(0xffd9edff), onPrimary = Color(0xff001b32),
            background = Color(0xff06121e), surfaceContainerLow = Color(0xff102031))
        3 -> CrimsonReelColorScheme.copy(primary = Color(0xffc7a8ff), primaryContainer = Color(0xff412964),
            onPrimaryContainer = Color(0xfff2e4ff), onPrimary = Color(0xff211032),
            background = Color(0xff100b19), surfaceContainerLow = Color(0xff21182d))
        AURORA -> CrimsonReelColorScheme.copy(
            primary = Color(0xff84efc5), onPrimary = Color(0xff002f28),
            primaryContainer = Color(0xff125248), onPrimaryContainer = Color(0xffbaffdf),
            secondary = Color(0xff8cdde7), secondaryContainer = Color(0xff154050),
            tertiary = Color(0xffffd49a), background = Color(0xff03131e),
            surface = Color(0xff092431), surfaceVariant = Color(0xff143441),
            surfaceContainerLowest = Color(0xff041721), surfaceContainerLow = Color(0xee0a2230),
            surfaceContainer = Color(0xff10313e), surfaceContainerHigh = Color(0xff173d49),
            surfaceContainerHighest = Color(0xff214955), onSurfaceVariant = Color(0xffc0dcd9),
            outline = Color(0xff386064), outlineVariant = Color(0xff214450))
        else -> CrimsonReelColorScheme
    }
    MaterialTheme(
        colorScheme = palette,
        typography = CrimsonReelTypography,
        shapes = CrimsonReelShapes,
        content = {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides palette.onBackground,
                content = content
            )
        }
    )
}
