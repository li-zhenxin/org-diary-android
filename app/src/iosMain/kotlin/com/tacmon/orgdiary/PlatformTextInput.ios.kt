@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.tacmon.orgdiary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.interop.UIKitView
import androidx.compose.ui.unit.dp
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSSelectorFromString
import platform.UIKit.UIApplication
import platform.UIKit.UIColor
import platform.UIKit.UIEdgeInsetsMake
import platform.UIKit.UIFont
import platform.UIKit.UIKeyboardTypeASCIICapable
import platform.UIKit.UIKeyboardTypeDefault
import platform.UIKit.UIKeyboardTypeURL
import platform.UIKit.UIReturnKeyType.UIReturnKeyDone
import platform.UIKit.UIScrollViewKeyboardDismissMode.UIScrollViewKeyboardDismissModeInteractive
import platform.UIKit.UITextAutocapitalizationType.UITextAutocapitalizationTypeNone
import platform.UIKit.UITextAutocorrectionType.UITextAutocorrectionTypeNo
import platform.UIKit.UITextBorderStyle.UITextBorderStyleRoundedRect
import platform.UIKit.UITextField
import platform.UIKit.UITextFieldDelegateProtocol
import platform.UIKit.UITextFieldViewMode.UITextFieldViewModeWhileEditing
import platform.UIKit.UITextView
import platform.UIKit.UITextViewBorderStyle.UITextViewBorderStyleRoundedRect
import platform.UIKit.UITextViewDelegateProtocol
import platform.UIKit.UIView
import platform.darwin.NSObject

@Composable
actual fun PlatformTextInput(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier,
    placeholder: String,
    singleLine: Boolean,
    inputType: PlatformInputType
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium
            )
            TextButton(onClick = ::dismissPlatformKeyboard) {
                Text("完成")
            }
        }

        if (singleLine) {
            UIKitView(
                factory = {
                    NativeSingleLineInput(
                        value = value,
                        placeholder = placeholder,
                        inputType = inputType,
                        onValueChange = onValueChange
                    )
                },
                modifier = Modifier.fillMaxWidth().height(46.dp),
                update = {
                    it.update(
                        value = value,
                        placeholder = placeholder,
                        inputType = inputType,
                        onValueChange = onValueChange
                    )
                },
                background = Color.Transparent,
                interactive = true
            )
        } else {
            UIKitView(
                factory = {
                    NativeMultilineInput(
                        value = value,
                        inputType = inputType,
                        onValueChange = onValueChange
                    )
                },
                modifier = Modifier.fillMaxWidth().weight(1f),
                update = {
                    it.update(
                        value = value,
                        inputType = inputType,
                        onValueChange = onValueChange
                    )
                },
                background = Color.Transparent,
                interactive = true
            )
        }
    }
}

actual fun dismissPlatformKeyboard() {
    UIApplication.sharedApplication.sendAction(
        action = NSSelectorFromString("resignFirstResponder"),
        to = null,
        from = null,
        forEvent = null
    )
}

private class NativeSingleLineInput(
    value: String,
    placeholder: String,
    inputType: PlatformInputType,
    onValueChange: (String) -> Unit
) : UIView(frame = zeroRect()) {
    private val textField = UITextField(frame = zeroRect())
    private val textDelegate = NativeTextFieldDelegate(onValueChange)

    init {
        backgroundColor = UIColor.clearColor
        textField.delegate = textDelegate
        textField.borderStyle = UITextBorderStyleRoundedRect
        textField.font = UIFont.systemFontOfSize(17.0)
        textField.autocapitalizationType = UITextAutocapitalizationTypeNone
        textField.autocorrectionType = UITextAutocorrectionTypeNo
        textField.returnKeyType = UIReturnKeyDone
        textField.clearButtonMode = UITextFieldViewModeWhileEditing
        addSubview(textField)
        update(value, placeholder, inputType, onValueChange)
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        textField.setFrame(bounds)
    }

    fun update(
        value: String,
        placeholder: String,
        inputType: PlatformInputType,
        onValueChange: (String) -> Unit
    ) {
        textDelegate.onValueChange = onValueChange
        if (textField.text.orEmpty() != value) {
            textField.text = value
        }
        textField.placeholder = placeholder
        textField.keyboardType = inputType.toUiKeyboardType()
        textField.secureTextEntry = inputType == PlatformInputType.Password
    }
}

private class NativeMultilineInput(
    value: String,
    inputType: PlatformInputType,
    onValueChange: (String) -> Unit
) : UIView(frame = zeroRect()) {
    private val textView = UITextView(frame = zeroRect())
    private val textDelegate = NativeTextViewDelegate(onValueChange)

    init {
        backgroundColor = UIColor.clearColor
        textView.delegate = textDelegate
        textView.borderStyle = UITextViewBorderStyleRoundedRect
        textView.font = UIFont.systemFontOfSize(17.0)
        textView.autocapitalizationType = UITextAutocapitalizationTypeNone
        textView.autocorrectionType = UITextAutocorrectionTypeNo
        textView.keyboardDismissMode = UIScrollViewKeyboardDismissModeInteractive
        textView.textContainerInset = UIEdgeInsetsMake(10.0, 8.0, 10.0, 8.0)
        addSubview(textView)
        update(value, inputType, onValueChange)
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        textView.setFrame(bounds)
    }

    fun update(
        value: String,
        inputType: PlatformInputType,
        onValueChange: (String) -> Unit
    ) {
        textDelegate.onValueChange = onValueChange
        if (textView.text != value) {
            textView.text = value
        }
        textView.keyboardType = inputType.toUiKeyboardType()
    }
}

private class NativeTextFieldDelegate(
    var onValueChange: (String) -> Unit
) : NSObject(), UITextFieldDelegateProtocol {
    override fun textFieldDidChangeSelection(textField: UITextField) {
        onValueChange(textField.text.orEmpty())
    }

    override fun textFieldShouldReturn(textField: UITextField): Boolean {
        textField.resignFirstResponder()
        return true
    }
}

private class NativeTextViewDelegate(
    var onValueChange: (String) -> Unit
) : NSObject(), UITextViewDelegateProtocol {
    override fun textViewDidChange(textView: UITextView) {
        onValueChange(textView.text)
    }
}

private fun PlatformInputType.toUiKeyboardType(): Long {
    return when (this) {
        PlatformInputType.Text -> UIKeyboardTypeDefault
        PlatformInputType.Uri -> UIKeyboardTypeURL
        PlatformInputType.Password -> UIKeyboardTypeASCIICapable
    }
}

private fun zeroRect() = CGRectMake(0.0, 0.0, 0.0, 0.0)
