package com.vknxworks.tubectrl.data.account

/**
 * The pages the Google sign-in window may open: google.com, youtube.com and their subdomains, and
 * accounts.google.<country>, over HTTPS only. Anything else a page links or redirects to isn't followed inside the
 * window that holds your Google session.
 */
object SignInHosts {
    private val country = Regex("accounts\\.google\\.([a-z]{2}|co\\.[a-z]{2}|com\\.[a-z]{2})")

    fun allowed(scheme: String?, host: String?): Boolean {
        if (!scheme.equals("https", ignoreCase = true) || host.isNullOrEmpty()) return false
        val h = host.lowercase().trimEnd('.')
        return h == "google.com" || h.endsWith(".google.com") || h == "youtube.com" || h.endsWith(".youtube.com") || country.matches(h)
    }
}
