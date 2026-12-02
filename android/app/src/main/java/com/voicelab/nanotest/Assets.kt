package com.voicelab.nanotest

import android.content.Context

/** Small files inside the APK. The models are downloaded separately, see Packs. */
object Assets {
    fun lines(ctx: Context, name: String): List<String> = ctx.assets.open(name).bufferedReader().use { it.readLines() }

    fun bytes(ctx: Context, name: String): ByteArray = ctx.assets.open(name).use { it.readBytes() }
}
