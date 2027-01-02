import type { WebReadinessSnapshot, SixClockTraceEntry } from './agentDiagnostics.js';

export type FreefallOperatingMode = 'GUIDE' | 'CONFIRM' | 'DRY_RUN';

export const FREEFALL_MODES: readonly FreefallOperatingMode[];
export const FREEFALL_MODE_META: Record<
  FreefallOperatingMode,
  { id: FreefallOperatingMode; label: string; shortHint: string }
>;

export interface FreefallTimelineEntry {
  id: string;
  kind: string;
  summary: string;
  mode: FreefallOperatingMode;
  timestampMs: number;
}

export function loadFreefallMode(): FreefallOperatingMode;
export function saveFreefallMode(mode: FreefallOperatingMode): FreefallOperatingMode;
export function shouldAutoDispatchInMode(mode: FreefallOperatingMode): boolean;
export function buildFreefallExportBundle(params?: {
  mode?: FreefallOperatingMode;
  status?: string;
  readiness?: WebReadinessSnapshot | null;
  scopedNotes?: Record<string, string>;
  timeline?: FreefallTimelineEntry[];
  traces?: SixClockTraceEntry[];
}): Record<string, unknown>;
