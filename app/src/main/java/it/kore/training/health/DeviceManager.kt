package it.kore.training.health

import it.kore.training.health.core.SavedDevice

/**
 * Keeps the list of Bluetooth devices the user associated with KORE and drives their connections.
 * Association is always an explicit user choice from the scan list; removing a device disconnects it
 * and deletes it from KORE (the phone's own Bluetooth pairing, if any, is managed by Android settings).
 */
class DeviceManager(private val repo: HealthDataRepository, private val ble: BluetoothDeviceProvider) {

    val saved: List<SavedDevice> get() = repo.store.value.devices

    fun associate(found: BluetoothDeviceProvider.Found) {
        val d = SavedDevice(found.address, found.name, found.profiles, autoReconnect = true, addedAt = System.currentTimeMillis())
        repo.saveDevice(d)
        ble.stopScan()
        ble.connect(d)
    }

    fun forget(address: String) {
        ble.disconnect(address)
        repo.forgetDevice(address)
    }

    fun setAutoReconnect(address: String, on: Boolean) {
        saved.firstOrNull { it.address == address }?.let { repo.saveDevice(it.copy(autoReconnect = on)) }
    }

    fun connect(address: String) { saved.firstOrNull { it.address == address }?.let { ble.connect(it) } }

    fun disconnect(address: String) = ble.disconnect(address)

    /** Reconnects devices marked for automatic reconnection (called when KORE comes to the foreground). */
    fun connectSaved() = saved.filter { it.autoReconnect }.forEach { if (!ble.isConnected(it.address)) ble.connect(it) }

    fun disconnectAll() = ble.disconnectAll()
}
