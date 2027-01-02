package ai.skydive.agent.ui

import ai.skydive.agent.service.McpState
import ai.skydive.agent.service.VoiceOrbState
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** A plain circle that grows with the sound. Only read while a call is on screen. */
@Composable
internal fun VoiceCircle(modifier: Modifier = Modifier) {
    val state by McpState.orbState.collectAsState()
    val mic by McpState.micRmsDb.collectAsState()
    val speaking by McpState.speakAmplitude.collectAsState()
    val level = when (state) {
        VoiceOrbState.LISTENING -> (mic / 10f).coerceIn(0f, 1f)
        VoiceOrbState.SPEAKING -> speaking.coerceIn(0f, 1f)
        else -> 0f
    }
    val size by animateFloatAsState(1f + level * 0.35f, label = "voice")
    Box(modifier.scale(size).background(MaterialTheme.colorScheme.onBackground, CircleShape))
}

/** The voice call: circle, what is happening, mute and end. */
@Composable
internal fun AzeCall(
    onMute: () -> Unit,
    onInterrupt: () -> Unit,
    onMinimise: () -> Unit,
    onEnd: () -> Unit,
) {
    val state by McpState.orbState.collectAsState()
    val muted by McpState.callMuted.collectAsState()
    val caption by McpState.caption.collectAsState()
    BackHandler(onBack = onMinimise)
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .statusBarsPadding().navigationBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            VoiceCircle(Modifier.size(160.dp))
        }
        Text(
            when {
                muted -> "Muted"
                state == VoiceOrbState.LISTENING -> "Listening"
                state == VoiceOrbState.THINKING -> "Thinking"
                state == VoiceOrbState.SPEAKING -> "Speaking. Tap stop to interrupt."
                else -> "Connected"
            },
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            caption,
            Modifier.padding(vertical = 16.dp).heightIn(min = 72.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 4,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            FilledTonalIconButton(onClick = onMute, modifier = Modifier.size(64.dp)) {
                Icon(if (muted) Icons.Rounded.MicOff else Icons.Rounded.Mic, if (muted) "Unmute" else "Mute")
            }
            FilledTonalIconButton(onClick = onInterrupt, modifier = Modifier.size(64.dp)) {
                Icon(Icons.Rounded.Stop, "Stop speaking")
            }
            FilledTonalIconButton(onClick = onMinimise, modifier = Modifier.size(64.dp)) {
                Icon(Icons.Rounded.PictureInPictureAlt, "Use other apps")
            }
            FilledIconButton(onClick = onEnd, modifier = Modifier.size(64.dp)) { Icon(Icons.Rounded.CallEnd, "End call") }
        }
    }
}
