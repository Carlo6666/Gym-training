package it.kore.training.health

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import it.kore.training.health.core.BleProfile
import it.kore.training.health.core.DataOriginRef
import it.kore.training.health.core.GattParsers
import it.kore.training.health.core.HealthDataNormalizer
import it.kore.training.health.core.HealthSample
import it.kore.training.health.core.MetricType
import it.kore.training.health.core.Provenance
import it.kore.training.health.core.SavedDevice
import it.kore.training.health.core.SourceKind
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.ZoneId
import java.util.UUID

/**
 * Bluetooth Low Energy for devices that expose STANDARD, documented GATT services:
 * Heart Rate (chest straps, arm bands, many watches in "broadcast HR" mode) and Pulse Oximeter.
 * Vendor-specific protocols and security mechanisms are never bypassed.
 *
 * Every Android call is guarded by an explicit permission check (hence the MissingPermission suppressions).
 * Data is processed in memory; nothing is logged.
 */
@SuppressLint("MissingPermission")
class BluetoothDeviceProvider(private val context: Context) : HealthDataProvider {

    override val kind = SourceKind.BLUETOOTH

    enum class Adapter { NO_BLE, OFF, ON }
    enum class Link(val label: String) {
        DISCONNECTED("Non collegato"), CONNECTING("Connessione…"), CONNECTED("Collegato"),
        RECONNECTING("Riconnessione…"), UNAVAILABLE("Non raggiungibile")
    }

    data class Found(val address: String, val name: String, val rssi: Int, val profiles: Set<BleProfile>)

    data class Live(
        val address: String,
        val name: String,
        val link: Link = Link.DISCONNECTED,
        val bpm: Int? = null,
        val sensorContact: Boolean? = null,
        val spo2: Double? = null,
        val pulseRate: Double? = null,
        val battery: Int? = null,
        val lastDataAt: Long? = null,
        val note: String? = null
    )

    private val main = Handler(Looper.getMainLooper())
    private val manager: BluetoothManager? = context.getSystemService(BluetoothManager::class.java)
    private val adapter: BluetoothAdapter? get() = manager?.adapter

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning
    private val _found = MutableStateFlow<List<Found>>(emptyList())
    val found: StateFlow<List<Found>> = _found
    private val _live = MutableStateFlow<Map<String, Live>>(emptyMap())
    val live: StateFlow<Map<String, Live>> = _live

    /** Normalised samples (heart rate, SpO2, battery) streamed to the hub. */
    private val _samples = MutableSharedFlow<HealthSample>(extraBufferCapacity = 64)
    val samples: SharedFlow<HealthSample> = _samples

    private val gatts = HashMap<String, BluetoothGatt>()
    private val wanted = HashMap<String, SavedDevice>()
    private val retries = HashMap<String, Int>()

