// Pure peak-hold math shared by WaveformPeakCanvas (React) and Node unit tests.

export const MIN_VISUALIZER_SENSITIVITY = 0.4;
export const DEFAULT_VISUALIZER_SENSITIVITY = 1.0;
export const MAX_VISUALIZER_SENSITIVITY = 2.5;
export const DEFAULT_PEAK_HOLD_FRAMES = 10;
export const DEFAULT_PEAK_DECAY_PER_TICK = 0.032;

export function scaleWaveformAmplitude(rawLevel, sensitivity = DEFAULT_VISUALIZER_SENSITIVITY) {
  const numLevel = Number(rawLevel);
  if (!Number.isFinite(numLevel) || numLevel <= 0) return 0;
  const safeLevel = Math.min(1, Math.max(0, numLevel));

  const numSens = Number(sensitivity);
  const safeSens = Number.isFinite(numSens)
    ? Math.min(MAX_VISUALIZER_SENSITIVITY, Math.max(MIN_VISUALIZER_SENSITIVITY, numSens))
    : DEFAULT_VISUALIZER_SENSITIVITY;

  return Math.min(1, Math.max(0, safeLevel * safeSens));
}

export function appendWaveformSample(currentSamples, nextSample, maxSamples = 32) {
  const safeSize = Math.max(1, Math.floor(Number(maxSamples) || 32));
  const numSample = Number(nextSample);
  const clamped = Number.isFinite(numSample) ? Math.min(1, Math.max(0, numSample)) : 0;
  const arr = Array.isArray(currentSamples) ? currentSamples : [];
  const padded =
    arr.length >= safeSize
      ? arr.slice(arr.length - safeSize)
      : [...Array(safeSize - arr.length).fill(0), ...arr];
  return [...padded.slice(1), clamped];
}

export function shiftWindowLeft(currentValues, nextValue = 0, maxSamples = 32) {
  const safeSize = Math.max(1, Math.floor(Number(maxSamples) || 32));
  const arr = Array.isArray(currentValues) ? currentValues : [];
  const padded =
    arr.length >= safeSize
      ? arr.slice(arr.length - safeSize)
      : [...Array(safeSize - arr.length).fill(0), ...arr];
  return [...padded.slice(1), nextValue];
}

/**
 * Updates per-bar peak hold values with instant upward attack, optional hold frames,
 * and smooth linear-capped decay down to the zero baseline.
 */
export function updatePeakHoldBars(
  currentPeaks,
  samples,
  holdCounters,
  {
    holdFrames = DEFAULT_PEAK_HOLD_FRAMES,
    decayPerTick = DEFAULT_PEAK_DECAY_PER_TICK,
  } = {}
) {
  const safeSamples = Array.isArray(samples) ? samples : [];
  const safePeaks = Array.isArray(currentPeaks) ? currentPeaks : [];
  const safeHolds = Array.isArray(holdCounters) ? holdCounters : [];
  const safeHoldFrames = Math.max(0, Math.floor(Number(holdFrames) || 0));
  const safeDecay =
    Number.isFinite(Number(decayPerTick)) && Number(decayPerTick) >= 0
      ? Number(decayPerTick)
      : DEFAULT_PEAK_DECAY_PER_TICK;

  const nextPeaks = new Array(safeSamples.length);
  const nextHolds = new Array(safeSamples.length);

  for (let i = 0; i < safeSamples.length; i++) {
    const rawS = Number(safeSamples[i]);
    const sample = Number.isFinite(rawS) ? Math.min(1, Math.max(0, rawS)) : 0;
    const rawP = Number(safePeaks[i]);
    const prevPeak = Number.isFinite(rawP) ? Math.min(1, Math.max(0, rawP)) : 0;
    const prevHold = Math.max(0, Math.floor(Number(safeHolds[i]) || 0));

    if (sample >= prevPeak) {
      nextPeaks[i] = sample;
      nextHolds[i] = sample > 0.01 ? safeHoldFrames : 0;
    } else if (prevHold > 0) {
      nextPeaks[i] = prevPeak;
      nextHolds[i] = prevHold - 1;
    } else {
      const decayed = Math.max(0, prevPeak - safeDecay);
      const floored = decayed < 0.005 ? 0 : decayed;
      nextPeaks[i] = Math.max(sample, floored);
      nextHolds[i] = 0;
    }
  }

  return { peaks: nextPeaks, holdCounters: nextHolds };
}
