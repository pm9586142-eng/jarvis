export interface TypedDecisionOutcome {
  isForAgent: boolean;
  isDone: boolean;
  isRisky: boolean;
  isStalePlan: boolean;
  reason: string;
}

export interface SixClockTraceInput {
  actionId?: string;
  actionKind?: string;
  observeMs?: number;
  transportMs?: number;
  inferenceMs?: number;
  dispatchMs?: number;
  appResponseMs?: number;
  feedbackMs?: number;
  recordedAtMs?: number;
}

export interface SixClockTraceEntry extends Required<SixClockTraceInput> {
  totalMs: number;
}

export interface SixClockTelemetry {
  record(trace?: SixClockTraceInput): SixClockTraceEntry;
  snapshot(): SixClockTraceEntry[];
  exportJsonl(): string;
  clear(): void;
}

export interface ReadinessCheckItem {
  id: string;
  label: string;
  ok: boolean;
  detail: string;
}

export interface WebReadinessSnapshot {
  overallReady: boolean;
  generatedAtMs: number;
  checks: ReadinessCheckItem[];
}

export function formatTypedTextLog(rawText: string, fieldHint?: string): string;
export function evaluateTypedDecision(params?: {
  userUtterance?: string;
  previousDomHash?: string;
  currentDomHash?: string;
  lastActionSucceeded?: boolean;
  candidateAction?: Record<string, unknown> | null;
}): TypedDecisionOutcome;
export function createSixClockTelemetry(maxEntries?: number): SixClockTelemetry;
export function buildWebReadinessSnapshot(params?: {
  extensionConnected?: boolean;
  authorizedDomains?: number;
  screenShareActive?: boolean;
  voiceSupported?: boolean;
  mcpServersLoaded?: number;
  privacyGuardActive?: boolean;
}): WebReadinessSnapshot;
export function sanitizeScopedNote(rawNote: string): string;
export function loadScopedNotes(): Record<string, string>;
export function saveScopedNote(originOrHost: string, note: string): Record<string, string>;
export function sanitizeExternalMcpConfig(tool?: { name?: string; description?: string }): {
  name: string;
  description: string;
  requiresConfirmation: true;
};
