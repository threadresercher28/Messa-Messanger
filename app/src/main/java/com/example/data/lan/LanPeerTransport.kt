package com.example.data.lan

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

data class LanPeer(
    val nick: String,
    val ip: String,
    val port: Int,
    val seenAtMs: Long
)

data class LanIncomingPacket(
    val packet: JSONObject,
    val ip: String
)

class LanPeerTransport(
    private val context: Context,
    private val udpPort: Int = LAN_UDP_PORT,
    private val tcpPort: Int = LAN_TCP_PORT
) {
    companion object {
        const val LAN_UDP_PORT = 38765
        const val LAN_TCP_PORT = 38766
        const val PEER_TTL_MS = 15_000L
    }

    private val runningFlag = AtomicBoolean(false)
    @Volatile
    private var myNick: String = ""
    @Volatile
    private var tcpServerSocket: ServerSocket? = null
    @Volatile
    private var udpRxSocket: DatagramSocket? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    private val peersMap = ConcurrentHashMap<String, LanPeer>()
    private val _peers = MutableStateFlow<List<LanPeer>>(emptyList())
    val peers: StateFlow<List<LanPeer>> = _peers.asStateFlow()

    private val _incomingPackets = MutableSharedFlow<LanIncomingPacket>(extraBufferCapacity = 128)
    val incomingPackets: SharedFlow<LanIncomingPacket> = _incomingPackets.asSharedFlow()

    private val threads = mutableListOf<Thread>()

    fun setUserName(nick: String) {
        myNick = nick.trim().removePrefix("@")
    }

    fun start(nick: String) {
        setUserName(nick)
        if (!runningFlag.compareAndSet(false, true)) return

        try {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wifi?.createMulticastLock("messenger_lan_lock")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Exception) {
        }

        threads.clear()
        val tcpThread = Thread(::tcpServerLoop, "lan-tcp").apply { isDaemon = true; start() }
        val udpRxThread = Thread(::udpListenLoop, "lan-udp-rx").apply { isDaemon = true; start() }
        val udpTxThread = Thread(::udpAnnounceLoop, "lan-udp-tx").apply { isDaemon = true; start() }
        threads.addAll(listOf(tcpThread, udpRxThread, udpTxThread))
    }

    fun stop() {
        if (!runningFlag.compareAndSet(true, false)) return
        try {
            tcpServerSocket?.close()
        } catch (_: Exception) {
        }
        tcpServerSocket = null
        try {
            udpRxSocket?.close()
        } catch (_: Exception) {
        }
        udpRxSocket = null
        threads.clear()
        try {
            multicastLock?.takeIf { it.isHeld }?.release()
        } catch (_: Exception) {
        }
        multicastLock = null
    }

    fun peersSnapshot(): List<LanPeer> {
        val now = System.currentTimeMillis()
        val iter = peersMap.entries.iterator()
        while (iter.hasNext()) {
            val entry = iter.next()
            if (now - entry.value.seenAtMs >= PEER_TTL_MS) {
                iter.remove()
            }
        }
        return peersMap.values.sortedBy { it.nick.lowercase() }
    }

    fun getPeerEndpoint(nick: String): LanPeer? {
        val clean = nick.trim().removePrefix("@").lowercase()
        if (clean.isEmpty()) return null
        val snap = peersSnapshot()
        publishPeers(snap)
        return snap.find { it.nick.equals(clean, ignoreCase = true) }
    }

    private fun publishPeers(list: List<LanPeer>) {
        if (_peers.value != list) {
            _peers.value = list
        }
    }

    private fun tcpServerLoop() {
        val srv = try {
            ServerSocket().apply {
                reuseAddress = true
                soTimeout = 1000
                bind(InetSocketAddress("0.0.0.0", tcpPort))
            }
        } catch (_: Exception) {
            return
        }
        tcpServerSocket = srv

        while (runningFlag.get()) {
            val conn = try {
                srv.accept()
            } catch (_: SocketTimeoutException) {
                continue
            } catch (_: Exception) {
                break
            }
            Thread({ handleConnection(conn) }, "lan-tcp-conn").apply {
                isDaemon = true
                start()
            }
        }
        try {
            srv.close()
        } catch (_: Exception) {
        }
    }

    private fun handleConnection(conn: Socket) {
        val ip = conn.inetAddress?.hostAddress.orEmpty()
        try {
            conn.soTimeout = 5000
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16384)
            val stream = conn.getInputStream()
            while (true) {
                val read = stream.read(buf)
                if (read <= 0) break
                out.write(buf, 0, read)
            }
            val raw = out.toByteArray()
            if (raw.isNotEmpty()) {
                val pkt = JSONObject(String(raw, Charsets.UTF_8))
                val sender = pkt.optString("from", "").trim().removePrefix("@")
                if (sender.isNotBlank()) {
                    val peerPort = pkt.optInt("tcp_port", tcpPort).takeIf { it > 0 } ?: tcpPort
                    peersMap[sender.lowercase()] = LanPeer(
                        nick = sender,
                        ip = ip,
                        port = peerPort,
                        seenAtMs = System.currentTimeMillis()
                    )
                    publishPeers(peersSnapshot())
                    _incomingPackets.tryEmit(LanIncomingPacket(pkt, ip))
                }
            }
        } catch (_: Exception) {
        } finally {
            try {
                conn.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun udpListenLoop() {
        val sock = try {
            DatagramSocket(null).apply {
                reuseAddress = true
                broadcast = true
                soTimeout = 1000
                bind(InetSocketAddress("0.0.0.0", udpPort))
            }
        } catch (_: Exception) {
            return
        }
        udpRxSocket = sock
        val buf = ByteArray(2048)

        while (runningFlag.get()) {
            val dp = DatagramPacket(buf, buf.size)
            try {
                sock.receive(dp)
            } catch (_: SocketTimeoutException) {
                publishPeers(peersSnapshot())
                continue
            } catch (_: Exception) {
                break
            }
            try {
                val text = String(dp.data, dp.offset, dp.length, Charsets.UTF_8)
                val msg = JSONObject(text)
                if (msg.optString("type") == "lan_hello") {
                    val nick = msg.optString("nick", "").trim().removePrefix("@")
                    val self = myNick.trim().removePrefix("@")
                    if (nick.isNotBlank() && !nick.equals(self, ignoreCase = true)) {
                        val ip = dp.address?.hostAddress.orEmpty()
                        val peerPort = msg.optInt("tcp_port", tcpPort).takeIf { it > 0 } ?: tcpPort
                        peersMap[nick.lowercase()] = LanPeer(
                            nick = nick,
                            ip = ip,
                            port = peerPort,
                            seenAtMs = System.currentTimeMillis()
                        )
                        publishPeers(peersSnapshot())
                    }
                }
            } catch (_: Exception) {
            }
        }
        try {
            sock.close()
        } catch (_: Exception) {
        }
    }

    private fun udpAnnounceLoop() {
        val sock = try {
            DatagramSocket().apply { broadcast = true }
        } catch (_: Exception) {
            return
        }
        while (runningFlag.get()) {
            val self = myNick.trim().removePrefix("@")
            if (self.isNotBlank()) {
                val payload = JSONObject().apply {
                    put("type", "lan_hello")
                    put("nick", self)
                    put("tcp_port", tcpPort)
                }.toString().toByteArray(Charsets.UTF_8)

                val targets = collectBroadcastAddresses()
                for (addr in targets) {
                    try {
                        sock.send(DatagramPacket(payload, payload.size, addr, udpPort))
                    } catch (_: Exception) {
                    }
                }
            }
            try {
                Thread.sleep(4000L)
            } catch (_: InterruptedException) {
                break
            }
        }
        try {
            sock.close()
        } catch (_: Exception) {
        }
    }

    private fun collectBroadcastAddresses(): List<InetAddress> {
        val result = linkedSetOf<InetAddress>()
        try {
            result.add(InetAddress.getByName("255.255.255.255"))
            result.add(InetAddress.getByName("127.0.0.1"))
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces != null && interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback) continue
                for (ia in nif.interfaceAddresses) {
                    ia.broadcast?.let { result.add(it) }
                }
            }
        } catch (_: Exception) {
        }
        return result.toList()
    }

    suspend fun sendPacket(
        targetNick: String,
        packet: JSONObject,
        explicitIp: String? = null,
        explicitPort: Int? = null
    ): Boolean = withContext(Dispatchers.IO) {
        val ep = if (!explicitIp.isNullOrBlank()) {
            LanPeer(targetNick, explicitIp, explicitPort?.takeIf { it > 0 } ?: tcpPort, System.currentTimeMillis())
        } else {
            getPeerEndpoint(targetNick)
        } ?: return@withContext false

        val sock = Socket()
        try {
            sock.connect(InetSocketAddress(ep.ip, ep.port), 4000)
            sock.soTimeout = 4000
            val outPkt = JSONObject(packet.toString())
            if (!outPkt.has("tcp_port")) {
                outPkt.put("tcp_port", tcpPort)
            }
            val bytes = outPkt.toString().toByteArray(Charsets.UTF_8)
            sock.getOutputStream().use { stream ->
                stream.write(bytes)
                stream.flush()
            }
            true
        } catch (_: Exception) {
            false
        } finally {
            try {
                sock.close()
            } catch (_: Exception) {
            }
        }
    }
}
