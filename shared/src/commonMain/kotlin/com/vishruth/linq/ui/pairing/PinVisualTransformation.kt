package com.vishruth.linq.ui.pairing

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/** Shows up to 6 PIN digits as `123 456` while the field keeps only the digits. */
object PinVisualTransformation : VisualTransformation {
    private const val GROUP = 3

    override fun filter(text: AnnotatedString): TransformedText {
        val digits = text.text
        val shown = if (digits.length > GROUP) digits.substring(0, GROUP) + " " + digits.substring(GROUP) else digits
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int = if (offset > GROUP) offset + 1 else offset

            override fun transformedToOriginal(offset: Int): Int =
                if (offset > GROUP) (offset - 1).coerceAtMost(digits.length) else offset.coerceAtMost(digits.length)
        }
        return TransformedText(AnnotatedString(shown), mapping)
    }
}
