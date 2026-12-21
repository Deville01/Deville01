package com.beta.assistant.voice

import android.content.Context
import org.vosk.Model
import org.vosk.android.StorageService
import java.io.File

/**
 * Offline Vosk models shipped inside the app (assets/):
 *   model-wake : small Indian-English model, used only to spot "Hey Beta"
 *   model-hi   : small Hindi model, used for commands when the phone has no offline speech engine
 */
object Models {
    private val loaded = mutableMapOf<String, Model>()

    fun available(context: Context, name: String): Boolean =
        context.assets.list(name)?.isNotEmpty() == true

    /** Unpacks (first run only) and loads a model on a background thread. */
    fun load(context: Context, name: String, onReady: (Model) -> Unit, onError: (Exception) -> Unit) {
        loaded[name]?.let { return onReady(it) }
        if (!available(context, name)) return onError(IllegalStateException("Voice model $name is missing from the app"))
        StorageService.unpack(context.applicationContext, name, name, { model ->
            loaded[name] = model
            onReady(model)
        }, { e -> onError(e) })
    }

    fun unpackedDir(context: Context, name: String) = File(context.getExternalFilesDir(null), name)
}
