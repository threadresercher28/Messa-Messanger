package com.example.data.network

import android.util.Base64
import com.example.crypto.SecretCrypto
import com.example.data.local.AppSettings
import com.example.data.local.ChatEntity
import com.example.data.local.MessageEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class IncomingNetMessage(
    val gid: String,
    val from: String,
    val to: String,
    val fromBio: String,
    val text: String,
    val group: String?,
    val members: List<String>,
    val admins: List<String>,
    val owner: String,
    val description: String,
    val quote: String,
    val quoteAuthor: String,
    val forwardedFrom: String,
    val fileName: String?,
    val fileDataBase64: String?,
    val isSecret: Boolean,
    val dhPub: String?,
    val e2eText: String?,
    val e2eFile: String?,
    val controlTtl: Int?
)

data class ApiJsonResponse(
    val code: Int,
    val data: JSONObject?
)

data class UpdatesResponse(
    val messages: List<IncomingNetMessage> = emptyList(),
    val callSignals: List<JSONObject> = emptyList(),
    val callAudio: List<Pair<String, String>> = emptyList(),
    val unauthorized: Boolean = false
)

class MessengerNetworkClient {

    companion object {
        const val MAX_NET_FILE_BYTES = 5 * 1024 * 1024L
        const val VERIFY_URL_TEMPLATE = "https://slander127.x122.mx/mesa/check-verf.php?nick="
        const val VERIFICATION_CACHE_TTL_MS = 30_000L
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        fun parseVerificationJson(body: String): Boolean {
            return try {
                val obj = JSONObject(body.trim())
                val raw = obj.opt("verification")
                raw == true || raw?.toString()?.trim()?.equals("true", ignoreCase = true) == true
            } catch (_: Exception) {
                false
            }
        }

        fun parseIncomingJson(obj: JSONObject): IncomingNetMessage {
            val membersArr = obj.optJSONArray("members")
            val members = if (membersArr != null) {
                List(membersArr.length()) { idx -> membersArr.optString(idx) }.filter { it.isNotBlank() }
            } else emptyList()

            val adminsArr = obj.optJSONArray("admins")
            val admins = if (adminsArr != null) {
                List(adminsArr.length()) { idx -> adminsArr.optString(idx) }.filter { it.isNotBlank() }
            } else emptyList()

            val hasControlTtl = obj.has("control_ttl") && !obj.isNull("control_ttl")
            return IncomingNetMessage(
                gid = obj.optString("mid", ""),
                from = obj.optString("from", "?").trim().removePrefix("@").ifBlank { "?" },
                to = obj.optString("to", "").trim().removePrefix("@"),
                fromBio = obj.optString("from_bio", ""),
                text = obj.optString("text", ""),
                group = obj.optString("group", "").takeIf { it.isNotBlank() && it != "null" },
                members = members,
                admins = admins,
                owner = obj.optString("owner", ""),
                description = obj.optString("description", ""),
                quote = obj.optString("quote", ""),
                quoteAuthor = obj.optString("quote_author", ""),
                forwardedFrom = obj.optString("forwarded_from", ""),
                fileName = obj.optString("file_name", "").takeIf { it.isNotBlank() && it != "null" },
                fileDataBase64 = obj.optString("file_data", "").takeIf { it.isNotBlank() && it != "null" },
                isSecret = obj.optBoolean("secret", false),
                dhPub = obj.optString("dh_pub", "").takeIf { it.isNotBlank() && it != "null" },
                e2eText = obj.optString("e2e_text", "").takeIf { it.isNotBlank() && it != "null" },
                e2eFile = obj.optString("e2e_file", "").takeIf { it.isNotBlank() && it != "null" },
                controlTtl = if (hasControlTtl) obj.optInt("control_ttl", 0) else null
            )
        }
    }

    private data class VerificationCacheEntry(
        val verified: Boolean,
        val checkedAtMs: Long
    )

