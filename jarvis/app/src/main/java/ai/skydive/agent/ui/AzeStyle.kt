@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package ai.skydive.agent.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** The one look used by every screen: plain black or white, no decoration. */
@Composable
fun AzeTheme(themePreference: String, content: @Composable () -> Unit) {
    val dark = when (themePreference) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val colors = if (dark) {
        darkColorScheme(
            primary = Color(0xFFF2F2F2), onPrimary = Color(0xFF101010),
            primaryContainer = Color(0xFF2F2F2F), onPrimaryContainer = Color(0xFFF2F2F2),
            secondaryContainer = Color(0xFF2F2F2F), onSecondaryContainer = Color(0xFFF2F2F2),
            background = Color(0xFF0D0D0D), onBackground = Color(0xFFECECEC),
            surface = Color(0xFF0D0D0D), onSurface = Color(0xFFECECEC),
            surfaceVariant = Color(0xFF232323), onSurfaceVariant = Color(0xFFA6A6A6),
            surfaceContainerLow = Color(0xFF171717), surfaceContainer = Color(0xFF1C1C1C),
            surfaceContainerHigh = Color(0xFF232323), surfaceContainerHighest = Color(0xFF2F2F2F),
            outline = Color(0xFF454545), outlineVariant = Color(0xFF2C2C2C),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF111111), onPrimary = Color.White,
            primaryContainer = Color(0xFFE9E9E9), onPrimaryContainer = Color(0xFF111111),
            secondaryContainer = Color(0xFFE9E9E9), onSecondaryContainer = Color(0xFF111111),
            background = Color.White, onBackground = Color(0xFF111111),
            surface = Color.White, onSurface = Color(0xFF111111),
            surfaceVariant = Color(0xFFF1F1F1), onSurfaceVariant = Color(0xFF5F5F5F),
            surfaceContainerLow = Color(0xFFF7F7F7), surfaceContainer = Color(0xFFF3F3F3),
            surfaceContainerHigh = Color(0xFFEFEFEF), surfaceContainerHighest = Color(0xFFE6E6E6),
            outline = Color(0xFFC8C8C8), outlineVariant = Color(0xFFE5E5E5),
        )
    }
    MaterialTheme(colorScheme = colors, content = content)
}

/** A full screen with a back arrow and a title. */
@Composable
fun AzePage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onBack)
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .statusBarsPadding().navigationBarsPadding().imePadding(),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = MaterialTheme.colorScheme.onBackground)
            }
            Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
        }
        CompositionLocalText {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun CompositionLocalText(content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(
        LocalContentColor provides MaterialTheme.colorScheme.onBackground,
        content = content,
    )
}

@Composable
fun AzeRow(
    title: String,
    icon: ImageVector? = null,
    detail: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 52.dp).padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (!detail.isNullOrBlank()) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        trailing()
    }
}

@Composable
fun AzeSwitchRow(title: String, detail: String?, checked: Boolean, onChange: (Boolean) -> Unit) =
    AzeRow(title, detail = detail, onClick = { onChange(!checked) }) {
        Switch(checked = checked, onCheckedChange = onChange)
    }

@Composable
fun AzeSection(title: String) {
    Text(
        title,
        Modifier.padding(start = 8.dp, top = 12.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
fun AzeNote(text: String) {
    Text(
        text,
        Modifier.padding(horizontal = 8.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
