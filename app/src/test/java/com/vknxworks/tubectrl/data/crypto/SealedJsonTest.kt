package com.vknxworks.tubectrl.data.crypto

import com.vknxworks.tubectrl.data.account.Account
import com.vknxworks.tubectrl.data.account.AccountStore
import com.vknxworks.tubectrl.data.library.LibraryRepository
import com.vknxworks.tubectrl.data.library.Library
import com.vknxworks.tubectrl.data.library.Subscription
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread

/** The data key, the sealed files and the saved account, with a made-up Keystore whose keys can stop working. */
class SealedJsonTest {
    /** Every wrap has a key of its own ("n:" + the bytes turned over); [dead] ones don't open. */
    private class FakeKeystore : KeyWrapper {
        var count = 0
        val dead = HashSet<Int>()
        var makes = true
        var busy = false
        override fun isBusy(error: Throwable) = busy
        override fun wrap(plain: ByteArray): ByteArray {
            check(makes && !busy) { "no new keys" }
            count++
            return byteArrayOf(count.toByte()) + plain.reversedArray()
        }
        override fun unwrap(wrapped: ByteArray): ByteArray {
            check(!busy && wrapped[0].toInt() !in dead) { "unusable key" }
            return wrapped.copyOfRange(1, wrapped.size).reversedArray()
        }
        /** Key 0 stands for the one of earlier versions. */
        override fun isOld(wrapped: ByteArray) = wrapped[0].toInt() == 0
        fun allDead() { dead += 0..count }
    }

    private lateinit var dir: File
    private val hw = FakeKeystore()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val key1 get() = File(dir, "data.key")
    private val key2 get() = File(dir, "data.key.2")

    @Before
    fun setUp() { dir = Files.createTempDirectory("tubectrl").toFile() }

    @After
    fun tearDown() {
        scope.cancel()
        dir.deleteRecursively()
    }

