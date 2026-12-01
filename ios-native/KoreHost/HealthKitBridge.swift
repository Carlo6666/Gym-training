import Foundation
import HealthKit

/// HealthKit, READ ONLY. KORE never writes to Apple Health.
/// HealthKit statistics queries already merge and de-duplicate samples coming from iPhone and Apple Watch
/// (and from other apps) according to the source priority set by the user in the Health app.
final class HealthKitBridge {

    private let store = HKHealthStore()

    var isAvailable: Bool { HKHealthStore.isHealthDataAvailable() }

    private func types(adultEnergy: Bool) -> Set<HKObjectType> {
        var ids: [HKQuantityTypeIdentifier] = [
            .stepCount, .distanceWalkingRunning, .distanceCycling, .flightsClimbed,
            .heartRate, .restingHeartRate, .heartRateVariabilitySDNN,
            .oxygenSaturation, .respiratoryRate, .appleExerciseTime
        ]
        if adultEnergy { ids.append(.activeEnergyBurned) }
        var set = Set<HKObjectType>(ids.compactMap { HKObjectType.quantityType(forIdentifier: $0) })
        if let sleep = HKObjectType.categoryType(forIdentifier: .sleepAnalysis) { set.insert(sleep) }
        set.insert(HKObjectType.workoutType())
        return set
    }

    func requestAuthorization(adultEnergy: Bool, completion: @escaping (Bool, String?) -> Void) {
        guard isAvailable else { completion(false, "HealthKit non disponibile"); return }
        // toShare is empty: read-only
        store.requestAuthorization(toShare: [], read: types(adultEnergy: adultEnergy)) { ok, err in
            completion(ok, err?.localizedDescription)
        }
    }

    private func sum(_ id: HKQuantityTypeIdentifier, unit: HKUnit, from: Date, to: Date, done: @escaping (Double?) -> Void) {
        guard let type = HKQuantityType.quantityType(forIdentifier: id) else { done(nil); return }
        let pred = HKQuery.predicateForSamples(withStart: from, end: to, options: .strictStartDate)
        let q = HKStatisticsQuery(quantityType: type, quantitySamplePredicate: pred, options: .cumulativeSum) { _, s, _ in
            done(s?.sumQuantity()?.doubleValue(for: unit))
        }
        store.execute(q)
    }

    private func average(_ id: HKQuantityTypeIdentifier, unit: HKUnit, from: Date, to: Date, done: @escaping (Double?) -> Void) {
        guard let type = HKQuantityType.quantityType(forIdentifier: id) else { done(nil); return }
        let pred = HKQuery.predicateForSamples(withStart: from, end: to, options: .strictStartDate)
        let q = HKStatisticsQuery(quantityType: type, quantitySamplePredicate: pred, options: .discreteAverage) { _, s, _ in
            done(s?.averageQuantity()?.doubleValue(for: unit))
        }
        store.execute(q)
    }

    /// Today's values. Missing values are returned as null (never 0). HRV in HealthKit is SDNN, not RMSSD.
    func dailySummary(adultEnergy: Bool, completion: @escaping ([String: Any]) -> Void) {
        let start = Calendar.current.startOfDay(for: Date())
        let now = Date()
        let group = DispatchGroup()
        var out: [String: Any] = ["source": "Apple Salute"]
        let lock = NSLock()
        func put(_ k: String, _ v: Double?) { lock.lock(); out[k] = v ?? NSNull(); lock.unlock(); group.leave() }

        group.enter(); sum(.stepCount, unit: .count(), from: start, to: now) { put("steps", $0) }
        group.enter(); sum(.distanceWalkingRunning, unit: .meter(), from: start, to: now) { put("distanceM", $0) }
        group.enter(); sum(.flightsClimbed, unit: .count(), from: start, to: now) { put("floors", $0) }
        group.enter(); sum(.appleExerciseTime, unit: .minute(), from: start, to: now) { put("exerciseMin", $0) }
        group.enter(); average(.heartRate, unit: HKUnit.count().unitDivided(by: .minute()), from: start, to: now) { put("heartRateAvg", $0) }
        group.enter(); average(.restingHeartRate, unit: HKUnit.count().unitDivided(by: .minute()), from: start, to: now) { put("restingHeartRate", $0) }
        group.enter(); average(.heartRateVariabilitySDNN, unit: .secondUnit(with: .milli), from: start.addingTimeInterval(-86400 * 7), to: now) { put("hrvSdnnMs7d", $0) }
        group.enter(); average(.oxygenSaturation, unit: .percent(), from: start.addingTimeInterval(-86400 * 7), to: now) { v in put("spo2Pct7d", v.map { $0 * 100 }) }
        group.enter(); average(.respiratoryRate, unit: HKUnit.count().unitDivided(by: .minute()), from: start.addingTimeInterval(-86400 * 7), to: now) { put("respiratoryRate7d", $0) }
        if adultEnergy {
            group.enter(); sum(.activeEnergyBurned, unit: .kilocalorie(), from: start, to: now) { put("activeEnergyKcalEstimate", $0) }
        }
        group.notify(queue: .main) { completion(out) }
    }

    /// Daily buckets for charts (steps or distance), using HKStatisticsCollectionQuery.
    func dailySeries(metric: String, days: Int, completion: @escaping ([String: Any]) -> Void) {
        let id: HKQuantityTypeIdentifier = metric == "distance" ? .distanceWalkingRunning : .stepCount
        let unit: HKUnit = metric == "distance" ? .meter() : .count()
        guard let type = HKQuantityType.quantityType(forIdentifier: id) else { completion(["values": []]); return }
        let cal = Calendar.current
        let end = Date()
        let anchor = cal.startOfDay(for: end)
        let start = cal.date(byAdding: .day, value: -(max(days, 1) - 1), to: anchor)!
        let q = HKStatisticsCollectionQuery(quantityType: type,
                                            quantitySamplePredicate: HKQuery.predicateForSamples(withStart: start, end: end),
                                            options: .cumulativeSum, anchorDate: anchor,
                                            intervalComponents: DateComponents(day: 1))
        q.initialResultsHandler = { _, results, _ in
            var values: [[String: Any]] = []
            results?.enumerateStatistics(from: start, to: end) { s, _ in
                values.append(["start": s.startDate.timeIntervalSince1970 * 1000,
                               "value": s.sumQuantity()?.doubleValue(for: unit) ?? NSNull()])
            }
            DispatchQueue.main.async { completion(["values": values, "source": "Apple Salute"]) }
        }
        store.execute(q)
    }
}
