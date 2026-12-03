package com.voicelab.nanotest

import android.text.TextPaint
import android.text.style.CharacterStyle
import android.text.style.UpdateAppearance

/** A tag in the text box, glowing in its own colour. */
class TagGlow(val color: Int, private val known: Boolean, private val radius: Float) : CharacterStyle(), UpdateAppearance {
    var strength = 1f

    override fun updateDrawState(p: TextPaint) {
        p.isFakeBoldText = known
        p.isStrikeThruText = !known
        p.color = if (known) darker(color) else color
        if (known) {
            p.setShadowLayer(radius * strength, 0f, 0f, (color and 0xFFFFFF) or 0xB0000000.toInt())
        }
    }

    companion object {
        /** Dark enough to read on white (at least 4.5 to 1). */
        fun darker(c: Int): Int {
            var r = (c shr 16 and 255) / 255.0; var g = (c shr 8 and 255) / 255.0; var b = (c and 255) / 255.0
            fun lin(x: Double) = if (x <= 0.04045) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4)
            while (1.05 / (0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b) + 0.05) < 4.5) { r *= 0.96; g *= 0.96; b *= 0.96 }
            return 0xFF000000.toInt() or ((r * 255).toInt() shl 16) or ((g * 255).toInt() shl 8) or (b * 255).toInt()
        }
    }
}
