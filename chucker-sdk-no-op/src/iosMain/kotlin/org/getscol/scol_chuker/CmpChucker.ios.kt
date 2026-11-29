package org.getscol.scol_chuker

/** No-op twin of the real [CmpChucker] — no database is opened, no Koin module is loaded. */
object CmpChucker {
    fun init() {
        // Intentionally empty.
    }
}
