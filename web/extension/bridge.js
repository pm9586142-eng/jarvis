/* AM AI Web Origin Bridge Content Script
 * Relays strict same-origin, nonce-bearing window.postMessage requests
 * between the AM AI web app and the MV3 background service worker.
 */
(() => {
  const PAGE_SOURCE = 'AM_AI_WEB_APP';
  const EXT_SOURCE = 'AM_AI_EXTENSION_BRIDGE';
  const ALLOWED_TYPES = new Set([
    'PING',
    'GET_STATUS',
    'AUTHORIZE_DOMAIN',
    'REVOKE_DOMAIN',
    'OBSERVE_DOM',
    'EXECUTE_ACTION',
    'CANCEL_TASK',
    'EMERGENCY_STOP',
  ]);

  window.addEventListener('message', (event) => {
    if (event.source !== window) return;
    if (event.origin !== window.location.origin) return;
    const data = event.data;
    if (!data || typeof data !== 'object') return;
    if (data.source !== PAGE_SOURCE) return;
    const type = String(data.type || '').toUpperCase();
    const requestId = String(data.requestId || '');
    const nonce = String(data.nonce || '');
    if (!requestId || !nonce || !ALLOWED_TYPES.has(type)) return;

    try {
      chrome.runtime.sendMessage(
        { type, payload: data.payload || {} },
        (response) => {
          const runtimeErr = chrome.runtime.lastError;
          window.postMessage(
            {
              source: EXT_SOURCE,
              type: `${type}_RESPONSE`,
              requestId,
              nonce,
              response: runtimeErr
                ? { ok: false, error: runtimeErr.message || 'Extension bridge unavailable.' }
                : response || { ok: false, error: 'No response from extension.' },
            },
            window.location.origin
          );
        }
      );
    } catch (err) {
      window.postMessage(
        {
          source: EXT_SOURCE,
          type: `${type}_RESPONSE`,
          requestId,
          nonce,
          response: { ok: false, error: err?.message || 'Extension send failed.' },
        },
        window.location.origin
      );
    }
  });
})();
