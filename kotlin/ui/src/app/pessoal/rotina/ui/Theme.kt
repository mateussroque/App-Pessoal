package app.pessoal.rotina.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pessoal.rotina.core.Category

// O índigo da marca é a semente. Cores do sistema ficam de fora de propósito: a cor de cada
// categoria carrega significado e precisa ser a mesma em qualquer papel de parede.
private val light = lightColorScheme(
    primary = Color(0xFF4F47C7), onPrimary = Color.White,
    primaryContainer = Color(0xFFE3DFFF), onPrimaryContainer = Color(0xFF1A0A80), inversePrimary = Color(0xFFC4C0FF),
    secondary = Color(0xFF5B598A), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3DFFF), onSecondaryContainer = Color(0xFF2B2A57),
    tertiary = Color(0xFF934400), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDBC8), onTertiaryContainer = Color(0xFF6F3200),
    background = Color(0xFFF6F2FD), onBackground = Color(0xFF1B1B23),
    surface = Color(0xFFFCF8FF), onSurface = Color(0xFF1B1B23),
    surfaceVariant = Color(0xFFE4E0F2), onSurfaceVariant = Color(0xFF55535F),
    inverseSurface = Color(0xFF302F38), inverseOnSurface = Color(0xFFF3EFFA),
    error = Color(0xFFBA1A1A), onError = Color.White, errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF93000A),
    outline = Color(0xFF777585), outlineVariant = Color(0xFFC8C4D6), scrim = Color.Black,
    surfaceBright = Color(0xFFFCF8FF), surfaceDim = Color(0xFFDCD8E3),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF6F2FD), surfaceContainer = Color(0xFFF0ECF7),
    surfaceContainerHigh = Color(0xFFEAE6F2), surfaceContainerHighest = Color(0xFFE4E1EC),
)

private val dark = darkColorScheme(
    primary = Color(0xFFC4C0FF), onPrimary = Color(0xFF220A9D),
    primaryContainer = Color(0xFF3F37A8), onPrimaryContainer = Color(0xFFE3DFFF), inversePrimary = Color(0xFF534BCB),
    secondary = Color(0xFFC4C1F9), onSecondary = Color(0xFF2D2B59),
    secondaryContainer = Color(0xFF353360), onSecondaryContainer = Color(0xFFE3DFFF),
    tertiary = Color(0xFFFFB68B), onTertiary = Color(0xFF522300),
    tertiaryContainer = Color(0xFF6F3200), onTertiaryContainer = Color(0xFFFFDBC8),
    background = Color(0xFF13131A), onBackground = Color(0xFFE4E1EC),
    surface = Color(0xFF13131A), onSurface = Color(0xFFE4E1EC),
    surfaceVariant = Color(0xFF464554), onSurfaceVariant = Color(0xFFC8C4D6),
    inverseSurface = Color(0xFFE4E1EC), inverseOnSurface = Color(0xFF302F38),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005), errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF918F9F), outlineVariant = Color(0xFF464554), scrim = Color.Black,
    surfaceBright = Color(0xFF393841), surfaceDim = Color(0xFF13131A),
    surfaceContainerLowest = Color(0xFF0E0D15), surfaceContainerLow = Color(0xFF1B1B23), surfaceContainer = Color(0xFF1F1F27),
    surfaceContainerHigh = Color(0xFF2A2931), surfaceContainerHighest = Color(0xFF35343C),
)

/** Cores com significado, que o esquema do Material não tem. */
@Immutable
class Accents(
    /** Cor de cada atividade, pelo nome gravado no arquivo. */
    private val activity: Map<String, Color>,
    val water: Color,
    /** Fundo dos cartões de lista, um degrau acima do fundo da tela. */
    val card: Color,
) {
    val good: Color = activity.getValue("verde")
    val streak: Color = activity.getValue("laranja")
    fun of(key: String): Color = activity[key] ?: activity.getValue("roxo")
    fun of(c: Category): Color = of(c.color)
}

