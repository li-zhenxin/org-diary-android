package com.tacmon.orgdiary

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

enum class PlatformInputType {
    Text,
    Uri,
    Password
}

@Composable
expect fun PlatformTextInput(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    inputType: PlatformInputType = PlatformInputType.Text
)

expect fun dismissPlatformKeyboard()
