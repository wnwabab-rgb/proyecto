package app.done.dynamic.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.done.dynamic.player.PlayerFailureReason

@Composable
fun PlayerFailureReason.displayText(): String = stringResource(messageRes)
