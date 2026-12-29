export const MIN_VISUALIZER_SENSITIVITY: number;
export const DEFAULT_VISUALIZER_SENSITIVITY: number;
export const MAX_VISUALIZER_SENSITIVITY: number;
export const DEFAULT_PEAK_HOLD_FRAMES: number;
export const DEFAULT_PEAK_DECAY_PER_TICK: number;

export function scaleWaveformAmplitude(rawLevel: number, sensitivity?: number): number;
export function appendWaveformSample(
  currentSamples: number[],
  nextSample: number,
  maxSamples?: number
): number[];
export function shiftWindowLeft(
  currentValues: number[],
  nextValue?: number,
  maxSamples?: number
): number[];
export function updatePeakHoldBars(
  currentPeaks: number[],
  samples: number[],
  holdCounters: number[],
  options?: { holdFrames?: number; decayPerTick?: number }
): { peaks: number[]; holdCounters: number[] };
