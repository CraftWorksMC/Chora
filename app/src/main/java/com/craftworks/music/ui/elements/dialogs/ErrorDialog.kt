package com.craftworks.music.ui.elements.dialogs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import com.craftworks.music.R
import com.craftworks.music.data.model.LoadError
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

@Composable
fun ErrorDialog(
    error: LoadError?,
    onRetry: () -> Unit
) {
    var showError by remember(error) { mutableStateOf(true) }

    if (error == null) {
        showError = false
        return
    }

    val message = when (error.type) {
        LoadError.Type.NETWORK -> stringResource(R.string.error_network)
        LoadError.Type.UNKNOWN -> stringResource(R.string.error_unknown)
    }

    if (error.isMinor) {
        LaunchedEffect(error, message) {
            delay(4.seconds)
            showError = false
        }

        Box (
            Modifier.fillMaxSize()
        ) {
            AnimatedVisibility(
                visible = showError,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp)
            ) {
                Snackbar(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp)
                ) {
                    Text(message)
                }
            }
        }

        return
    }

    if (showError) {
        AlertDialog(
            onDismissRequest = { showError = false },
            title = {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.rounded_error_24),
                    tint = MaterialTheme.colorScheme.error,
                    contentDescription = null
                )
            },
            text = {
                Text(
                    text = message
                )
            },
            dismissButton = {
                OutlinedButton(onClick = { showError = false }) {
                    Text(stringResource(R.string.action_close))
                }
            },
            confirmButton = {
                Button(onClick = {
                    onRetry()
                    showError = false
                }) {
                    Text(stringResource(R.string.action_retry))
                }
            }
        )
    }
}