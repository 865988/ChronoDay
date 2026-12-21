package com.chronoday.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * 顶部栏统一样式的「新建」空心圆加号按钮，与全站 Outlined 线性顶栏图标在尺寸与视觉重量上保持 1:1 一致。
 */
@Composable
fun TopBarAddButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    IconButton(
        onClick = onClick,
        modifier = modifier
    ) {
        Icon(
            imageVector = Icons.Outlined.AddCircleOutline,
            contentDescription = contentDescription
        )
    }
}
