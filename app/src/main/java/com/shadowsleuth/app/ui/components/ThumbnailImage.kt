package com.shadowsleuth.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.shadowsleuth.app.data.model.ImageMetadata
import com.shadowsleuth.app.ui.theme.LocalAppleColors

/** 方角半径 10 的缩略图(images.md:内容圆角一致)。尺寸由 modifier 决定。 */
@Composable
fun ThumbnailImage(
    image: ImageMetadata,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp
) {
    val context = LocalContext.current
    val c = LocalAppleColors.current
    val painter = rememberAsyncImagePainter(
        model = ImageRequest.Builder(context)
            .data(image.uri)
            .crossfade(true)
            .build(),
        contentScale = ContentScale.Crop
    )

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(c.fill2),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painter,
            contentDescription = image.displayName,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        if (painter.state is coil.compose.AsyncImagePainter.State.Loading ||
            painter.state is coil.compose.AsyncImagePainter.State.Error
        ) {
            Icon(
                Icons.Filled.Image,
                contentDescription = null,
                tint = c.label3,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}
