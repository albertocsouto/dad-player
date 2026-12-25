package com.dadplayer

/** Runs [action] and ignores any failure. Only for best-effort work, such as cleaning up. */
inline fun attempt(action: () -> Unit) {
    try {
        action()
    } catch (_: Exception) {
        return
    }
}