    private fun keys() = DataKeyStore(dir, hw)
    private fun file(name: String = "x.json", keys: DataKeyStore = keys()) = SealedJson(dir, name, keys)
    private fun until(what: String, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!ok()) { check(System.currentTimeMillis() < end) { "never: $what" }; Thread.sleep(5) }
    }

    /**
     * What is on the disk now, only looked at. A second [SealedJson] on the same file clears away the half-written one of
     * the first; the app has one for each file, so only a test that waits for a write could do that.
     */
    private fun onDisk(name: String): String? = runCatching {
        String(SealedFile.open(hw.unwrap(key1.readBytes()), File(dir, name).readBytes()), Charsets.UTF_8)
    }.getOrNull()

    @Test
    fun eitherWrapIsEnoughAndTheOtherIsMadeAgain() {
        val key = keys().get(create = true)!!
        assertTrue(key1.exists() && key2.exists())
        for (n in 1..2) {
            hw.dead += listOf(key1, key2)[n - 1].readBytes()[0].toInt()
            assertArrayEquals(key, keys().get(create = false))
            assertArrayEquals(key, hw.unwrap(key1.readBytes()))
            assertArrayEquals(key, hw.unwrap(key2.readBytes()))
        }
    }

    @Test
    fun anEarlierVersionsKeyMovesByItself() {
        val key = ByteArray(32) { it.toByte() }
        key1.writeBytes(byteArrayOf(0) + key.reversedArray())
        repeat(3) { assertArrayEquals(key, keys().get(create = false)) }
        assertFalse(hw.isOld(key1.readBytes()) || hw.isOld(key2.readBytes()))
        hw.dead += 0
        assertArrayEquals(key, keys().get(create = false))
        // The Keystore makes no new keys right now: the old wrap stays and keeps working.
        hw.dead.clear(); hw.makes = false; key2.delete()
        key1.writeBytes(byteArrayOf(0) + key.reversedArray())
        assertArrayEquals(key, keys().get(create = false))
        assertTrue(hw.isOld(key1.readBytes()))
    }

    @Test
    fun nothingIsReplacedByReadingOrByAList() {
        assertTrue(file().write("one"))
        hw.allDead()
        val before = dir.listFiles()!!.associate { it.name to it.readBytes().toList() }
        val f = file()
        assertNull(f.read().text)
        assertTrue(f.unreadable)
        assertFalse(f.write("a list", must = false))
        assertEquals(before, dir.listFiles()!!.associate { it.name to it.readBytes().toList() })
        hw.dead.clear()
        assertEquals("one", file().read().text)
    }

    @Test
    fun somethingNewIsSavedSealedAndTheOldComesBack() {
        file().write("one")
        hw.allDead()
        assertTrue(file().write("two"))
        assertTrue(dir.listFiles()!!.filter { it.name.startsWith("x.json") }.all { SealedFile.isSealed(it) })
        assertEquals("two", file().read().text)
        assertEquals(emptyList<String>(), file().read().older)
        hw.dead.clear()
        val f = file()
        assertEquals("two", f.read().text)
        assertEquals(listOf("one"), f.read().older)
        f.forgetOlder()
        assertEquals(emptyList<String>(), file().read().older)
        assertEquals("two", file().read().text)
    }

    /** Not readable at the start, readable again when something is saved: the old one is not written over. */
    @Test
    fun whatOpensAgainInTheSameRunIsNotWrittenOver() {
        for (lost in listOf(true, false)) {
            file().write("one")
            if (lost) hw.allDead() else hw.busy = true
            val f = file()
            assertNull(f.read().text)
            hw.dead.clear(); hw.busy = false
            assertTrue(f.write("two"))
            assertEquals("two", file().read().text)
            assertEquals(listOf("one"), file().read().older)
            file().wipe()
        }
    }

    @Test
    fun whileThePhoneDoesNotAnswerNothingChanges() {
        file().write("one")
        val before = dir.listFiles()!!.associate { it.name to it.readBytes().toList() }
        hw.busy = true
        val f = file()
        assertNull(f.read().text)
        assertFalse(f.write("two"))
        assertTrue(f.busy)
        assertEquals(before, dir.listFiles()!!.associate { it.name to it.readBytes().toList() })
    }

    @Test
    fun withoutAnyKeyNothingIsWrittenUnsealed() {
        hw.makes = false
        assertFalse(file().write("secret"))
        assertEquals(0, dir.listFiles()!!.size)
    }

    private fun account(vararg cookies: Pair<String, String>) = Account(
        kind = "cookies",
        cookies = (listOf("LOGIN_INFO" to "x", "SAPISID" to "s") + cookies).map { listOf(it.first, it.second) },
    )

    /** Answers that arrive at the same moment each renew another cookie: all of them are there at the next start. */
    @Test
    fun cookiesRenewedByAnswersAtTheSameMomentAreAllKept() {
        repeat(20) { round ->
            val keys = keys()
            val store = AccountStore(file("account.json", keys), scope)
            store.set(account())
            val go = CountDownLatch(1)
            val all = (1..16).map { n -> thread { go.await(); for (i in 1..5) store.rotated(listOf("C$n=$round-$i; Path=/; Secure")) } }
            go.countDown()
            all.forEach { it.join() }
            val want = store.account.value!!
            for (n in 1..16) assertEquals("$round-5", want.cookie("C$n"))
            until("the newest account is on the disk") { onDisk("account.json") == kotlinx.serialization.json.Json.encodeToString(Account.serializer(), want) }
            // And nothing older lands after it.
            Thread.sleep(20)
            val again = AccountStore(file("account.json"), scope)
            until("read again") { again.account.value != null }
            assertEquals(want, again.account.value)
        }
    }

    @Test
    fun aSignInThatCantBeReadComesBackButNotAfterSigningOut() {
        val first = AccountStore(file("account.json"), scope)
        first.set(account("A" to "1"))
        until("saved") { onDisk("account.json") != null }
        hw.allDead()
        val lost = AccountStore(file("account.json"), scope)
        until("said") { lost.unreadable.value }
        assertNull(lost.account.value)
        hw.dead.clear()
        val back = AccountStore(file("account.json"), scope)
        until("back") { back.account.value != null }
        // Signed in again while the old one can't be read, then signed out: the old one must not return.
        hw.allDead()
        val again = AccountStore(file("account.json"), scope)
        until("said again") { again.unreadable.value }
        again.set(account("B" to "2"))
        until("saved again") { onDisk("account.json") != null }
        assertTrue(kotlinx.coroutines.runBlocking { again.signOut() })
        until("signed out") { dir.listFiles()!!.none { it.name.startsWith("account.json") } }
        hw.dead.clear()
        assertNull(file("account.json").read().text)
        assertEquals(emptyList<String>(), file("account.json").read().older)
    }

    @Test
    fun aLibraryThatCouldntBeReadIsAddedToTheNewOne() {
        fun open(): LibraryRepository = LibraryRepository(file("library.json"), scope).also { l -> until("loaded") { l.loaded.value } }
        fun Library.names() = subscriptions.map { it.id }.toSet()
        open().run { update { it.subscribe("one", "One", null, 1) }; assertTrue(flush()) }
        hw.allDead()
        open().run {
            assertTrue(unreadable.value)
            assertFalse("nothing to save yet", flush())
            update { it.subscribe("two", "Two", null, 2) }
            assertTrue(flush())
        }
        assertEquals(setOf("two"), open().library.value.names())
        hw.dead.clear()
        assertEquals(setOf("one", "two"), open().library.value.names())
        until("merged once") { dir.listFiles()!!.none { "library.json.unreadable" in it.name } }
        open().run { update { l -> l.copy(subscriptions = l.subscriptions.filter { it.id != "one" }) }; assertTrue(flush()) }
        assertEquals(setOf("two"), open().library.value.names())
    }

    // ---- damaged files

    private fun library(twice: Boolean = true) = LibraryRepository(
        if (twice) SealedJson(dir, "library.json", keys(), copies = File(dir, "safe"), fits = LibraryRepository::fits) else SealedJson(dir, "library.json", keys()), scope,
    ).also { l -> until("loaded") { l.loaded.value } }

    private fun LibraryRepository.follow(id: String) = apply { update { it.copy(subscriptions = it.subscriptions + Subscription(id, id)) }; until("saved") { flush() } }
    private fun LibraryRepository.ids() = library.value.subscriptions.map { it.id }.toSet()

    /** The first bytes damaged: it looks like an ordinary file then, and an earlier version took it for an empty library. */
    private fun damage(f: File) = f.writeBytes(f.readBytes().also { it[0] = 0 })

    @Test
    fun aDamagedLibraryComesBack() {
        library().follow("UCone")
        damage(File(dir, "library.json"))
        val again = library()
        assertEquals(setOf("UCone"), again.ids())
        assertFalse(again.unreadable.value)
        // Good twice again without any change of yours.
        damage(File(dir, "safe/library.json.copy"))
        assertEquals(setOf("UCone"), library().ids())
        again.follow("UCtwo")
        assertEquals(setOf("UCone", "UCtwo"), library().ids())
    }

    @Test
    fun bothDamagedIsSaidAndSetAside() {
        library().follow("UCone")
        val f = File(dir, "library.json")
        damage(f)
        damage(File(dir, "safe/library.json.copy"))
        val bytes = f.readBytes()
        val again = library()
        assertTrue(again.unreadable.value)
        again.follow("UCtwo")
        assertTrue(dir.listFiles()!!.any { it.name.startsWith("library.json.unreadable") && it.readBytes().contentEquals(bytes) })
    }

    /** The secure storage doesn't answer at the start, and does when you follow a channel. */
    @Test
    fun aLibraryThatWasOnlyBusyIsMergedAgain() {
        library().follow("UCone")
        hw.busy = true
        val l = library()
        assertTrue(l.unreadable.value)
        assertEquals(emptySet<String>(), l.ids())
        hw.busy = false
        l.follow("UCtwo")
        assertEquals(setOf("UCone", "UCtwo"), library().ids())
        until("one file again") { dir.listFiles()!!.none { "unreadable" in it.name } }
        assertEquals(setOf("UCone", "UCtwo"), library().ids())
    }

    /** An update: a library from the version before gets its copy at the first start. */
    @Test
    fun anOlderLibraryGetsItsCopy() {
        library(twice = false).follow("UCone")
        assertEquals(setOf("UCone"), library().ids())
        damage(File(dir, "library.json"))
        assertEquals(setOf("UCone"), library().ids())
    }

    @Test
    fun aSignInComesBackAndASignOutDoesNot() {
        fun account() = AccountStore(SealedJson(dir, "account.json", keys(), copies = File(dir, "safe"), fits = AccountStore::fits), scope)
        fun oauth(t: String) = Account(kind = "oauth", refreshToken = t)
        val f = File(dir, "account.json")
        val copy = File(dir, "safe/account.json.copy")
        val a = account()
        a.set(oauth("ann"))
        until("saved") { copy.exists() }
        until("saved twice") { f.readBytes().contentEquals(copy.readBytes()) }
        val ann = f.readBytes()
        a.set(oauth("ben"))
        // Only looked at from outside: a second SealedJson on the same file would delete the first one's unfinished write.
        until("saved again") { !f.readBytes().contentEquals(ann) && copy.exists() && f.readBytes().contentEquals(copy.readBytes()) }
        assertTrue(AccountStoreText(dir, keys()).contains("ben"))
        damage(f)
        val b = account()
        until("back") { b.account.value?.refreshToken == "ben" }
        b.set(null)
        until("gone") { !f.exists() && !copy.exists() }
        val c = account()
        Thread.sleep(100)
        assertNull(c.account.value)
        assertFalse(c.unreadable.value)
    }

    /** Up to 0.3.0 a sign-in that couldn't be opened at one start was renamed, and people signed in again. */
    @Test
    fun aRenamedSignInIsOfferedAndNeverTakesThePlaceOfANewerOne() {
        fun account() = AccountStore(SealedJson(dir, "account.json", keys(), copies = File(dir, "safe"), fits = AccountStore::fits), scope)
        val f = File(dir, "account.json")
        val copy = File(dir, "safe/account.json.copy")
        val old = File(dir, "account.json.unreadable")
        SealedJson(dir, "account.json", keys()).write("""{"kind":"oauth","refresh_token":"ann"}""")
        assertTrue(f.renameTo(old))
        val ann = old.readBytes()
        SealedJson(dir, "account.json", keys()).write("""{"kind":"oauth","refresh_token":"ben"}""")
        // Both open: the newer one, at every start.
        repeat(3) {
            val a = account()
            until("signed in") { a.account.value != null }
            assertEquals("ben", a.account.value?.refreshToken)
            until("twice") { copy.exists() }
        }
        // Only the newer one can't be read: said, and the old one doesn't take its place.
        val ben = f.readBytes()
        damage(f)
        damage(copy)
        val b = account()
        until("said") { b.unreadable.value }
        assertNull(b.account.value)
        assertArrayEquals(ann, old.readBytes())
        f.writeBytes(ben)
        val c = account()
        until("back") { c.account.value?.refreshToken == "ben" }
        // Only the renamed one is left, as after 0.3.0's "Sign out": never signed in by itself, but offered.
        f.delete()
        copy.delete()
        val d = account()
        until("offered") { d.earlier.value }
        assertNull(d.account.value)
        assertFalse(d.unreadable.value)
        assertArrayEquals(ann, old.readBytes())
        // The key is away: it can't be used, and nothing changes.
        hw.allDead()
        val shut = account()
        until("offered too") { shut.earlier.value }
        assertFalse(runBlocking { shut.useEarlier() })
        assertNull(shut.account.value)
        assertTrue(shut.earlier.value)
        assertArrayEquals(ann, old.readBytes())
        hw.dead.clear()
        val e = account()
        until("offered again") { e.earlier.value }
        assertTrue(runBlocking { e.useEarlier() })
        assertEquals("ann", e.account.value?.refreshToken)
        assertFalse(e.earlier.value)
        until("in its place") { copy.exists() && !old.exists() }
        val g = account()
        until("still signed in") { g.account.value?.refreshToken == "ann" }
    }

    /** Up to 0.3.0 a file was written readable when the phone gave no key. */
    @Test
    fun whatWasWrittenReadableIsSealedAtTheFirstStartWithAKey() {
        val ann = """{"kind":"oauth","refresh_token":"ann"}"""
        val cut = """{"kind":"oauth","refresh_tok"""
        fun account() = AccountStore(SealedJson(dir, "account.json", keys(), copies = File(dir, "safe"), fits = AccountStore::fits), scope)
        fun signedIn() = account().let { a -> until("signed in") { a.account.value != null }; a.account.value!!.refreshToken }
        fun readable() = dir.walk().filter { it.isFile }.filter { "refresh_tok" in it.readText(Charsets.ISO_8859_1) }.map { it.name }.toSet()
        val f = File(dir, "account.json").apply { writeText(ann) }
        val old = File(dir, "account.json.unreadable").apply { writeText(cut); setLastModified(1_000_000) }
        File(dir, "account.json.tmp").writeText(ann)
        // No key: signed in, and what counts is as it was.
        hw.busy = true
        keys().get(create = true)
        assertEquals("ann", signedIn())
        assertEquals(ann, f.readText())
        assertEquals(setOf(f.name, old.name), readable())
        // It can't be written: the same, and nothing half is left behind.
        hw.busy = false
        val tmp = File(dir, "account.json.tmp").apply { mkdirs(); File(this, "x").writeText("in the way") }
        assertEquals("ann", signedIn())
        assertEquals(ann, f.readText())
        tmp.deleteRecursively()
        // A key, and nothing is changed by anyone.
        assertEquals("ann", signedIn())
        assertEquals(emptySet<String>(), readable())
        assertTrue(SealedFile.isSealed(f) && SealedFile.isSealed(old) && SealedFile.isSealed(File(dir, "safe/account.json.copy")))
        assertArrayEquals(cut.toByteArray(), SealedFile.open(keys().get(create = false)!!, old.readBytes()))
        assertEquals(1_000_000L, old.lastModified())
        val sealed = f.readBytes()
        assertEquals("ann", signedIn())
        assertArrayEquals("only once", sealed, f.readBytes())
    }

    /** A sealed file with a damaged beginning isn't a readable one. */
    @Test
    fun aDamagedFileIsNotSealedAgain() {
        for (name in listOf("feed.json", "account.json")) {
            SealedJson(dir, name, keys()).write("""{"kind":"oauth","refresh_token":"ann"}""")
            val f = File(dir, name)
            damage(f)
            val bytes = f.readBytes()
            SealedJson(dir, name, keys(), fits = if (name == "feed.json") ({ true }) else AccountStore::fits).read()
            assertArrayEquals(bytes, f.readBytes())
        }
    }

    /** Without signing in again: gone, with its key or without. And a new sign-in takes it away too. */
    @Test
    fun anEarlierSignInCanBeDeleted() {
        fun account() = AccountStore(SealedJson(dir, "account.json", keys(), copies = File(dir, "safe"), fits = AccountStore::fits), scope)
        val f = File(dir, "account.json")
        for (name in listOf("account.json.unreadable", "account.json")) {
            for (how in listOf("delete", "sign in")) {
                hw.dead.clear()
                SealedJson(dir, "account.json", keys()).write("""{"kind":"oauth","refresh_token":"ann"}""")
                if (name != f.name) assertTrue(f.renameTo(File(dir, name)))
                hw.allDead()
                val a = account()
                until("offered") { a.earlier.value }
                assertEquals(name == f.name, a.unreadable.value)
                if (how == "delete") {
                    assertTrue(runBlocking { a.deleteEarlier() })
                    assertFalse(a.earlier.value || a.unreadable.value)
                    assertTrue(dir.walk().none { it.name.startsWith("account.json") })
                } else {
                    a.set(Account(kind = "oauth", refreshToken = "ben"))
                    until("only ben") { "ben" in onDisk("account.json").orEmpty() && dir.listFiles()!!.count { it.name.startsWith("account.json") } == 1 && File(dir, "safe/account.json.copy").exists() }
                    account().run { until("read") { account.value != null || earlier.value }; assertEquals("ben", account.value?.refreshToken) }
                    assertTrue(runBlocking { a.signOut() })
                }
            }
        }
    }

    /** Something of it can't be deleted: still signed in, now and at the next start. */
    @Test
    fun aSignOutThatLeavesSomethingIsNone() {
        fun store() = AccountStore(SealedJson(dir, "account.json", keys(), copies = File(dir, "safe"), fits = AccountStore::fits), scope)
        val copy = File(dir, "safe/account.json.copy")
        val a = store()
        a.set(account("A" to "1"))
        until("saved") { copy.exists() }
        assertTrue(copy.parentFile!!.setWritable(false))
        try {
            assertFalse("the test itself: nothing can be deleted here", copy.delete())
            assertFalse(kotlinx.coroutines.runBlocking { a.signOut() })
            assertEquals("cookies", a.account.value?.kind)
        } finally {
            copy.parentFile!!.setWritable(true)
        }
        until("written again") { File(dir, "account.json").exists() }
        val b = store()
        until("still signed in") { b.account.value?.kind == "cookies" }
        // An earlier one that was set aside goes along; if it can't, you're signed out all the same.
        val aside = File(dir, "account.json.unreadable-1/x").apply { parentFile!!.mkdirs(); writeText("in the way") }
        assertTrue(kotlinx.coroutines.runBlocking { b.signOut() })
        assertTrue(b.asideLeft)
        aside.parentFile!!.deleteRecursively()
        assertFalse(b.asideLeft)
        b.update { it.copy(accessToken = "renewed in a late answer") }
        Thread.sleep(50)
        assertFalse(copy.exists() || File(dir, "account.json").exists())
    }

    private fun AccountStoreText(dir: File, keys: DataKeyStore): String = SealedJson(dir, "account.json", keys).read().text.orEmpty()

    private fun library(name: String) = LibraryRepository(SealedJson(dir, name, keys(), copies = File(dir, "copies").apply { mkdirs() }, fits = LibraryRepository::fits), scope).also { l -> until("read") { l.loaded.value } }

    @Test
    fun noExportWithoutWhatCannotBeOpened() = kotlinx.coroutines.runBlocking {
        val one = Subscription(id = "UC1", name = "Made up")
        assertTrue(library("library.json").change { it.copy(subscriptions = listOf(one)) })
        assertTrue("UC1" in library("library.json").exportText()!!)
        hw.allDead()
        val shut = library("library.json")
        assertTrue(shut.unreadable.value)
        assertNull(shut.exportText())
        // Something new is saved, the old library is set aside: the next export says that it isn't whole.
        assertTrue(shut.change { it.copy(subscriptions = listOf(Subscription(id = "UC2", name = "Later"))) })
        val later = library("library.json")
        assertTrue("UC2" in later.exportText()!!)
        assertTrue(later.partly)
    }

    @Test
    fun aRestoreThatCannotBeSavedChangesNothing() = kotlinx.coroutines.runBlocking {
        val l = library("library.json")
        assertTrue(l.change { it.copy(subscriptions = listOf(Subscription(id = "UC1", name = "Made up"))) })
        hw.busy = true
        assertFalse(LibraryRepository(SealedJson(dir, "library.json", keys(), copies = File(dir, "copies"), fits = LibraryRepository::fits), scope).also { n -> until("read") { n.loaded.value } }.change { Library() })
        hw.busy = false
        assertEquals(listOf("UC1"), library("library.json").library.value.subscriptions.map { it.id })
        // Nothing can be written in its place, as on a full phone.
        dir.listFiles()!!.filter { it.name.startsWith("library.json") }.forEach { File(dir, it.name + ".tmp").apply { mkdir(); resolve("x").writeText("x") } }
        assertFalse(l.change { Library() })
        assertEquals(listOf("UC1"), l.library.value.subscriptions.map { it.id })
    }
}
