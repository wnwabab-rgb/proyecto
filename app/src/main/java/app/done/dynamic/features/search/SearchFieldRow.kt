package app.done.dynamic.features.search

import android.content.ActivityNotFoundException
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Text
import app.done.dynamic.R
import app.done.dynamic.ui.components.OwnTVIcon
import app.done.dynamic.ui.stage.StageFocus
import app.done.dynamic.ui.stage.StageSurface
import app.done.dynamic.ui.theme.StageColors
import app.done.dynamic.ui.theme.mpx
import app.done.dynamic.ui.theme.stageAccent
import app.done.dynamic.ui.theme.stageText

/**
 * Underline search display paired with the circular voice-search microphone button, sized to match
 * the fixed QWERTY keyboard width below it. Zero native IME window, zero blinking GPU animations.
 */
@Composable
internal fun SearchUnderlineBar(
    query: String,
    voiceAvailable: Boolean,
    onVoiceUnavailable: () -> Unit,
    onVoiceQuery: (String) -> Unit,
    voiceFocus: FocusRequester,
    focusDown: FocusRequester,
    onMoveRight: () -> Boolean,
    onVoiceFocused: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = stageAccent.accent
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(20.mpx),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.height(48.mpx),
            ) {
                if (query.isNotEmpty()) {
                    Text(
                        text = query,
                        style = stageText(36, 500),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Box(
                        Modifier
                            .padding(start = 3.mpx)
                            .width(2.5.mpx)
                            .height(38.mpx)
                            .background(accent),
                    )
                } else {
                    Box(
                        Modifier
                            .padding(end = 6.mpx)
                            .width(2.5.mpx)
                            .height(34.mpx)
                            .background(accent),
                    )
                    Text(
                        text = stringResource(R.string.search_title),
                        style = stageText(34, 400),
                        color = StageColors.Dim,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(10.mpx))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(2.mpx)
                    .background(accent.copy(alpha = 0.72f)),
            )
        }
        if (voiceAvailable) {
            VoiceSearchCircleButton(
                onQuery = onVoiceQuery,
                onUnavailable = onVoiceUnavailable,
                onFocused = onVoiceFocused,
                modifier = Modifier
                    .focusRequester(voiceFocus)
                    .focusProperties { down = focusDown }
                    .onPreviewKeyEvent { e ->
                        if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionRight) onMoveRight() else false
                    },
            )
        }
    }
}

/** Circular 58mpx voice-search microphone button; absent when the device has no speech recogniser. */
@Composable
private fun VoiceSearchCircleButton(
    onQuery: (String) -> Unit,
    onUnavailable: () -> Unit,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var available by remember(context) { mutableStateOf(true) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        VoiceSearch.spokenQuery(result.resultCode, matches)?.let(onQuery)
    }
    if (!available) return
    val label = stringResource(R.string.search_voice)
    val prompt = stringResource(R.string.search_voice_prompt)
    val language = LocalConfiguration.current.locales[0].toLanguageTag()
    StageSurface(
        onClick = {
            try {
                app.done.dynamic.features.pip.startAsHandOff(VoiceSearch.intent(context, prompt, language)) { launcher.launch(it) }
            } catch (_: ActivityNotFoundException) {
                available = false
                onUnavailable()
            }
        },
        radius = 28.mpx,
        focusStyle = StageFocus.FX,
        idle = Modifier,
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(56.mpx)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .semantics { contentDescription = label },
    ) { focused ->
        OwnTVIcon(
            icon = OwnTVIcon.MIC,
            tint = if (focused) Color.White else Color.White.copy(alpha = 0.88f),
            modifier = Modifier.size(26.mpx),
        )
    }
}