    private val verificationCache = ConcurrentHashMap<String, VerificationCacheEntry>()

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    fun buildServerUrl(serverAddr: String, path: String): String {
        val raw = serverAddr.trim().trimEnd('/')
        val normalizedPath = if (path.startsWith("/")) path else "/$path"
        val source = raw.ifEmpty { AppSettings.DEFAULT_SERVER }
        val hadScheme = source.contains("://")
        val withScheme = if (hadScheme) source else "http://$source"
        return try {
            val uri = URI(withScheme)
            val scheme = uri.scheme ?: "http"
            val host = uri.host ?: "localhost"
            val port = uri.port
            val basePath = uri.rawPath?.trimEnd('/').orEmpty()
            val portSuffix = when {
                port != -1 -> ":$port"
                !hadScheme && basePath.isEmpty() -> ":8765"
                else -> ""
            }
            "$scheme://$host$portSuffix$basePath$normalizedPath"
        } catch (_: Exception) {
            "${AppSettings.DEFAULT_SERVER.trimEnd('/')}$normalizedPath"
        }
    }

    suspend fun postApi(serverAddr: String, path: String, jsonBody: String): ApiJsonResponse =
        withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder()
                    .url(buildServerUrl(serverAddr, path))
                    .post(jsonBody.toRequestBody(JSON_MEDIA))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    val parsed = try {
                        if (raw.isNotBlank()) JSONObject(raw) else JSONObject()
                    } catch (_: Exception) {
                        null
                    }
                    ApiJsonResponse(resp.code, parsed)
                }
            } catch (_: Exception) {
                ApiJsonResponse(0, null)
            }
        }

    suspend fun registerAccount(serverAddr: String, nick: String, password: String): ApiJsonResponse {
        val body = JSONObject().apply {
            put("nick", nick)
            put("password", password)
        }.toString()
        val res = postApi(serverAddr, "/register", body)
        return if (res.code == 409) {
            postApi(serverAddr, "/login", body)
        } else {
            res
        }
    }

    suspend fun loginAccount(serverAddr: String, nick: String, password: String): ApiJsonResponse {
        val body = JSONObject().apply {
            put("nick", nick)
            put("password", password)
        }.toString()
        val res = postApi(serverAddr, "/login", body)
        val err = res.data?.optString("error", "").orEmpty()
        return if (res.code == 404 && err == "unknown user") {
            postApi(serverAddr, "/register", body)
        } else {
            res
        }
    }

    suspend fun checkVerification(
        nick: String,
        forceRefresh: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean? = checkVerificationWithCache(
        nick = nick,
        forceRefresh = forceRefresh,
        nowMs = nowMs
    ) { clean ->
        fetchVerificationFromServer(clean)
    }

    internal suspend fun checkVerificationWithCache(
        nick: String,
        forceRefresh: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
        fetcher: suspend (String) -> Boolean?
    ): Boolean? {
        val clean = nick.trim().removePrefix("@").lowercase()
        if (clean.isEmpty()) return false
        val cached = verificationCache[clean]
        if (!forceRefresh && cached != null && (nowMs - cached.checkedAtMs) < VERIFICATION_CACHE_TTL_MS) {
            return cached.verified
        }
        val fresh = fetcher(clean)
        if (fresh != null) {
            verificationCache[clean] = VerificationCacheEntry(verified = fresh, checkedAtMs = nowMs)
            return fresh
        }
        return cached?.verified
    }

    private suspend fun fetchVerificationFromServer(cleanNick: String): Boolean? = withContext(Dispatchers.IO) {
        try {
            val url = VERIFY_URL_TEMPLATE + URLEncoder.encode(cleanNick, "UTF-8")
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "MesaClient/1.0")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext false
                val body = resp.body?.string().orEmpty()
                parseVerificationJson(body)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun buildDeliveryJson(
        settings: AppSettings,
        chat: ChatEntity,
        msg: MessageEntity,
        target: String,
        maxFileBytes: Long,
        secretKeyBytes: ByteArray?,
        controlTtl: Int? = null
    ): String {
        val isSecret = chat.kind == "secret"
        val text = msg.text
        val obj = JSONObject().apply {
            put("from", settings.networkId)
            put("to", target)
            put("from_display", settings.displayName)
            put("from_bio", if (settings.privProfile != "nobody") settings.userBio else "")
            put("mid", msg.gid)
            put("quote", msg.quote)
            put("quote_author", msg.quoteAuthor)
            put("forwarded_from", msg.forwardedFrom)
            put("ts", msg.time)
        }

        if (isSecret && secretKeyBytes != null) {
            obj.put("secret", true)
            obj.put("dh_pub", chat.dhPub)
            obj.put("ttl", chat.ttl)
            if (controlTtl != null) {
                obj.put("control_ttl", controlTtl)
                obj.put("text", "")
            } else {
                obj.put("e2e_text", if (text.isNotEmpty()) SecretCrypto.e2eEncrypt(secretKeyBytes, text) else "")
                obj.put("text", "")
            }
        } else {
            obj.put("text", text)
        }

        val fPath = msg.filePath
        val fName = msg.fileName
        if (!fPath.isNullOrBlank() && !fName.isNullOrBlank()) {
            val file = File(fPath)
            if (file.isFile && file.length() <= maxFileBytes) {
                val rawB64 = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                if (isSecret && secretKeyBytes != null) {
                    obj.put("e2e_file", SecretCrypto.e2eEncrypt(secretKeyBytes, rawB64))
                } else {
                    obj.put("file_data", rawB64)
                }
                obj.put("file_name", fName)
            } else {
                val lim = if (maxFileBytes < 1024 * 1024) {
                    "${maxFileBytes / 1024} КБ"
                } else {
                    "${maxFileBytes / (1024 * 1024)} МБ"
                }
                val note = "📎 $fName (файл больше $lim)"
                val combined = (if (text.isNotBlank()) "$text\n" else "") + note
                if (isSecret && secretKeyBytes != null) {
                    obj.put("e2e_text", SecretCrypto.e2eEncrypt(secretKeyBytes, combined))
                } else {
                    obj.put("text", combined)
                }
            }
        }

        if (chat.kind == "group") {
            val others = chat.memberList().filter { it != settings.networkId }
            obj.put("group", chat.name)
            obj.put("members", JSONArray(others + settings.networkId))
            obj.put("admins", JSONArray(chat.adminList()))
            obj.put("owner", chat.owner.ifBlank { settings.networkId })
            obj.put("description", chat.description)
        }
        return obj.toString()
    }

    suspend fun postJson(serverAddr: String, jsonBody: String, token: String = ""): Boolean =
        postAuthorizedJson(serverAddr, "/send", jsonBody, token, timeoutSeconds = 6L)

    suspend fun postAuthorizedJson(
        serverAddr: String,
        path: String,
        jsonBody: String,
        token: String,
        timeoutSeconds: Long = 6L
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val builder = Request.Builder()
                .url(buildServerUrl(serverAddr, path))
                .post(jsonBody.toRequestBody(JSON_MEDIA))
            if (token.isNotBlank()) {
                builder.header("Authorization", "Bearer $token")
            }
            val callClient = if (timeoutSeconds != 10L) {
                client.newBuilder().callTimeout(timeoutSeconds, TimeUnit.SECONDS).build()
            } else {
                client
            }
            callClient.newCall(builder.build()).execute().use { resp -> resp.isSuccessful }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun fetchUpdates(
        serverAddr: String,
        networkId: String,
        token: String = ""
    ): UpdatesResponse? = withContext(Dispatchers.IO) {
        try {
            val encodedTo = URLEncoder.encode(networkId, "UTF-8")
            val url = buildServerUrl(serverAddr, "/updates?to=$encodedTo")
            val builder = Request.Builder().url(url).get()
            if (token.isNotBlank()) {
                builder.header("Authorization", "Bearer $token")
            }
            client.newCall(builder.build()).execute().use { resp ->
                if (resp.code == 401 && token.isNotBlank()) {
                    return@withContext UpdatesResponse(unauthorized = true)
                }
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@withContext UpdatesResponse()
                val root = JSONObject(body)

                val signalsArr = root.optJSONArray("call_signals")
                val signals = if (signalsArr != null) {
                    buildList {
                        for (i in 0 until signalsArr.length()) {
                            signalsArr.optJSONObject(i)?.let(::add)
                        }
                    }
                } else emptyList()

                val audioArr = root.optJSONArray("call_audio")
                val audio = if (audioArr != null) {
                    buildList {
                        for (i in 0 until audioArr.length()) {
                            val obj = audioArr.optJSONObject(i) ?: continue
                            val from = obj.optString("from", "")
                            val pcm = obj.optString("pcm", "")
                            if (pcm.isNotBlank()) add(from to pcm)
                        }
                    }
                } else emptyList()

                val arr = root.optJSONArray("messages")
                val messages = if (arr != null) {
                    buildList {
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            add(parseIncomingJson(obj))
                        }
                    }
                } else emptyList()

                UpdatesResponse(
                    messages = messages,
                    callSignals = signals,
                    callAudio = audio,
                    unauthorized = false
                )
            }
        } catch (_: Exception) {
            null
        }
    }
}
