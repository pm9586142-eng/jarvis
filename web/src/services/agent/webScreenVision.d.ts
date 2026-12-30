export interface ScreenVisionMetrics {
  streaming: boolean;
  paused: boolean;
  pausedSensitive: boolean;
  lastPauseReason: string | null;
  framesAccepted: number;
  framesDeduplicated: number;
  framesSkippedSensitive: number;
  lastFrameAtMs: number;
}

export interface ScreenVisionFrame {
  dataUrl: string;
  width: number;
  height: number;
  signature: string;
  capturedAtMs: number;
}

export interface ScreenCaptureContextMeta {
  url?: string;
  title?: string;
  visibleText?: string | string[];
  hasPasswordInput?: boolean;
}

export interface LiveScreenShareHandle {
  pause: () => void;
  resume: () => void;
  stop: () => void;
  getMetrics: () => ScreenVisionMetrics;
}

export function computeQuickFrameSignature(input: string): string;
export function createScreenCaptureGate(options?: { minIntervalMs?: number }): {
  start: () => void;
  pause: () => void;
  resume: () => void;
  stop: () => void;
  canCapture: (
    meta?: ScreenCaptureContextMeta,
    nowMs?: number
  ) => { allowed: boolean; reason: string | null; sensitive: boolean };
  recordEncodedFrame: (
    dataUrlOrPayload: string,
    nowMs?: number
  ) => { accepted: boolean; duplicate: boolean; signature: string };
  getMetrics: () => ScreenVisionMetrics;
};

export function startLiveScreenShare(options?: {
  onFrame?: (frame: ScreenVisionFrame) => void;
  onPrivacyPause?: (reason: string) => void;
  onStopped?: () => void;
  onMetrics?: (metrics: ScreenVisionMetrics) => void;
  getContextMeta?: () => ScreenCaptureContextMeta;
  maxWidth?: number;
  jpegQuality?: number;
  minIntervalMs?: number;
}): Promise<LiveScreenShareHandle>;
