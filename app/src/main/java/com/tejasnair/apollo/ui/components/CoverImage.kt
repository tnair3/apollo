package com.tejasnair.apollo.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import coil.compose.AsyncImage
import com.tejasnair.apollo.R

/**
 * A song's or album's cover, or [placeholder] if it has none or it can't be read. Give it a size and a
 * background through [modifier]. With [loadSize], it loads at the same size as that cover on other pages.
 * [onShown] is called once there is something to see.
 */
@Composable
internal fun CoverImage(
    path: String?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    loadSize: Int? = null,
    placeholder: Int = R.drawable.cover_missing,
    onShown: () -> Unit = {}
) {
    var isUnreadable by remember(path) { mutableStateOf(false) }

    if (path == null || isUnreadable) {
        LaunchedEffect(Unit) { onShown() }
        Box(contentAlignment = Alignment.Center, modifier = modifier) {
            Icon(
                painter = painterResource(placeholder),
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxSize(0.4f)
            )
        }
    } else {
        AsyncImage(
            model = if (loadSize == null) path else rememberCoverRequest(path, loadSize),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            onSuccess = { onShown() },
            onError = { isUnreadable = true },
            modifier = modifier
        )
    }
}
