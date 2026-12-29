import assert from 'node:assert/strict';
import test from 'node:test';
import {
  appendWaveformSample,
  DEFAULT_VISUALIZER_SENSITIVITY,
  MAX_VISUALIZER_SENSITIVITY,
  MIN_VISUALIZER_SENSITIVITY,
  scaleWaveformAmplitude,
  shiftWindowLeft,
  updatePeakHoldBars,
} from '../src/services/waveformPeakMath.js';

test('scaleWaveformAmplitude scales linearly and clamps invalid values', () => {
  assert.equal(scaleWaveformAmplitude(0.5, DEFAULT_VISUALIZER_SENSITIVITY), 0.5);
  assert.equal(scaleWaveformAmplitude(0.5, MIN_VISUALIZER_SENSITIVITY), 0.2);
  assert.equal(scaleWaveformAmplitude(0.5, MAX_VISUALIZER_SENSITIVITY), 1.0);
  assert.equal(scaleWaveformAmplitude(Number.NaN, 1.5), 0);
  assert.equal(scaleWaveformAmplitude(-0.2, 1.2), 0);
  assert.equal(scaleWaveformAmplitude(0.4, 9.9), 1.0);
});

test('appendWaveformSample shifts window and clamps to [0, 1]', () => {
  assert.deepEqual(appendWaveformSample([0.1, 0.3, 0.5], 1.4, 3), [0.3, 0.5, 1.0]);
  assert.deepEqual(appendWaveformSample([0.5], Number.NaN, 3), [0, 0.5, 0]);
});

test('shiftWindowLeft preserves integer hold counters without clamping to 1', () => {
  assert.deepEqual(shiftWindowLeft([10, 8, 6], 0, 3), [8, 6, 0]);
  assert.deepEqual(shiftWindowLeft([5], 9, 3), [0, 5, 9]);
});

test('updatePeakHoldBars attacks immediately, holds for holdFrames, then decays to zero', () => {
  // Initial spike sets peak and hold counter
  const step1 = updatePeakHoldBars([0], [0.85], [0], { holdFrames: 2, decayPerTick: 0.1 });
  assert.deepEqual(step1.peaks, [0.85]);
  assert.deepEqual(step1.holdCounters, [2]);

  // First drop stays pinned while hold decrements to 1
  const step2 = updatePeakHoldBars(step1.peaks, [0.1], step1.holdCounters, { holdFrames: 2, decayPerTick: 0.1 });
  assert.deepEqual(step2.peaks, [0.85]);
  assert.deepEqual(step2.holdCounters, [1]);

  // Second drop stays pinned while hold decrements to 0
  const step3 = updatePeakHoldBars(step2.peaks, [0.1], step2.holdCounters, { holdFrames: 2, decayPerTick: 0.1 });
  assert.deepEqual(step3.peaks, [0.85]);
  assert.deepEqual(step3.holdCounters, [0]);

  // Third drop begins decaying smoothly
  const step4 = updatePeakHoldBars(step3.peaks, [0.1], step3.holdCounters, { holdFrames: 2, decayPerTick: 0.1 });
  assert.ok(Math.abs(step4.peaks[0] - 0.75) < 1e-9);
  assert.deepEqual(step4.holdCounters, [0]);

  // Tiny residuals snap cleanly to 0
  const stepFloor = updatePeakHoldBars([0.05], [0], [0], { holdFrames: 2, decayPerTick: 0.046 });
  assert.deepEqual(stepFloor.peaks, [0]);
});
