import {
  AM_AI_BLE_INFO_CHAR_UUID,
  AM_AI_BLE_PAIRING_CHAR_UUID,
  AM_AI_BLE_SERVICE_UUID,
  chunkUtf8ForBle,
  isWebBluetoothSupported,
  serializeBleCommandPayload,
  serializeBlePairingPayload,
} from './webBluetoothProtocol.js';

export {
  AM_AI_BLE_INFO_CHAR_UUID,
  AM_AI_BLE_PAIRING_CHAR_UUID,
  AM_AI_BLE_SERVICE_UUID,
  chunkUtf8ForBle,
  isWebBluetoothSupported,
  serializeBleCommandPayload,
  serializeBlePairingPayload,
};

export type WebBluetoothStatus = 'idle' | 'scanning' | 'connected' | 'unsupported' | 'error';

export interface WebBluetoothDeviceSummary {
  id: string;
  name: string;
  deviceModel?: string;
  androidVersion?: string;
  lastMessage?: string;
}

export interface WebBluetoothBridgeState {
  supported: boolean;
  status: WebBluetoothStatus;
  device: WebBluetoothDeviceSummary | null;
  error: string | null;
}

interface BleCharacteristicLike {
  value?: DataView | null;
  readValue?: () => Promise<DataView>;
  writeValueWithResponse?: (value: BufferSource) => Promise<void>;
  writeValue?: (value: BufferSource) => Promise<void>;
  startNotifications?: () => Promise<BleCharacteristicLike>;
  addEventListener?: (type: string, listener: (ev: Event) => void) => void;
}

interface BleServiceLike {
  getCharacteristic: (uuid: string) => Promise<BleCharacteristicLike>;
}

interface BleGattServerLike {
  connected: boolean;
  connect: () => Promise<BleGattServerLike>;
  disconnect: () => void;
  getPrimaryService: (uuid: string) => Promise<BleServiceLike>;
}

interface BleDeviceLike {
  id: string;
  name?: string;
  gatt?: BleGattServerLike;
  addEventListener?: (type: string, listener: () => void) => void;
}

interface NavigatorBluetoothLike {
  requestDevice: (options: {
    filters: Array<{ services: string[] }>;
    optionalServices?: string[];
  }) => Promise<BleDeviceLike>;
}

export class WebBluetoothBridge {
  private device: BleDeviceLike | null = null;
  private writeChar: BleCharacteristicLike | null = null;
  private infoChar: BleCharacteristicLike | null = null;
  private state: WebBluetoothBridgeState;
  private onStateChange?: (state: WebBluetoothBridgeState) => void;

  constructor(onStateChange?: (state: WebBluetoothBridgeState) => void) {
    this.onStateChange = onStateChange;
    const supported = isWebBluetoothSupported();
    this.state = {
      supported,
      status: supported ? 'idle' : 'unsupported',
      device: null,
      error: null,
    };
  }

  public getState(): WebBluetoothBridgeState {
    return this.state;
  }

  private emit(partial: Partial<WebBluetoothBridgeState>): void {
    this.state = { ...this.state, ...partial };
    this.onStateChange?.(this.state);
  }

  private async writeChunked(char: BleCharacteristicLike, payloadStr: string): Promise<void> {
    const chunks = chunkUtf8ForBle(payloadStr, 20);
    for (const chunk of chunks) {
      const copy = new Uint8Array(chunk.byteLength);
      copy.set(chunk);
      if (typeof char.writeValueWithResponse === 'function') {
        await char.writeValueWithResponse(copy.buffer);
      } else if (typeof char.writeValue === 'function') {
        await char.writeValue(copy.buffer);
      } else {
        throw new Error('BLE characteristic does not support writing.');
      }
    }
  }

