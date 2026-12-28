package com.tejasnair.apollo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tejasnair.apollo.R

/** Give [isSelected] when the menu is a choice. The chosen item has a filled icon and a tick, so it stands out without colour. */
@Composable
fun StyledDropdownItem(
    icon: Int,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    isSelected: Boolean? = null,
    onClick: () -> Unit
) {
    StyledDropdownItem(label, tint, onClick, isSelected) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = if (isSelected == true) MaterialTheme.colorScheme.onPrimary else tint,
            modifier = Modifier.size(16.dp)
        )
    }
}

/** The same item with its own [icon], which should be 16dp. */
@Composable
internal fun StyledDropdownItem(
    label: String,
    tint: Color,
    onClick: () -> Unit,
    isSelected: Boolean? = null,
    icon: @Composable () -> Unit
) {
    DropdownMenuItem(
        text = {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = tint
            )
        },
        leadingIcon = {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(
                        color = if (isSelected == true) MaterialTheme.colorScheme.primary else tint.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(8.dp)
                    ),
                contentAlignment = Alignment.Center
            ) { icon() }
        },
        trailingIcon = if (isSelected != true) null else {
            { Icon(painterResource(R.drawable.tick), null, Modifier.size(18.dp), tint) }
        },
        onClick = onClick,
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .then(if (isSelected == null) Modifier else Modifier.semantics { selected = isSelected }),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
    )
}