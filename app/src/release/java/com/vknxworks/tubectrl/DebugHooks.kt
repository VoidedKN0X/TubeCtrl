package com.vknxworks.tubectrl

/** Test hooks exist in debug builds only; a release has none. */
object DebugHooks {
    fun apply(@Suppress("UNUSED_PARAMETER") c: AppContainer) {}
}
