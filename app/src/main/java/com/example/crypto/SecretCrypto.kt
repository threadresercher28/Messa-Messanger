package com.example.crypto

import android.util.Base64
import java.math.BigInteger
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object SecretCrypto {

    private val NICK_REGEX = Regex("^[a-zA-Z0-9_]{3,24}$")

    fun validateNick(nick: String?): Pair<Boolean, String> {
        val clean = (nick ?: "").trim().removePrefix("@")
        if (clean.isEmpty()) {
            return false to "Введите ник (@username)."
        }
        if (!NICK_REGEX.matches(clean)) {
            return false to "Ник должен содержать 3–24 символа: латинские буквы, цифры или _."
        }
        return true to clean
    }

    fun hashPassword(password: String, saltHex: String? = null): String {
        val salt = saltHex ?: ByteArray(16).also { random.nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val digestHex = pbkdf2Sha256Hex(password, salt)
        return "$salt$$digestHex"
    }

    fun verifyPassword(password: String, stored: String): Boolean {
        if (stored.isBlank() || "$" !in stored) {
            return password.isNotEmpty()
        }
        val parts = stored.split("$", limit = 2)
        if (parts.size != 2) return false
        val salt = parts[0]
        val expected = parts[1]
        val actual = pbkdf2Sha256Hex(password, salt)
        return MessageDigest.isEqual(
            actual.toByteArray(Charsets.US_ASCII),
            expected.toByteArray(Charsets.US_ASCII)
        )
    }

    private fun pbkdf2Sha256Hex(password: String, salt: String): String {
        val spec = PBEKeySpec(password.toCharArray(), salt.toByteArray(Charsets.UTF_8), 120_000, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val bytes = factory.generateSecret(spec).encoded
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private val DH_PRIME = BigInteger(
        "FFFFFFFFFFFFFFFFC90FDAA22168C234C4C6628B80DC1CD129024E088A67CC74" +
            "020BBEA63B139B22514A08798E3404DDEF9519B3CD3A431B302B0A6DF25F1437" +
            "4FE1356D6D51C245E485B576625E7EC6F44C42E9A637ED6B0BFF5CB6F406B7ED" +
            "EE386BFB5A899FA5AE9F24117C4B1FE649286651ECE45B3DC2007CB8A163BF05" +
            "98DA48361C55D39A69163FA8FD24CF5F83655D23DCA3AD961C62F356208552BB" +
            "9ED529077096966D670C354E4ABC9804F1746C08CA18217C32905E462E36CE3B" +
            "E39E772C180E86039B2783A2EC07A28FB5C55DF06F4C52C9DE2BCBF695581718" +
            "3995497CEA956AE515D2261898FA051015728E5A8AACAA68FFFFFFFFFFFFFFFF",
        16
    )
    private val DH_GEN = BigInteger.valueOf(2)
    private val random = SecureRandom()

    private val FINGERPRINT_POOL = listOf(
        "🔐", "🛡️", "🦊", "🐺", "🦅", "🐉", "⚡", "🔥",
        "❄️", "🌊", "🍀", "💎", "🚀", "🛰️", "🎯", "🧭"
    )

    fun dhGenerateKeypair(): Pair<String, String> {
        val max = DH_PRIME.subtract(BigInteger.valueOf(3))
        var priv: BigInteger
        do {
            priv = BigInteger(DH_PRIME.bitLength(), random)
        } while (priv >= max)
        priv = priv.add(BigInteger.TWO)
        val pub = DH_GEN.modPow(priv, DH_PRIME)
        return priv.toString(16) to pub.toString(16)
    }

    fun dhSharedSecret(privHex: String, peerPubHex: String): ByteArray {
        val priv = BigInteger(privHex, 16)
        val peerPub = BigInteger(peerPubHex, 16)
        val upper = DH_PRIME.subtract(BigInteger.ONE)
        require(peerPub > BigInteger.ONE && peerPub < upper) { "Invalid DH public key" }
        val shared = peerPub.modPow(priv, DH_PRIME)
        return sha256(shared.toString(10).toByteArray(Charsets.US_ASCII))
    }

    fun fallbackSecretKey(myNetworkId: String, peerName: String): ByteArray {
        val pair = listOf(myNetworkId, peerName).sorted().joinToString(":")
        return sha256("pgram-secret-fallback:$pair".toByteArray(Charsets.UTF_8))
    }

    fun keyFingerprintEmojis(keyBytes: ByteArray?): String {
        if (keyBytes == null || keyBytes.isEmpty()) return "🔑❓"
        val h = sha256(keyBytes)
        return (0 until 4).joinToString("") { i ->
            val unsigned = h[i].toInt() and 0xFF
            FINGERPRINT_POOL[unsigned % FINGERPRINT_POOL.size]
        }
    }

    fun e2eEncrypt(keyBytes: ByteArray, plaintext: String): String {
        val iv = ByteArray(16).also { random.nextBytes(it) }
        val raw = plaintext.toByteArray(Charsets.UTF_8)
        val out = ByteArray(raw.size)
        var counter = 0
        var offset = 0
        while (offset < raw.size) {
            val counterBytes = ByteBuffer.allocate(4).putInt(counter).array()
            val blockKey = hmacSha256(keyBytes, iv + counterBytes)
            val len = minOf(32, raw.size - offset)
            for (i in 0 until len) {
                out[offset + i] = (raw[offset + i].toInt() xor blockKey[i].toInt()).toByte()
            }
            offset += 32
            counter++
        }
        val mac = hmacSha256(keyBytes, iv + out).copyOfRange(0, 16)
        return Base64.encodeToString(iv + mac + out, Base64.NO_WRAP)
    }

    fun e2eDecrypt(keyBytes: ByteArray, b64Cipher: String): String {
        val blob = Base64.decode(b64Cipher, Base64.DEFAULT)
        require(blob.size >= 32) { "Ciphertext too short" }
        val iv = blob.copyOfRange(0, 16)
        val mac = blob.copyOfRange(16, 32)
        val ct = blob.copyOfRange(32, blob.size)
        val expectedMac = hmacSha256(keyBytes, iv + ct).copyOfRange(0, 16)
        require(MessageDigest.isEqual(mac, expectedMac)) { "MAC verification failed" }

        val out = ByteArray(ct.size)
        var counter = 0
        var offset = 0
        while (offset < ct.size) {
            val counterBytes = ByteBuffer.allocate(4).putInt(counter).array()
            val blockKey = hmacSha256(keyBytes, iv + counterBytes)
            val len = minOf(32, ct.size - offset)
            for (i in 0 until len) {
                out[offset + i] = (ct[offset + i].toInt() xor blockKey[i].toInt()).toByte()
            }
            offset += 32
            counter++
        }
        return String(out, Charsets.UTF_8)
    }

    fun sha256(data: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(data)

    private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }
}
