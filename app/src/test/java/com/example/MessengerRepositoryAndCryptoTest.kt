package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.crypto.SecretCrypto
import com.example.data.MessengerRepository
import com.example.data.ble.BleTransport
import com.example.data.lan.LanPeerTransport
import com.example.data.local.AppSettings
import com.example.data.local.MediaStorage
import com.example.data.local.MessengerDatabase
import com.example.data.network.MessengerNetworkClient
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MessengerRepositoryAndCryptoTest {

    private lateinit var context: Context
    private lateinit var db: MessengerDatabase
    private lateinit var repository: MessengerRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, MessengerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = MessengerRepository(
            db = db,
            dao = db.messengerDao(),
            network = MessengerNetworkClient(),
            bleTransport = BleTransport(context),
            lanTransport = LanPeerTransport(context),
            mediaStorage = MediaStorage(context)
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `multiple messages and chat metadata updates never overwrite or cascade delete messages`() = runBlocking {
        repository.initialize()
        val settings = AppSettings(firstName = "Иван", username = "ivan")
        val chat = repository.createOrFindChat("alice")

        val m1 = repository.sendTextMessage(MessengerRepository.SAVED_ID, "Первое сообщение", null, settings)
        repository.saveDraft(MessengerRepository.SAVED_ID, "черновик 1")
        repository.toggleChatPinned(MessengerRepository.SAVED_ID)
        val m2 = repository.sendTextMessage(MessengerRepository.SAVED_ID, "Второе сообщение", null, settings)
        repository.markChatOpened(MessengerRepository.SAVED_ID)
        val m3 = repository.sendTextMessage(MessengerRepository.SAVED_ID, "Третье сообщение", null, settings)

        assertNotNull(m1)
        assertNotNull(m2)
        assertNotNull(m3)

        val savedMsgs = db.messengerDao().getMessagesOnce(MessengerRepository.SAVED_ID)
        assertEquals(listOf("Первое сообщение", "Второе сообщение", "Третье сообщение"), savedMsgs.map { it.text })
        assertEquals(listOf(1, 2, 3), savedMsgs.map { it.id })

        // Verify peer chat also retains all incoming + outgoing messages across pin/mute/draft updates
        val incoming1 = JSONObject().apply {
            put("gid", "g_ble_1")
            put("from", "alice")
            put("to", "ivan")
            put("text", "Привет 1")
        }.toString()
        val incoming2 = JSONObject().apply {
            put("gid", "g_ble_2")
            put("from", "alice")
            put("to", "ivan")
            put("text", "Привет 2")
        }.toString()

        repository.ingestBleJson(incoming1, settings, chat.id)
        repository.saveDraft(chat.id, "недописано")
        repository.toggleChatMuted(chat.id)
        repository.toggleChatPinned(chat.id)
        repository.markChatOpened(chat.id)
        repository.ingestBleJson(incoming2, settings, chat.id)

        val chatMsgs = db.messengerDao().getMessagesOnce(chat.id)
        assertEquals(listOf("Привет 1", "Привет 2"), chatMsgs.map { it.text })
        assertEquals(listOf(1, 2), chatMsgs.map { it.id })
    }

    @Test
    fun `concurrent sends and incoming ingests produce distinct sequential ids`() = runBlocking {
        repository.initialize()
        val settings = AppSettings(firstName = "Иван", username = "ivan", bleMode = true)
        val chat = repository.createOrFindChat("bob")

        val jobs = (1..8).map { i ->
            async {
                if (i % 2 == 0) {
                    val json = JSONObject().apply {
                        put("gid", "concurrent_gid_$i")
                        put("from", "bob")
                        put("to", "ivan")
                        put("text", "Входящее $i")
                    }.toString()
                    repository.ingestBleJson(json, settings, chat.id)
                } else {
                    repository.sendTextMessage(chat.id, "Исходящее $i", null, settings)
                }
            }
        }
        jobs.awaitAll()

        val all = db.messengerDao().getMessagesOnce(chat.id)
        assertEquals(8, all.size)
        assertEquals((1..8).toList(), all.map { it.id })
        assertEquals(8, all.map { it.text }.toSet().size)
    }

    @Test
    fun `secret crypto dh exchange and e2e round trip succeed`() {
        val (alicePriv, alicePub) = SecretCrypto.dhGenerateKeypair()
        val (bobPriv, bobPub) = SecretCrypto.dhGenerateKeypair()

        val secretAlice = SecretCrypto.dhSharedSecret(alicePriv, bobPub)
        val secretBob = SecretCrypto.dhSharedSecret(bobPriv, alicePub)

        assertArrayEquals(secretAlice, secretBob)
        assertEquals(
            SecretCrypto.keyFingerprintEmojis(secretAlice),
            SecretCrypto.keyFingerprintEmojis(secretBob)
        )

        val plaintext = "Секретное сообщение 🔒 привет мир!"
        val cipherB64 = SecretCrypto.e2eEncrypt(secretAlice, plaintext)
        assertTrue(cipherB64.isNotBlank())
        val decrypted = SecretCrypto.e2eDecrypt(secretBob, cipherB64)
        assertEquals(plaintext, decrypted)
    }

    @Test
    fun `nick validation and pbkdf2 password hashing match protocol`() {
        val (ok1, clean1) = SecretCrypto.validateNick("@Valid_User_99")
        assertTrue(ok1)
        assertEquals("Valid_User_99", clean1)

        val (ok2, _) = SecretCrypto.validateNick("ab")
        assertFalse(ok2)

        val (ok3, _) = SecretCrypto.validateNick("кириллица")
        assertFalse(ok3)

        val hash = SecretCrypto.hashPassword("super_secret_42")
        assertTrue(hash.contains("$"))
        assertTrue(SecretCrypto.verifyPassword("super_secret_42", hash))
        assertFalse(SecretCrypto.verifyPassword("wrong_pass", hash))
    }

    @Test
    fun `verification parser and server url builder handle ports and formats`() {
        assertTrue(MessengerNetworkClient.parseVerificationJson("""{"verification":true}"""))
        assertTrue(MessengerNetworkClient.parseVerificationJson("""{"verification":"true"}"""))
        assertFalse(MessengerNetworkClient.parseVerificationJson("""{"verification":false}"""))
        assertFalse(MessengerNetworkClient.parseVerificationJson("not-json"))

        assertEquals("http://slander127.x10.mx/mesa/api", AppSettings.DEFAULT_SERVER)

        val net = MessengerNetworkClient()
        assertEquals(
            "http://slander127.x10.mx/mesa/api/login",
            net.buildServerUrl(AppSettings.DEFAULT_SERVER, "/login")
        )
        assertEquals(
            "http://slander127.x10.mx/mesa/api/updates?to=alice",
            net.buildServerUrl("http://slander127.x10.mx/mesa/api/", "/updates?to=alice")
        )
        assertEquals(
            "https://example.com/updates?to=alice",
            net.buildServerUrl("https://example.com", "/updates?to=alice")
        )
        assertEquals(
            "http://192.168.1.10:8765/send",
            net.buildServerUrl("192.168.1.10", "/send")
        )
    }

    @Test
    fun `channels public presets and lan peer updates keep messages intact`() = runBlocking {
        repository.initialize()
        val settings = AppSettings(firstName = "Иван", username = "ivan")

        repository.ensurePublicPresets()
        repository.ensurePublicPresets()
        val chats = db.messengerDao().getAllChatsOnce()
        assertTrue(chats.any { it.id == "pub_grp_general" && it.isPublic })
        assertTrue(chats.any { it.id == "pub_grp_dev" && it.isPublic })
        assertTrue(chats.any { it.id == "pub_ch_news" && it.kind == "channel" && it.isPublic })

        val ch = repository.createOrFindChannel("Анонсы", "ivan", isPublic = true)
        assertEquals("channel", ch.kind)
        val post = repository.sendTextMessage(ch.id, "Релиз Android-клиента", null, settings)
        assertNotNull(post)
        assertEquals("read", post?.status)

        val peerChat = repository.createOrFindChat("lan_friend")
        repository.sendTextMessage(peerChat.id, "Сообщение до LAN", null, settings)
        val updatedPeer = repository.createOrUpdateLanPeerChat("lan_friend", "192.168.0.55", 38766)
        assertEquals("192.168.0.55", updatedPeer.lanIp)
        assertEquals(38766, updatedPeer.lanPort)

        val msgsAfter = db.messengerDao().getMessagesOnce(peerChat.id)
        assertEquals(1, msgsAfter.size)
        assertEquals("Сообщение до LAN", msgsAfter.first().text)
    }

    @Test
    fun `verification cache holds result for 30 seconds and refreshes after ttl`() = runBlocking {
        val net = MessengerNetworkClient()
        var fetchCalls = 0
        var serverResult: Boolean? = true

        val t0 = 1_000_000L
        assertEquals(true, net.checkVerificationWithCache("Admin", nowMs = t0) {
            fetchCalls++
            serverResult
        })
        assertEquals(1, fetchCalls)

        // Within 30s window -> served from cache without calling fetcher
        assertEquals(true, net.checkVerificationWithCache("@admin", nowMs = t0 + 15_000L) {
            fetchCalls++
            serverResult
        })
        assertEquals(true, net.checkVerificationWithCache("admin", nowMs = t0 + 29_999L) {
            fetchCalls++
            serverResult
        })
        assertEquals(1, fetchCalls)

        // At 30s -> cache expires and fetcher is called once
        serverResult = false
        assertEquals(false, net.checkVerificationWithCache("admin", nowMs = t0 + 30_000L) {
            fetchCalls++
            serverResult
        })
        assertEquals(2, fetchCalls)

        // Force refresh bypasses cache for periodic 30s loop
        serverResult = true
        assertEquals(true, net.checkVerificationWithCache("admin", forceRefresh = true, nowMs = t0 + 31_000L) {
            fetchCalls++
            serverResult
        })
        assertEquals(3, fetchCalls)
    }
}


