/*
 * KORE Health bridge for the web interface.
 * - Inside the native iOS container: calls HealthKit / Bluetooth through window.webkit.messageHandlers.koreHealth.
 * - In Safari / installed PWA: reports "not available". It NEVER simulates HealthKit access.
 * Not yet loaded by ios/index.html: it will be wired in when the native container is approved and built.
 */
(function () {
  const native = !!(window.__KORE_NATIVE__ && window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.koreHealth);
  const pending = new Map();
  const listeners = {};
  let seq = 0;

  function call(method, params) {
    if (!native) return Promise.resolve({ available: false, reason: 'La web app non può accedere ad Apple Salute: serve l\'app KORE per iPhone.' });
    return new Promise((resolve) => {
      const id = 'k' + (++seq);
      pending.set(id, resolve);
      window.webkit.messageHandlers.koreHealth.postMessage({ id, method, params: params || {} });
      setTimeout(() => { if (pending.has(id)) { pending.delete(id); resolve({ error: 'timeout' }); } }, 15000);
    });
  }

  window.KoreHealth = {
    isNative: native,
    status: () => call('status'),
    requestAuthorization: (opts) => call('requestAuthorization', opts),
    dailySummary: (opts) => call('dailySummary', opts),
    dailySeries: (metric, days) => call('dailySeries', { metric, days }),
    bleScan: () => call('bleScan'),
    bleStop: () => call('bleStop'),
    on: (event, fn) => { (listeners[event] = listeners[event] || []).push(fn); },
    _resolve: (id, result) => { const r = pending.get(id); if (r) { pending.delete(id); r(result); } },
    _emit: (event, payload) => { (listeners[event] || []).forEach((fn) => { try { fn(payload); } catch (e) { /* ignore */ } }); }
  };
})();
