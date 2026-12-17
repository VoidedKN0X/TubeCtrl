package com.vknxworks.tubectrl.data.account

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SignInHostsTest {
    @Test fun googleAndYouTube() {
        for (h in listOf("accounts.google.com", "myaccount.google.com", "www.youtube.com", "m.youtube.com", "consent.youtube.com", "accounts.google.be", "accounts.google.co.uk", "ACCOUNTS.GOOGLE.COM", "google.com"))
            assertTrue(h, SignInHosts.allowed("https", h))
    }

    @Test fun nothingElse() {
        for (h in listOf("evil.example", "google.com.evil.example", "accounts.google.com.evil.example", "notgoogle.com", "youtube.com.evil.example", "accounts.google.evil", "accounts.google.xyz", "xgoogle.com", ""))
            assertFalse(h, SignInHosts.allowed("https", h))
        assertFalse(SignInHosts.allowed("http", "accounts.google.com"))
        assertFalse(SignInHosts.allowed("intent", "accounts.google.com"))
        assertFalse(SignInHosts.allowed(null, "accounts.google.com"))
        assertFalse(SignInHosts.allowed("https", null))
    }
}
