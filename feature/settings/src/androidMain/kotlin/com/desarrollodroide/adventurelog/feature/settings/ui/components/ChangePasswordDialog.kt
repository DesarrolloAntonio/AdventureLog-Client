package com.desarrollodroide.adventurelog.feature.settings.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * Changing the password is a single deliberate action, so it stays a dialog rather than three
 * fields left lying open on the settings screen.
 *
 * The confirmation field is checked here rather than at the server: a mistyped password would
 * otherwise be accepted and lock the account out.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ChangePasswordDialog(
    requiresCurrentPassword: Boolean,
    isSaving: Boolean,
    /** Why the server refused the last try. */
    error: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (current: String, new: String) -> Unit
) {
    var current by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var reveal by remember { mutableStateOf(false) }

    val mismatch = confirmation.isNotEmpty() && confirmation != newPassword
    val canSubmit = newPassword.isNotEmpty() &&
        confirmation == newPassword &&
        (!requiresCurrentPassword || current.isNotEmpty()) &&
        !isSaving

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        icon = { DialogBadge(Icons.Outlined.Key) },
        title = { Text("Change password", textAlign = TextAlign.Center) },
        text = {
            Column {
                if (requiresCurrentPassword) {
                    PasswordField(
                        value = current,
                        onValueChange = { current = it },
                        label = "Current password",
                        reveal = reveal,
                        onToggleReveal = { reveal = !reveal }
                    )
                    Spacer(Modifier.height(12.dp))
                }
                PasswordField(
                    value = newPassword,
                    onValueChange = { newPassword = it },
                    label = "New password",
                    reveal = reveal,
                    onToggleReveal = { reveal = !reveal }
                )
                Spacer(Modifier.height(12.dp))
                PasswordField(
                    value = confirmation,
                    onValueChange = { confirmation = it },
                    label = "Confirm new password",
                    reveal = reveal,
                    onToggleReveal = { reveal = !reveal },
                    isError = mismatch,
                    supportingText = if (mismatch) "The passwords do not match." else null
                )
                if (error != null) {
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(current, newPassword) },
                enabled = canSubmit,
                shapes = ButtonDefaults.shapes()
            ) {
                if (isSaving) {
                    LoadingIndicator(modifier = Modifier.size(24.dp), color = LocalContentColor.current)
                    Spacer(Modifier.size(8.dp))
                }
                Text("Change password")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving, shapes = ButtonDefaults.shapes()) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    reveal: Boolean,
    onToggleReveal: () -> Unit,
    isError: Boolean = false,
    supportingText: String? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        isError = isError,
        supportingText = supportingText?.let { { Text(it) } },
        visualTransformation = if (reveal) {
            VisualTransformation.None
        } else {
            PasswordVisualTransformation()
        },
        trailingIcon = {
            IconButton(onClick = onToggleReveal, shapes = IconButtonDefaults.shapes()) {
                Icon(
                    imageVector = if (reveal) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (reveal) "Hide password" else "Show password"
                )
            }
        },
        modifier = Modifier.fillMaxWidth()
    )
}
