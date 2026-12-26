// Shared Android bridge for the provider-specific map adapters.
const pending = [];
const callAndroid = (method, ...args) => {
    try {
        const bridge = window.AndroidMap;
        if (bridge && typeof bridge[method] === 'function') bridge[method](...args);
    } catch (_) {
        // The WebView may have been disposed before an SDK callback arrived.
    }
};
const withMap = action => {
    if (map) action();
    else pending.push(action);
};
const notifyReady = () => {
    for (const action of pending.splice(0)) action();
    callAndroid('onMapReady');
};
