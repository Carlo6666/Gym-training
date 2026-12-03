import SwiftUI
import WebKit

/// Hosts the bundled PWA (copied from ../ios into the app bundle folder "www" by a build phase)
/// and exposes `window.webkit.messageHandlers.koreHealth` to JavaScript.
/// No remote URL is loaded: the app works offline and health data never leaves the phone.
struct WebContainer: UIViewRepresentable {

    func makeCoordinator() -> HealthBridgeCoordinator { HealthBridgeCoordinator() }

    func makeUIView(context: Context) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.userContentController.add(context.coordinator, name: "koreHealth")
        // marks the page as running inside the native host, so the JS bridge reports "available"
        let marker = WKUserScript(source: "window.__KORE_NATIVE__ = { version: 1 };",
                                  injectionTime: .atDocumentStart, forMainFrameOnly: true)
        config.userContentController.addUserScript(marker)
        let web = WKWebView(frame: .zero, configuration: config)
        web.isOpaque = false
        web.backgroundColor = .black
        context.coordinator.webView = web
        if let index = Bundle.main.url(forResource: "index", withExtension: "html", subdirectory: "www") {
            web.loadFileURL(index, allowingReadAccessTo: index.deletingLastPathComponent())
        }
        return web
    }

    func updateUIView(_ uiView: WKWebView, context: Context) {}
}

/// Receives `{id, method, params}` from JS and answers with `window.KoreHealth._resolve(id, result)`.
final class HealthBridgeCoordinator: NSObject, WKScriptMessageHandler {
    weak var webView: WKWebView?
    private let health = HealthKitBridge()
    private lazy var ble = BLEHeartRateBridge { [weak self] bpm, name in
        self?.emit(event: "heartRate", payload: ["bpm": bpm, "device": name, "at": Date().timeIntervalSince1970 * 1000])
    }

    func userContentController(_ controller: WKUserContentController, didReceive message: WKScriptMessage) {
        guard let body = message.body as? [String: Any],
              let id = body["id"] as? String,
              let method = body["method"] as? String else { return }
        let params = body["params"] as? [String: Any] ?? [:]
        switch method {
        case "status":
            reply(id, ["healthKit": health.isAvailable, "bluetooth": true])
        case "requestAuthorization":
            let adultEnergy = params["adultEnergy"] as? Bool ?? false
            health.requestAuthorization(adultEnergy: adultEnergy) { ok, err in self.reply(id, ["ok": ok, "error": err ?? NSNull()]) }
        case "dailySummary":
            health.dailySummary(adultEnergy: params["adultEnergy"] as? Bool ?? false) { result in self.reply(id, result) }
        case "dailySeries":
            let metric = params["metric"] as? String ?? "steps"
            let days = params["days"] as? Int ?? 7
            health.dailySeries(metric: metric, days: days) { result in self.reply(id, result) }
        case "bleScan":
            ble.startScan(); reply(id, ["ok": true])
        case "bleStop":
            ble.stop(); reply(id, ["ok": true])
        default:
            reply(id, ["error": "unknown method"])
        }
    }

    private func reply(_ id: String, _ result: [String: Any]) {
        send("window.KoreHealth && window.KoreHealth._resolve(\(js(id)), \(json(result)));")
    }

    private func emit(event: String, payload: [String: Any]) {
        send("window.KoreHealth && window.KoreHealth._emit(\(js(event)), \(json(payload)));")
    }

    private func send(_ script: String) {
        DispatchQueue.main.async { self.webView?.evaluateJavaScript(script, completionHandler: nil) }
    }

    private func json(_ o: [String: Any]) -> String {
        guard let d = try? JSONSerialization.data(withJSONObject: o), let s = String(data: d, encoding: .utf8) else { return "{}" }
        return s
    }

    /// JSON string literal of `s` (safe to embed in JavaScript).
    private func js(_ s: String) -> String {
        guard let d = try? JSONSerialization.data(withJSONObject: [s]), let a = String(data: d, encoding: .utf8) else { return "\"\"" }
        return String(a.dropFirst().dropLast())
    }
}
