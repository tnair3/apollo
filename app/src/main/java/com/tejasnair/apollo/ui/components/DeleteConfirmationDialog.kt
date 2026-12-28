package com.tejasnair.apollo.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Asks before something is deleted. [secondaryText] should say what goes and what stays. */
@Composable
fun DeleteConfirmationDialog(
    primaryText: String,
    secondaryText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmLabel: String = "Delete",
    path: String = "~/library> delete"
) {
    DialogCard(path = path, title = primaryText, onDismiss = onDismiss) {
        Text(
            text = secondaryText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 12.dp)
        )
        DialogButtons(
            confirmLabel = confirmLabel,
            enabled = true,
            onConfirm = onConfirm,
            onDismiss = onDismiss,
            isDelete = true
        )
    }
}