  public async connectAndPair(params: {
    pairingCode: string;
    sessionId?: string;
    baseUrl?: string;
  }): Promise<WebBluetoothDeviceSummary> {
    if (!isWebBluetoothSupported()) {
      const msg =
        'Web Bluetooth is not supported in this browser. Use Chrome/Edge over HTTPS or localhost, or use Wi-Fi LAN / 6-digit code pairing.';
      this.emit({ supported: false, status: 'unsupported', error: msg });
      throw new Error(msg);
    }

    this.emit({ status: 'scanning', error: null });
    try {
      const bt = (navigator as unknown as { bluetooth: NavigatorBluetoothLike }).bluetooth;
      const device = await bt.requestDevice({
        filters: [{ services: [AM_AI_BLE_SERVICE_UUID] }],
        optionalServices: [AM_AI_BLE_SERVICE_UUID],
      });

      this.device = device;
      device.addEventListener?.('gattserverdisconnected', () => {
        this.writeChar = null;
        this.infoChar = null;
        this.emit({
          status: 'idle',
          device: null,
          error: 'Bluetooth device disconnected.',
        });
      });

      const server = await device.gatt?.connect();
      if (!server) {
        throw new Error('Unable to connect to GATT server on Android phone.');
      }

      const service = await server.getPrimaryService(AM_AI_BLE_SERVICE_UUID);
      const writeChar = await service.getCharacteristic(AM_AI_BLE_PAIRING_CHAR_UUID);
      this.writeChar = writeChar;

      const summary: WebBluetoothDeviceSummary = {
        id: device.id,
        name: device.name || 'AM AI Android Phone',
      };

      try {
        const infoChar = await service.getCharacteristic(AM_AI_BLE_INFO_CHAR_UUID);
        this.infoChar = infoChar;
        if (typeof infoChar.readValue === 'function') {
          const dv = await infoChar.readValue();
          const bytes = new Uint8Array(dv.buffer, dv.byteOffset, dv.byteLength);
          const decoded = new TextDecoder().decode(bytes).trim();
          if (decoded.startsWith('{')) {
            const parsed = JSON.parse(decoded) as {
              deviceName?: string;
              deviceModel?: string;
              androidVersion?: string;
            };
            if (parsed.deviceName) summary.name = parsed.deviceName;
            if (parsed.deviceModel) summary.deviceModel = parsed.deviceModel;
            if (parsed.androidVersion) summary.androidVersion = parsed.androidVersion;
          }
        }
        if (typeof infoChar.startNotifications === 'function') {
          await infoChar.startNotifications().catch(() => undefined);
          infoChar.addEventListener?.('characteristicvaluechanged', (ev: Event) => {
            const target = ev.target as BleCharacteristicLike | null;
            if (!target?.value) return;
            const bytes = new Uint8Array(
              target.value.buffer,
              target.value.byteOffset,
              target.value.byteLength
            );
            const note = new TextDecoder().decode(bytes).trim();
            if (note) {
              this.emit({
                device: { ...(this.state.device || summary), lastMessage: note },
              });
            }
          });
        }
      } catch {
        // Optional info characteristic
      }

      const handshakePayload = serializeBlePairingPayload(params);
      await this.writeChunked(writeChar, handshakePayload);

      this.emit({
        status: 'connected',
        device: summary,
        error: null,
      });
      return summary;
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Bluetooth pairing cancelled or failed.';
      this.emit({ status: 'error', error: msg });
      throw new Error(msg, { cause: err });
    }
  }

  public async sendCommandOverBluetooth(params: {
    intent: string;
    rawText: string;
    entity?: unknown;
  }): Promise<boolean> {
    if (!this.device?.gatt?.connected || !this.writeChar) {
      return false;
    }
    const payload = serializeBleCommandPayload(params);
    await this.writeChunked(this.writeChar, payload);
    return true;
  }

  public disconnect(): void {
    try {
      if (this.device?.gatt?.connected) {
        this.device.gatt.disconnect();
      }
    } catch {
      // ignore disconnect errors
    }
    this.device = null;
    this.writeChar = null;
    this.infoChar = null;
    if (this.state.supported) {
      this.emit({ status: 'idle', device: null, error: null });
    }
  }
}
