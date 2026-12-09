package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import com.example.AppConfig
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.WildDexCrimson
import com.example.ui.viewmodel.AuthPromptRequest

@Composable
fun ContextualAuthPromptDialog(
    request: AuthPromptRequest,
    onConfirmSignIn: () -> Unit,
    onDismiss: () -> Unit
) {
    val isFirstSighting = request is AuthPromptRequest.FirstSightingBackup
    val title = when (request) {
        is AuthPromptRequest.FirstSightingBackup ->
            "Nice Catch! Sync Your ${AppConfig.APP_NAME}?"
        is AuthPromptRequest.VisionPackDownload ->
            "Sign in to Download ${request.packId.shortBadgeLabel}"
    }
    val message = when (request) {
        is AuthPromptRequest.FirstSightingBackup ->
            "${request.creatureName} is saved safely on this phone. Sign in with Google to back up your sightings to the cloud and unlock Scout & Ranger offline packs."
        is AuthPromptRequest.VisionPackDownload ->
            "${request.packId.displayName} (${formatVisionByteSize(request.packId.approxBytes)}) requires a Google account to download. Once saved, it stays ready offline on this phone anytime."
    }
    val confirmLabel = when (request) {
        is AuthPromptRequest.FirstSightingBackup -> "Sign in with Google"
        is AuthPromptRequest.VisionPackDownload -> "Sign in to Download"
    }
    val dismissLabel = if (isFirstSighting) "Not Now" else "Cancel"

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("contextual_auth_prompt_dialog"),
        icon = {
            Icon(
                imageVector = if (isFirstSighting) Icons.Filled.CloudUpload else Icons.Filled.Download,
                contentDescription = null,
                tint = if (isFirstSighting) CobaltBlue else WildDexCrimson
            )
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmSignIn,
                colors = ButtonDefaults.buttonColors(
                    containerColor = WildDexCrimson,
                    contentColor = Color.White
                ),
                modifier = Modifier.testTag("prompt_sign_in_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("prompt_not_now_button")
            ) {
                Text(dismissLabel)
            }
        }
    )
}
