export const AM_AI_BLE_SERVICE_UUID = '9a7c0001-4e6f-4d28-a6b0-1c8e2b5a4e00';
export const AM_AI_BLE_PAIRING_CHAR_UUID = '9a7c0002-4e6f-4d28-a6b0-1c8e2b5a4e00';
export const AM_AI_BLE_INFO_CHAR_UUID = '9a7c0003-4e6f-4d28-a6b0-1c8e2b5a4e00';

export function isWebBluetoothSupported(nav = typeof navigator !== 'undefined' ? navigator : null) {
  if (!nav || typeof nav !== 'object') return false;
  const bt = nav.bluetooth;
  return Boolean(bt && typeof bt.requestDevice === 'function');
}

export function serializeBlePairingPayload({ pairingCode, sessionId, baseUrl }) {
  const payload = {
    t: 'PAIR',
    c: String(pairingCode || '').trim(),
  };
  if (sessionId) payload.s = String(sessionId).trim();
  if (baseUrl) payload.u = String(baseUrl).trim();
  return `${JSON.stringify(payload)}\n`;
}

export function serializeBleCommandPayload({ intent, rawText, entity }) {
  const payload = {
    t: 'CMD',
    intent: String(intent || ''),
    rawText: String(rawText || ''),
  };
  if (entity !== undefined && entity !== null) {
    payload.entity = entity;
  }
  return `${JSON.stringify(payload)}\n`;
}

export function chunkUtf8ForBle(text, maxChunkBytes = 20) {
  const encoded = new TextEncoder().encode(String(text || ''));
  const safeSize = Math.max(1, Number(maxChunkBytes) || 20);
  const chunks = [];
  for (let i = 0; i < encoded.length; i += safeSize) {
    chunks.push(encoded.slice(i, i + safeSize));
  }
  return chunks.length ? chunks : [new Uint8Array(0)];
}