    override fun availability(): SourceAvailability = when {
        !context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) || adapter == null -> SourceAvailability.NOT_SUPPORTED
        !HealthPermissionManager.hasBluetooth(context) -> SourceAvailability.NEEDS_PERMISSION
        else -> SourceAvailability.AVAILABLE
    }

    fun adapterState(): Adapter = when {
        !context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) || adapter == null -> Adapter.NO_BLE
        !HealthPermissionManager.hasBluetoothConnect(context) -> Adapter.ON // unknown without permission; the UI asks for permission first
        adapter?.isEnabled == true -> Adapter.ON
        else -> Adapter.OFF
    }

    // ------------------------------------------------------------------ scan

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) = onFound(result)
        override fun onBatchScanResults(results: MutableList<ScanResult>) = results.forEach { onFound(it) }
        override fun onScanFailed(errorCode: Int) { _scanning.value = false }
    }

    private fun onFound(r: ScanResult) {
        val uuids = r.scanRecord?.serviceUuids?.map { it.uuid }.orEmpty()
        val profiles = profilesOf(uuids)
        if (profiles.isEmpty()) return
        val name = (if (HealthPermissionManager.hasBluetoothConnect(context)) r.device.name else null)
            ?: r.scanRecord?.deviceName ?: "Dispositivo senza nome"
        val item = Found(r.device.address, name, r.rssi, profiles)
        _found.value = (_found.value.filter { it.address != item.address } + item).sortedByDescending { it.rssi }
    }

    /** Scans only for devices advertising the standard Heart Rate or Pulse Oximeter services, for at most 15 seconds. */
    fun startScan(): Boolean {
        val scanner = adapter?.bluetoothLeScanner ?: return false
        if (!HealthPermissionManager.hasBluetoothScan(context) || adapter?.isEnabled != true) return false
        if (_scanning.value) return true
        _found.value = emptyList()
        val filters = listOf(
            ScanFilter.Builder().setServiceUuid(ParcelUuid(GattParsers.HEART_RATE_SERVICE)).build(),
            ScanFilter.Builder().setServiceUuid(ParcelUuid(GattParsers.PLX_SERVICE)).build()
        )
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        return try {
            scanner.startScan(filters, settings, scanCallback)
            _scanning.value = true
            main.postDelayed({ stopScan() }, 15_000)
            true
        } catch (e: SecurityException) {
            false
        }
    }

    fun stopScan() {
        if (!_scanning.value) return
        try { adapter?.bluetoothLeScanner?.stopScan(scanCallback) } catch (_: Exception) { }
        _scanning.value = false
    }

    // ------------------------------------------------------------------ connection

    fun connect(device: SavedDevice) {
        if (!HealthPermissionManager.hasBluetoothConnect(context) || adapter?.isEnabled != true) {
            setLive(device.address) { it.copy(name = device.name, link = Link.UNAVAILABLE, note = "Bluetooth spento o non autorizzato") }
            return
        }
        wanted[device.address] = device
        if (gatts.containsKey(device.address)) return
        openGatt(device, autoConnect = false)
    }

    private fun openGatt(device: SavedDevice, autoConnect: Boolean) {
        val bt: BluetoothDevice = try { adapter?.getRemoteDevice(device.address) } catch (e: IllegalArgumentException) { null } ?: return
        setLive(device.address) { it.copy(name = device.name, link = if (autoConnect) Link.RECONNECTING else Link.CONNECTING, note = null) }
        val g = try {
            bt.connectGatt(context, autoConnect, callback(device), BluetoothDevice.TRANSPORT_LE)
        } catch (e: SecurityException) { null }
        if (g != null) gatts[device.address] = g else setLive(device.address) { it.copy(link = Link.UNAVAILABLE) }
    }

    /** User-initiated disconnection: no automatic reconnection afterwards. */
    fun disconnect(address: String) {
        wanted.remove(address)
        retries.remove(address)
        gatts.remove(address)?.let { g ->
            try { g.disconnect(); g.close() } catch (_: Exception) { }
        }
        setLive(address) { it.copy(link = Link.DISCONNECTED, bpm = null, spo2 = null, pulseRate = null, sensorContact = null) }
    }

    fun disconnectAll() = gatts.keys.toList().forEach { disconnect(it) }

    fun isConnected(address: String) = _live.value[address]?.link == Link.CONNECTED

    private fun scheduleReconnect(device: SavedDevice) {
        val n = (retries[device.address] ?: 0) + 1
        retries[device.address] = n
        val delay = (2_000L shl (n - 1).coerceAtMost(5)).coerceAtMost(60_000L)
        setLive(device.address) { it.copy(link = Link.RECONNECTING, note = "Nuovo tentativo tra ${delay / 1000} s") }
        main.postDelayed({
            if (wanted.containsKey(device.address) && !gatts.containsKey(device.address)) openGatt(device, autoConnect = true)
        }, delay)
    }

    // ------------------------------------------------------------------ GATT operation queue (Android allows one at a time)

    private val ops = ArrayDeque<Pair<String, (BluetoothGatt) -> Boolean>>()
    private var busy = false

    private fun enqueue(address: String, op: (BluetoothGatt) -> Boolean) {
        main.post { ops.addLast(address to op); next() }
    }

    private fun next() {
        if (busy) return
        while (ops.isNotEmpty()) {
            val (addr, op) = ops.removeFirst()
            val g = gatts[addr] ?: continue
            busy = try { op(g) } catch (e: Exception) { false }
            if (busy) {
                // watchdog: never stay stuck if the stack does not answer
                main.postDelayed({ if (busy) { busy = false; next() } }, 3_000)
                return
            }
        }
    }

    private fun opDone() { main.post { busy = false; next() } }

    private fun enableNotify(g: BluetoothGatt, ch: BluetoothGattCharacteristic, indicate: Boolean): Boolean {
        if (!g.setCharacteristicNotification(ch, true)) return false
        val d = ch.getDescriptor(GattParsers.CCCD) ?: return false
        val value = if (indicate) BluetoothGattDescriptor.ENABLE_INDICATION_VALUE else BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        return if (Build.VERSION.SDK_INT >= 33) {
            g.writeDescriptor(d, value) == BluetoothGatt.GATT_SUCCESS
        } else {
            @Suppress("DEPRECATION")
            d.value = value
            @Suppress("DEPRECATION")
            g.writeDescriptor(d)
        }
    }

    private fun callback(device: SavedDevice) = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            main.post {
                if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                    retries.remove(device.address)
                    setLive(device.address) { it.copy(link = Link.CONNECTED, note = null) }
                    try { gatt.discoverServices() } catch (_: SecurityException) { }
                } else {
                    gatts.remove(device.address)
                    try { gatt.close() } catch (_: Exception) { }
                    setLive(device.address) { it.copy(link = Link.DISCONNECTED, bpm = null, spo2 = null, pulseRate = null, sensorContact = null) }
                    if (wanted.containsKey(device.address) && device.autoReconnect) scheduleReconnect(device)
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) return
            gatt.getService(GattParsers.HEART_RATE_SERVICE)?.getCharacteristic(GattParsers.HEART_RATE_MEASUREMENT)?.let { ch ->
                enqueue(device.address) { g -> enableNotify(g, ch, indicate = false) }
            }
            gatt.getService(GattParsers.PLX_SERVICE)?.let { svc ->
                svc.getCharacteristic(GattParsers.PLX_CONTINUOUS)?.let { ch -> enqueue(device.address) { g -> enableNotify(g, ch, indicate = false) } }
                svc.getCharacteristic(GattParsers.PLX_SPOT_CHECK)?.let { ch -> enqueue(device.address) { g -> enableNotify(g, ch, indicate = true) } }
            }
            gatt.getService(GattParsers.BATTERY_SERVICE)?.getCharacteristic(GattParsers.BATTERY_LEVEL)?.let { ch ->
                enqueue(device.address) { g -> g.readCharacteristic(ch) }
            }
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) = opDone()

        @Deprecated("Android < 13")
        override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            if (Build.VERSION.SDK_INT < 33) {
                @Suppress("DEPRECATION")
                if (status == BluetoothGatt.GATT_SUCCESS) handle(device, characteristic.uuid, characteristic.value ?: ByteArray(0))
                opDone()
            }
        }

        override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) handle(device, characteristic.uuid, value)
            opDone()
        }

        @Deprecated("Android < 13")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 33) handle(device, characteristic.uuid, characteristic.value ?: ByteArray(0))
        }

        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            handle(device, characteristic.uuid, value)
        }
    }

    private fun handle(device: SavedDevice, uuid: UUID, data: ByteArray) {
        val now = System.currentTimeMillis()
        val offset = ZoneId.systemDefault().rules.getOffset(java.time.Instant.ofEpochMilli(now)).totalSeconds
        val origin = DataOriginRef(SourceKind.BLUETOOTH, device.address, device.name)
        when (uuid) {
            GattParsers.HEART_RATE_MEASUREMENT -> {
                val m = GattParsers.parseHeartRate(data) ?: return
                // a strap without skin contact sends meaningless values: shown as "no contact", not as a reading
                if (m.sensorContact == false) {
                    setLive(device.address) { it.copy(bpm = null, sensorContact = false, lastDataAt = now) }
                    return
                }
                val s = HealthDataNormalizer.sample(MetricType.HEART_RATE, m.bpm.toDouble(), now, now, offset, origin, Provenance.MEASURED)
                setLive(device.address) { it.copy(bpm = s?.value?.toInt(), sensorContact = m.sensorContact, lastDataAt = now) }
                s?.let { _samples.tryEmit(it) }
            }
            GattParsers.PLX_CONTINUOUS, GattParsers.PLX_SPOT_CHECK -> {
                val r = (if (uuid == GattParsers.PLX_CONTINUOUS) GattParsers.parsePlxContinuous(data) else GattParsers.parsePlxSpotCheck(data)) ?: return
                val sp = r.spo2?.let { HealthDataNormalizer.sample(MetricType.SPO2, it, now, now, offset, origin, Provenance.MEASURED) }
                setLive(device.address) { it.copy(spo2 = sp?.value, pulseRate = r.pulseRate, lastDataAt = now) }
                sp?.let { _samples.tryEmit(it) }
            }
            GattParsers.BATTERY_LEVEL -> {
                val b = GattParsers.parseBattery(data) ?: return
                setLive(device.address) { it.copy(battery = b) }
            }
        }
    }

    @Synchronized
    private fun setLive(address: String, f: (Live) -> Live) {
        val cur = _live.value[address] ?: Live(address, wanted[address]?.name ?: address)
        _live.value = _live.value + (address to f(cur))
    }

    companion object {
        fun profilesOf(uuids: List<UUID>): Set<BleProfile> = buildSet {
            if (GattParsers.HEART_RATE_SERVICE in uuids) add(BleProfile.HEART_RATE)
            if (GattParsers.PLX_SERVICE in uuids) add(BleProfile.PULSE_OXIMETER)
        }
    }
}