private val lightAccents = Accents(mapOf(
        "indigo" to Color(0xFF4F47C7), "roxo" to Color(0xFF8033B5), "rosa" to Color(0xFFBE2562), "vermelho" to Color(0xFFBA1A1A),
        "laranja" to Color(0xFFB34700), "amarelo" to Color(0xFF7A5900), "verde" to Color(0xFF1B7A35), "menta" to Color(0xFF00695C),
        "azul" to Color(0xFF0B63CE), "marrom" to Color(0xFF7B5138),
    ), water = Color(0xFF00708A), card = Color.White)
private val darkAccents = Accents(mapOf(
        "indigo" to Color(0xFFB4AFFF), "roxo" to Color(0xFFE0B2FF), "rosa" to Color(0xFFFFA9C4), "vermelho" to Color(0xFFFFB3AC),
        "laranja" to Color(0xFFFFB077), "amarelo" to Color(0xFFF2C14E), "verde" to Color(0xFF85D995), "menta" to Color(0xFF74DCC8),
        "azul" to Color(0xFF9CC6FF), "marrom" to Color(0xFFE2BFA5),
    ), water = Color(0xFF67D5EE), card = Color(0xFF1F1F27))

private val LocalAccents = staticCompositionLocalOf { lightAccents }
val accents: Accents @Composable @ReadOnlyComposable get() = LocalAccents.current

val colors: ColorScheme @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme
val type: Typography @Composable @ReadOnlyComposable get() = MaterialTheme.typography

/** Fontes por plataforma: o Android lê de res/font e o computador, do pacote. */
class Fonts(val text: FontFamily, val display: FontFamily)

/** Números com a mesma largura, para o relógio não tremer. */
fun TextStyle.tabular() = copy(fontFeatureSettings = "tnum")

private fun typography(f: Fonts): Typography {
    val b = Typography()
    fun TextStyle.text(w: FontWeight? = null) = copy(fontFamily = f.text, fontWeight = w ?: fontWeight, letterSpacing = 0.sp)
    fun TextStyle.display(w: FontWeight = FontWeight.Bold) = copy(fontFamily = f.display, fontWeight = w, letterSpacing = (-0.5).sp)
    return Typography(
        displayLarge = b.displayLarge.display(FontWeight.SemiBold), displayMedium = b.displayMedium.display(), displaySmall = b.displaySmall.display(),
        headlineLarge = b.headlineLarge.display(), headlineMedium = b.headlineMedium.display(), headlineSmall = b.headlineSmall.display(),
        titleLarge = b.titleLarge.text(FontWeight.SemiBold), titleMedium = b.titleMedium.text(FontWeight.SemiBold), titleSmall = b.titleSmall.text(FontWeight.SemiBold),
        bodyLarge = b.bodyLarge.text(), bodyMedium = b.bodyMedium.text(), bodySmall = b.bodySmall.text(),
        labelLarge = b.labelLarge.text(FontWeight.SemiBold), labelMedium = b.labelMedium.text(FontWeight.Medium), labelSmall = b.labelSmall.text(FontWeight.Medium),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PrumoTheme(fonts: Fonts, darkTheme: Boolean = isSystemInDarkTheme(), reduceMotion: Boolean = false, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAccents provides if (darkTheme) darkAccents else lightAccents) {
        MaterialExpressiveTheme(
            colorScheme = if (darkTheme) dark else light,
            motionScheme = if (reduceMotion) MotionScheme.standard() else MotionScheme.expressive(),
            typography = typography(fonts),
            content = content,
        )
    }
}

/** Uma forma por tipo: dá para reconhecer sem depender só da cor. */
val Category.shape: Shape
    @OptIn(ExperimentalMaterial3ExpressiveApi::class) @Composable get() = when (icon) {
        "livro", "leitura", "escola", "arte", "musica" -> MaterialShapes.Cookie4Sided.toShape()
        "haltere", "corrida", "bicicleta", "jogo", "estrela" -> MaterialShapes.Sunny.toShape()
        "maleta", "codigo", "casa", "tela", "carro", "compras", "dinheiro" -> RoundedCornerShape(12.dp)
        "talher", "cafe", "planta", "pet", "remedio" -> MaterialShapes.Cookie9Sided.toShape()
        else -> MaterialShapes.Circle.toShape()
    }
