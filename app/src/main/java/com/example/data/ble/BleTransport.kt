package com.example.data.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid
import com.example.crypto.SecretCrypto
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.Deflater
import java.util.zip.Inflater

data class BlePeer(
    val address: String,
    val hashHex: String,
    val shortName: String,
    val rssi: Int,
    val lastSeenMs: Long,
    val infoReadMs: Long
)

@SuppressLint("MissingPermission")
class BleTransport(private val context: Context) {

    companion object {
        val SERVICE_UUID: UUID = UUID.fromString("6b1f0001-5d3c-4c8e-9a51-7a2f6c1d9e01")
        val INFO_UUID: UUID = UUID.fromString("6b1f0002-5d3c-4c8e-9a51-7a2f6c1d9e01")
        val RX_UUID: UUID = UUID.fromString("6b1f0003-5d3c-4c8e-9a51-7a2f6c1d9e01")
        const val ADV_NAME = "PGram"
        const val HEADER_SIZE = 8 // >IHH
        const val PEER_TTL_MS = 45_000L
        const val INFO_TTL_MS = 120_000L
        const val MAX_MSG_BYTES = 2 * 1024 * 1024
        const val MAX_BLE_FILE_BYTES = 256 * 1024L

        fun nameHashBytes(name: String): ByteArray {
            val clean = name.trim().removePrefix("@").toByteArray(Charsets.UTF_8)
            return SecretCrypto.sha256(clean).copyOfRange(0, 8)
        }

        fun nameHashHex(name: String): String =
            nameHashBytes(name).joinToString("") { "%02x".format(it) }

        fun buildInfoBytes(name: String): ByteArray {
            val clean = name.trim().removePrefix("@")
            var bytes = clean.toByteArray(Charsets.UTF_8)
            if (bytes.size > 12) {
                var end = clean.length
                while (end > 0 && clean.substring(0, end).toByteArray(Charsets.UTF_8).size > 12) {
                    end--
                }
                bytes = clean.substring(0, end).toByteArray(Charsets.UTF_8)
            }
            return nameHashBytes(name) + bytes
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bleLock = Mutex()
    private val random = SecureRandom()

    private var myNetworkId = "Я"
    private var myInfoBytes = buildInfoBytes("Я")
    private var myHashBytes = nameHashBytes("Я")

    private var gattServer: BluetoothGattServer? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var scanner: BluetoothLeScanner? = null
    private var advertiseCallback: AdvertiseCallback? = null
    private var scanCallback: ScanCallback? = null
    private var loopJob: Job? = null

    private val devices = ConcurrentHashMap<String, BluetoothDevice>()
    private val peersMap = ConcurrentHashMap<String, BlePeer>()

    private data class Assembly(
        val total: Int,
        val parts: MutableMap<Int, ByteArray> = HashMap(),
        var size: Int = 0,
        var tsMs: Long = System.currentTimeMillis()
    )

    private val assemblies = ConcurrentHashMap<Int, Assembly>()

    private val _peers = MutableStateFlow<List<BlePeer>>(emptyList())
    val peers: StateFlow<List<BlePeer>> = _peers.asStateFlow()

    private val _incomingMessages = MutableSharedFlow<String>(extraBufferCapacity = 32)
    val incomingMessages = _incomingMessages.asSharedFlow()

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val errors = _errors.asSharedFlow()

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    fun setUserName(name: String) {
        myNetworkId = name
        myInfoBytes = buildInfoBytes(name)
        myHashBytes = nameHashBytes(name)
    }

    fun start(userName: String): Boolean {
        setUserName(userName)
        if (loopJob?.isActive == true) return true

        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = manager?.adapter
        if (adapter == null || !adapter.isEnabled) {
            _errors.tryEmit("Bluetooth выключен или не поддерживается на этом устройстве.")
            return false
        }

        _running.value = true
        startGattServer(manager)
        startAdvertising(adapter)

        loopJob = scope.launch {
            while (isActive) {
                try {
                    runScanCycle(adapter)
                } catch (_: SecurityException) {
                    _errors.tryEmit("Нет разрешений Bluetooth для сканирования.")
                    break
                } catch (_: Exception) {
                }
                delay(2000L)
            }
        }
        return true
    }

    fun stop() {
        _running.value = false
        loopJob?.cancel()
        loopJob = null
        try {
            scanCallback?.let { scanner?.stopScan(it) }
        } catch (_: Exception) {
        }
        scanCallback = null
        try {
            advertiseCallback?.let { advertiser?.stopAdvertising(it) }
        } catch (_: Exception) {
        }
        advertiseCallback = null
        try {
            gattServer?.close()
        } catch (_: Exception) {
        }
        gattServer = null
        peersMap.clear()
        devices.clear()
        assemblies.clear()
        _peers.value = emptyList()
    }

    fun findAddressFor(name: String): String? {
        if (!_running.value) return null
        val targetHash = nameHashHex(name)
        val now = System.currentTimeMillis()
        return peersMap.values
            .filter { it.hashHex == targetHash && now - it.lastSeenMs < PEER_TTL_MS }
            .maxByOrNull { it.rssi }
            ?.address
    }

    suspend fun sendJson(address: String, jsonText: String): Boolean {
        val dev = devices[address] ?: return false
        val compressed = zlibCompress(jsonText.toByteArray(Charsets.UTF_8))
        if (compressed.size > MAX_MSG_BYTES) return false

        for (attempt in 0..1) {
            val ok = bleLock.withLock {
                writePacketChunks(dev, compressed)
            }
            if (ok) return true
            delay(1000L * (attempt + 1))
        }
        return false
    }

    private fun startGattServer(manager: BluetoothManager) {
        try {
            val server = manager.openGattServer(context, object : BluetoothGattServerCallback() {
                override fun onCharacteristicReadRequest(
                    device: BluetoothDevice,
                    requestId: Int,
                    offset: Int,
                    characteristic: BluetoothGattCharacteristic
                ) {
                    if (characteristic.uuid == INFO_UUID) {
                        val slice = if (offset >= myInfoBytes.size) ByteArray(0)
                        else myInfoBytes.copyOfRange(offset, myInfoBytes.size)
                        gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, slice)
                    } else {
                        gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_FAILURE, offset, null)
                    }
                }

                override fun onCharacteristicWriteRequest(
                    device: BluetoothDevice,
                    requestId: Int,
                    characteristic: BluetoothGattCharacteristic,
                    preparedWrite: Boolean,
                    responseNeeded: Boolean,
                    offset: Int,
                    value: ByteArray?
                ) {
                    if (characteristic.uuid == RX_UUID && value != null) {
                        handleIncomingChunk(value)
                        if (responseNeeded) {
                            gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
                        }
                    } else if (responseNeeded) {
                        gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_FAILURE, offset, null)
                    }
                }
            }) ?: return

            val service = BluetoothGattService(SERVICE_UUID, BluetoothGattService.SERVICE_TYPE_PRIMARY)
            val infoChar = BluetoothGattCharacteristic(
                INFO_UUID,
                BluetoothGattCharacteristic.PROPERTY_READ,
                BluetoothGattCharacteristic.PERMISSION_READ
            )
            val rxChar = BluetoothGattCharacteristic(
                RX_UUID,
                BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
                BluetoothGattCharacteristic.PERMISSION_WRITE
            )
            service.addCharacteristic(infoChar)
            service.addCharacteristic(rxChar)
            server.addService(service)
            gattServer = server
        } catch (_: Exception) {
            _errors.tryEmit("Не удалось запустить GATT-сервер Bluetooth.")
        }
    }

    private fun startAdvertising(adapter: BluetoothAdapter) {
        val adv = adapter.bluetoothLeAdvertiser ?: return
        advertiser = adv
        try {
            val settings = AdvertiseSettings.Builder()
                .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED)
                .setConnectable(true)
                .setTimeout(0)
                .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
                .build()
            val data = AdvertiseData.Builder()
                .setIncludeDeviceName(false)
                .addServiceUuid(ParcelUuid(SERVICE_UUID))
                .build()
            val cb = object : AdvertiseCallback() {}
            advertiseCallback = cb
            adv.startAdvertising(settings, data, cb)
        } catch (_: Exception) {
        }
    }

    private suspend fun runScanCycle(adapter: BluetoothAdapter) {
        val leScanner = adapter.bluetoothLeScanner ?: return
        scanner = leScanner
        val discovered = ConcurrentHashMap<String, Pair<BluetoothDevice, Int>>()

        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val dev = result.device ?: return
                discovered[dev.address] = dev to result.rssi
            }
        }
        scanCallback = cb

        val filter = ScanFilter.Builder()
            .setServiceUuid(ParcelUuid(SERVICE_UUID))
            .build()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_BALANCED)
            .build()

        bleLock.withLock {
            leScanner.startScan(listOf(filter), settings, cb)
            delay(4000L)
            try {
                leScanner.stopScan(cb)
            } catch (_: Exception) {
            }
        }

        val now = System.currentTimeMillis()
        for ((addr, pair) in discovered) {
            val (dev, rssi) = pair
            devices[addr] = dev
            val existing = peersMap[addr]
            if (existing != null && now - existing.infoReadMs < INFO_TTL_MS) {
                peersMap[addr] = existing.copy(lastSeenMs = now, rssi = rssi)
                continue
            }
            val info = bleLock.withLock { readInfoCharacteristic(dev) }
            if (info == null || info.size < 8) {
                if (existing != null) {
                    peersMap[addr] = existing.copy(lastSeenMs = now, rssi = rssi)
                }
                continue
            }
            val peerHash = info.copyOfRange(0, 8)
            if (peerHash.contentEquals(myHashBytes)) continue
            val shortName = String(info.copyOfRange(8, info.size), Charsets.UTF_8)
            val hashHex = peerHash.joinToString("") { "%02x".format(it) }
            peersMap[addr] = BlePeer(
                address = addr,
                hashHex = hashHex,
                shortName = shortName,
                rssi = rssi,
                lastSeenMs = now,
                infoReadMs = now
            )
        }

        val staleCutoff = PEER_TTL_MS * 4
        peersMap.entries.removeIf { now - it.value.lastSeenMs > staleCutoff }
        _peers.value = peersMap.values.toList()
    }

    private suspend fun readInfoCharacteristic(device: BluetoothDevice): ByteArray? {
        val result = CompletableDeferred<ByteArray?>()
        var gattRef: BluetoothGatt? = null
        val cb = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    gatt.discoverServices()
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    if (!result.isCompleted) result.complete(null)
                    gatt.close()
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                val ch = gatt.getService(SERVICE_UUID)?.getCharacteristic(INFO_UUID)
                if (ch == null) {
                    result.complete(null)
                    gatt.disconnect()
                    return
                }
                @Suppress("DEPRECATION")
                if (!gatt.readCharacteristic(ch)) {
                    result.complete(null)
                    gatt.disconnect()
                }
            }

            @Deprecated("Deprecated in API 33")
            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                @Suppress("DEPRECATION")
                val value = if (status == BluetoothGatt.GATT_SUCCESS) characteristic.value else null
                result.complete(value)
                gatt.disconnect()
            }

            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
                status: Int
            ) {
                result.complete(if (status == BluetoothGatt.GATT_SUCCESS) value else null)
                gatt.disconnect()
            }
        }
        gattRef = device.connectGatt(context, false, cb, BluetoothDevice.TRANSPORT_LE)
        val res = withTimeoutOrNull(10_000L) { result.await() }
        if (res == null) {
            try {
                gattRef?.disconnect()
                gattRef?.close()
            } catch (_: Exception) {
            }
        }
        return res
    }

    private suspend fun writePacketChunks(device: BluetoothDevice, data: ByteArray): Boolean {
        val ready = CompletableDeferred<Pair<BluetoothGatt, Int>?>()
        var writeDeferred = CompletableDeferred<Boolean>()
        var gattRef: BluetoothGatt? = null

        val cb = object : BluetoothGattCallback() {
            var negotiatedMtu = 23

            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    gatt.requestMtu(247)
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    if (!ready.isCompleted) ready.complete(null)
                    if (!writeDeferred.isCompleted) writeDeferred.complete(false)
                    gatt.close()
                }
            }

            override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
                if (status == BluetoothGatt.GATT_SUCCESS && mtu > 23) {
                    negotiatedMtu = mtu
                }
                gatt.discoverServices()
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                if (!ready.isCompleted) {
                    if (status == BluetoothGatt.GATT_SUCCESS) ready.complete(gatt to negotiatedMtu)
                    else ready.complete(null)
                }
            }

            override fun onCharacteristicWrite(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int
            ) {
                if (!writeDeferred.isCompleted) {
                    writeDeferred.complete(status == BluetoothGatt.GATT_SUCCESS)
                }
            }
        }

        gattRef = device.connectGatt(context, false, cb, BluetoothDevice.TRANSPORT_LE)
        val connected = withTimeoutOrNull(12_000L) { ready.await() } ?: run {
            try {
                gattRef?.disconnect()
                gattRef?.close()
            } catch (_: Exception) {
            }
            return false
        }

        val (gatt, mtu) = connected
        val rxChar = gatt.getService(SERVICE_UUID)?.getCharacteristic(RX_UUID) ?: run {
            gatt.disconnect()
            return false
        }

        val chunkPayloadSize = maxOf(12, minOf(240, mtu - 3) - HEADER_SIZE)
        val chunks = mutableListOf<ByteArray>()
        var offset = 0
        while (offset < data.size) {
            val end = minOf(data.size, offset + chunkPayloadSize)
            chunks.add(data.copyOfRange(offset, end))
            offset = end
        }
        if (chunks.isEmpty()) chunks.add(ByteArray(0))
        if (chunks.size > 0xFFFF) {
            gatt.disconnect()
            return false
        }

        val msgId = random.nextInt()
        for ((seq, chunk) in chunks.withIndex()) {
            val packet = ByteBuffer.allocate(HEADER_SIZE + chunk.size)
                .putInt(msgId)
                .putShort(seq.toShort())
                .putShort(chunks.size.toShort())
                .put(chunk)
                .array()
            writeDeferred = CompletableDeferred()
            @Suppress("DEPRECATION")
            rxChar.value = packet
            @Suppress("DEPRECATION")
            rxChar.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            @Suppress("DEPRECATION")
            val started = gatt.writeCharacteristic(rxChar)
            if (!started) {
                gatt.disconnect()
                return false
            }
            val ack = withTimeoutOrNull(5_000L) { writeDeferred.await() } ?: false
            if (!ack) {
                gatt.disconnect()
                return false
            }
        }
        gatt.disconnect()
        return true
    }

    private fun handleIncomingChunk(bytes: ByteArray) {
        if (bytes.size <= HEADER_SIZE) return
        val buf = ByteBuffer.wrap(bytes)
        val msgId = buf.int
        val seq = buf.short.toInt() and 0xFFFF
        val total = buf.short.toInt() and 0xFFFF
        if (total == 0 || seq >= total) return

        val payload = bytes.copyOfRange(HEADER_SIZE, bytes.size)
        val now = System.currentTimeMillis()
        assemblies.entries.removeIf { now - it.value.tsMs > 90_000L }

        val asm = assemblies[msgId] ?: run {
            if (assemblies.size > 32) return
            Assembly(total = total).also { assemblies[msgId] = it }
        }
        if (asm.total != total) return

        var assembledBytes: ByteArray? = null
        synchronized(asm) {
            if (seq !in asm.parts) {
                asm.parts[seq] = payload
                asm.size += payload.size
            }
            asm.tsMs = now
            if (asm.size > MAX_MSG_BYTES) {
                assemblies.remove(msgId)
                return
            }
            if (asm.parts.size == total) {
                val out = ByteArrayOutputStream()
                for (i in 0 until total) {
                    val part = asm.parts[i] ?: return
                    out.write(part)
                }
                assembledBytes = out.toByteArray()
                assemblies.remove(msgId)
            }
        }

        val done = assembledBytes ?: return
        try {
            val text = String(zlibDecompress(done), Charsets.UTF_8)
            _incomingMessages.tryEmit(text)
        } catch (_: Exception) {
        }
    }

    private fun zlibCompress(input: ByteArray): ByteArray {
        val deflater = Deflater(6)
        deflater.setInput(input)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!deflater.finished()) {
            val n = deflater.deflate(buf)
            out.write(buf, 0, n)
        }
        deflater.end()
        return out.toByteArray()
    }

    private fun zlibDecompress(input: ByteArray): ByteArray {
        val inflater = Inflater()
        inflater.setInput(input)
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!inflater.finished()) {
            val n = inflater.inflate(buf)
            if (n == 0 && inflater.needsInput()) break
            out.write(buf, 0, n)
        }
        inflater.end()
        return out.toByteArray()
    }
}
