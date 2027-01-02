package com.tejasnair.apollo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.tejasnair.apollo.R

/**
 * A page title with its path above it, such as "~/library> filter --favourites".
 * Give [onBack] on pages that are not tabs, and buttons through [actions]. [titleContent] draws the title
 * in a way of its own, and [iconRes] goes at the right end of its line. [overPath] is drawn over the line
 * with the path, and [pathModifier] can move or fade the path out of its way.
 */
@Composable
fun PageHeader(
    path: String,
    title: String,
    modifier: Modifier = Modifier,
    command: String? = null,
    onBack: (() -> Unit)? = null,
    titleContent: (@Composable () -> Unit)? = null,
    iconRes: Int? = null,
    pathModifier: Modifier = Modifier,
    overPath: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onBack != null) {
                    HeaderButton(
                        iconRes = R.drawable.nav_back_arrow,
                        contentDescription = "Back",
                        onClick = onBack
                    )
                }

                Text(
                    text = buildAnnotatedString {
                        append("$path>")
                        if (command != null) {
                            withStyle(SpanStyle(color = MaterialTheme.colorScheme.onBackground)) {
                                append(" $command")
                            }
                        }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = pathModifier
                        .weight(1f)
                        .padding(start = if (onBack != null) 6.dp else 0.dp)
                )

                actions()
            }

            overPath?.invoke()
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(top = 6.dp)
        ) {
            if (titleContent != null) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clearAndSetSemantics {
                            heading()
                            text = AnnotatedString(title)
                        }
                ) { titleContent() }
            } else Text(
                text = title,
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() }
            )

            if (iconRes != null) {
                val tint = MaterialTheme.colorScheme.onBackground
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier
                        .landsFromButton(iconRes, tint)
                        .size(28.dp)
                )
            }
        }
    }
}

/** A round button for the top of a page. [iconModifier] can move the icon inside it. */
@Composable
fun HeaderButton(
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onBackground,
    background: Color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
    iconModifier: Modifier = Modifier
) {
    HeaderButton(onClick, modifier, background) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = tint,
            modifier = iconModifier.size(20.dp)
        )
    }
}

/** The same button with its own [icon], which should be 20dp. */
@Composable
internal fun HeaderButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    background: Color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
    icon: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(background)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { icon() }
}
