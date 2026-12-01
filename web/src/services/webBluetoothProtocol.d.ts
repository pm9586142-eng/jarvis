export declare const AM_AI_BLE_SERVICE_UUID: string;
export declare const AM_AI_BLE_PAIRING_CHAR_UUID: string;
export declare const AM_AI_BLE_INFO_CHAR_UUID: string;

export declare function isWebBluetoothSupported(nav?: unknown): boolean;

export declare function serializeBlePairingPayload(params: {
  pairingCode: string;
  sessionId?: string;
  baseUrl?: string;
}): string;

export declare function serializeBleCommandPayload(params: {
  intent: string;
  rawText: string;
  entity?: unknown;
}): string;

export declare function chunkUtf8ForBle(text: string, maxChunkBytes?: number): Uint8Array[];
