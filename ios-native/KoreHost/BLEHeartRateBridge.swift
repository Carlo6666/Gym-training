import CoreBluetooth
import Foundation

/// Standard Bluetooth Heart Rate profile (0x180D / 0x2A37) with CoreBluetooth.
/// Same parsing rules as Android (see app/.../health/core/GattParsers.kt).
final class BLEHeartRateBridge: NSObject, CBCentralManagerDelegate, CBPeripheralDelegate {

    private let hrService = CBUUID(string: "180D")
    private let hrMeasurement = CBUUID(string: "2A37")
    private var central: CBCentralManager!
    private var peripheral: CBPeripheral?
    private let onHeartRate: (Int, String) -> Void

    init(onHeartRate: @escaping (Int, String) -> Void) {
        self.onHeartRate = onHeartRate
        super.init()
        central = CBCentralManager(delegate: self, queue: nil)
    }

    func startScan() {
        guard central.state == .poweredOn else { return }
        central.scanForPeripherals(withServices: [hrService], options: nil)
    }

    func stop() {
        central.stopScan()
        if let p = peripheral { central.cancelPeripheralConnection(p) }
        peripheral = nil
    }

    func centralManagerDidUpdateState(_ central: CBCentralManager) {}

    // First standard HR device found is connected. A device picker is part of the next step (see README).
    func centralManager(_ central: CBCentralManager, didDiscover p: CBPeripheral, advertisementData: [String: Any], rssi RSSI: NSNumber) {
        central.stopScan()
        peripheral = p
        p.delegate = self
        central.connect(p, options: nil)
    }

    func centralManager(_ central: CBCentralManager, didConnect p: CBPeripheral) { p.discoverServices([hrService]) }

    func centralManager(_ central: CBCentralManager, didDisconnectPeripheral p: CBPeripheral, error: Error?) {
        // automatic reconnection: iOS keeps the pending connect request until the device is back in range
        if peripheral == p { central.connect(p, options: nil) }
    }

    func peripheral(_ p: CBPeripheral, didDiscoverServices error: Error?) {
        p.services?.filter { $0.uuid == hrService }.forEach { p.discoverCharacteristics([hrMeasurement], for: $0) }
    }

    func peripheral(_ p: CBPeripheral, didDiscoverCharacteristicsFor service: CBService, error: Error?) {
        service.characteristics?.filter { $0.uuid == hrMeasurement }.forEach { p.setNotifyValue(true, for: $0) }
    }

    func peripheral(_ p: CBPeripheral, didUpdateValueFor c: CBCharacteristic, error: Error?) {
        guard let d = c.value, d.count >= 2 else { return }
        let flags = d[0]
        let bpm = (flags & 0x01) != 0 && d.count >= 3 ? Int(d[1]) | (Int(d[2]) << 8) : Int(d[1])
        let contactSupported = (flags & 0x04) != 0
        let contact = (flags & 0x02) != 0
        if contactSupported && !contact { return }
        guard (25...250).contains(bpm) else { return }
        onHeartRate(bpm, p.name ?? "Sensore")
    }
}
