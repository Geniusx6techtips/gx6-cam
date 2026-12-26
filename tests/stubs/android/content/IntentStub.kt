// TEST-ONLY Android stub — never ship in the app.
// Copyright (c) 2026 GeniusX6 (Adhip Pandey) — MIT licence
package android.content

import android.net.Uri

class Intent(val action: String? = null) {
    var type: String? = null
    var flags: Int = 0
        private set
    val extras = HashMap<String, Any?>()
    var chooserTitle: CharSequence? = null
        private set
    var chooserTarget: Intent? = null
        private set

    fun putExtra(name: String, value: Uri?): Intent = apply { extras[name] = value }
    fun putExtra(name: String, value: String?): Intent = apply { extras[name] = value }
    fun addFlags(flags: Int): Intent = apply { this.flags = this.flags or flags }

    companion object {
        const val ACTION_SEND = "android.intent.action.SEND"
        const val EXTRA_STREAM = "android.intent.extra.STREAM"
        const val EXTRA_TEXT = "android.intent.extra.TEXT"
        const val FLAG_GRANT_READ_URI_PERMISSION = 0x00000001

        fun createChooser(target: Intent, title: CharSequence?): Intent =
            Intent("android.intent.action.CHOOSER").apply {
                chooserTarget = target
                chooserTitle = title
            }
    }
}
