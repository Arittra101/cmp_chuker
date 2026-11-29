package org.getscol.scol_chuker

import android.content.Context

/** No-op twin of the real [CmpChucker] — no database is opened, no Koin module is loaded. */
object CmpChucker {
    @Suppress("UNUSED_PARAMETER")
    fun init(context: Context) {
        // Intentionally empty.
    }
}
