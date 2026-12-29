import React, { useEffect, useRef } from 'react';
import {
  appendWaveformSample,
  DEFAULT_PEAK_DECAY_PER_TICK,
  DEFAULT_PEAK_HOLD_FRAMES,
  scaleWaveformAmplitude,
  shiftWindowLeft,
  updatePeakHoldBars,
} from '../services/waveformPeakMath.js';

interface WaveformPeakCanvasProps {
  audioLevel: number;
  sensitivity: number;
  isActive: boolean;
  reducedMotion?: boolean;
  barCount?: number;
}

function getPeakColor(level: number): string {
  if (level > 0.85) return '#FB7185'; // Rose crimson for hot crest
  if (level > 0.65) return '#FBBF24'; // Amber gold for high energy
  return '#00F0FF'; // Neon cyan default
}

export const WaveformPeakCanvas: React.FC<WaveformPeakCanvasProps> = ({
  audioLevel,
  sensitivity,
  isActive,
  reducedMotion = false,
  barCount = 32,
}) => {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const peakReadoutRef = useRef<HTMLSpanElement | null>(null);

  const audioLevelRef = useRef(audioLevel);
  const sensitivityRef = useRef(sensitivity);
  const isActiveRef = useRef(isActive);
  const reducedMotionRef = useRef(reducedMotion);

  const samplesRef = useRef<number[]>(Array(barCount).fill(0));
  const peaksRef = useRef<number[]>(Array(barCount).fill(0));
  const holdCountersRef = useRef<number[]>(Array(barCount).fill(0));
  const phaseRef = useRef(0);
  const lastSampleTsRef = useRef(0);

  useEffect(() => {
    audioLevelRef.current = audioLevel;
  }, [audioLevel]);

  useEffect(() => {
    sensitivityRef.current = sensitivity;
  }, [sensitivity]);

  useEffect(() => {
    isActiveRef.current = isActive;
  }, [isActive]);

  useEffect(() => {
    reducedMotionRef.current = reducedMotion;
  }, [reducedMotion]);

  useEffect(() => {
    samplesRef.current = Array(barCount).fill(0);
    peaksRef.current = Array(barCount).fill(0);
    holdCountersRef.current = Array(barCount).fill(0);
  }, [barCount]);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    let rafId = 0;

    const drawFrame = (now: number) => {
      const active = isActiveRef.current;
      const reduced = reducedMotionRef.current;
      const sampleIntervalMs = reduced ? 130 : 55;

      if (now - lastSampleTsRef.current >= sampleIntervalMs) {
        lastSampleTsRef.current = now;
        const scaledInput = active
          ? scaleWaveformAmplitude(audioLevelRef.current, sensitivityRef.current)
          : 0;

        const nextSamples = appendWaveformSample(samplesRef.current, scaledInput, barCount);
        const shiftedPeaks = shiftWindowLeft(peaksRef.current, 0, barCount);
        const shiftedHolds = shiftWindowLeft(holdCountersRef.current, 0, barCount);
        const peakResult = updatePeakHoldBars(shiftedPeaks, nextSamples, shiftedHolds, {
          holdFrames: reduced ? 4 : DEFAULT_PEAK_HOLD_FRAMES,
          decayPerTick: active ? DEFAULT_PEAK_DECAY_PER_TICK : 0.055,
        });

        samplesRef.current = nextSamples;
        peaksRef.current = peakResult.peaks;
        holdCountersRef.current = peakResult.holdCounters;
      }

      if (active && !reduced) {
        phaseRef.current += 0.14;
      }

      const dpr = Math.min(2, window.devicePixelRatio || 1);
      const cssWidth = canvas.clientWidth || 280;
      const cssHeight = canvas.clientHeight || 88;
      const targetWidth = Math.round(cssWidth * dpr);
      const targetHeight = Math.round(cssHeight * dpr);
      if (canvas.width !== targetWidth || canvas.height !== targetHeight) {
        canvas.width = targetWidth;
        canvas.height = targetHeight;
      }

      ctx.save();
      ctx.scale(dpr, dpr);
      ctx.clearRect(0, 0, cssWidth, cssHeight);

      const midY = cssHeight / 2;
      const count = samplesRef.current.length || barCount;
      const stepX = cssWidth / count;
      const barWidth = Math.max(2, stepX * 0.56);
      const capHeight = 2.5;
      const capGap = 2;
      const minHalfBar = 2;
      const maxHalfBar = midY - capHeight - capGap - 3;

      // Subtle center baseline
      ctx.beginPath();
      ctx.strokeStyle = 'rgba(148, 163, 184, 0.24)';
      ctx.lineWidth = 1;
      ctx.setLineDash([4, 5]);
      ctx.moveTo(0, midY);
      ctx.lineTo(cssWidth, midY);
      ctx.stroke();
      ctx.setLineDash([]);

      const upperPoints: Array<{ x: number; y: number }> = [];
      const lowerPoints: Array<{ x: number; y: number }> = [];
      let maxPeak = 0;

      for (let i = 0; i < count; i++) {
        const sample = samplesRef.current[i] || 0;
        const peak = Math.max(peaksRef.current[i] || 0, sample);
        if (peak > maxPeak) maxPeak = peak;

        const xCenter = i * stepX + stepX / 2;
        const waveMod =
          active && peak > 0.01 && !reduced
            ? 0.84 + 0.16 * Math.abs(Math.sin((i / count) * 7.2 + phaseRef.current))
            : 1;

        const barAmp = Math.min(1, sample * waveMod);
        const peakAmp = Math.min(1, peak * waveMod);
        const halfBar = minHalfBar + barAmp * (maxHalfBar - minHalfBar);
        const peakHalfBar = minHalfBar + peakAmp * (maxHalfBar - minHalfBar);

        const barTop = midY - halfBar;
        const barBottom = midY + halfBar;
        const peakTop = Math.min(barTop, midY - peakHalfBar);
        const peakBottom = Math.max(barBottom, midY + peakHalfBar);

        upperPoints.push({ x: xCenter, y: peakTop });
        lowerPoints.push({ x: xCenter, y: peakBottom });

        // Active gradient bar
        if (barAmp > 0.01) {
          const grad = ctx.createLinearGradient(0, barTop, 0, barBottom);
          grad.addColorStop(0, '#00F0FF');
          grad.addColorStop(0.5, '#38BDF8');
          grad.addColorStop(1, '#10B981');
          ctx.fillStyle = grad;
        } else {
          ctx.fillStyle = 'rgba(71, 85, 105, 0.45)';
        }

        const r = Math.min(2, barWidth / 2);
        ctx.beginPath();
        ctx.roundRect(xCenter - barWidth / 2, barTop, barWidth, barBottom - barTop, r);
        ctx.fill();

        // Peak hold indicator bars (floating mirrored caps)
        if (peak > 0.025) {
          const capColor = getPeakColor(peak);
          const upperCapY = Math.max(1, Math.min(peakTop - capGap, barTop - capGap - capHeight));
          const lowerCapY = Math.min(
            cssHeight - capHeight - 1,
            Math.max(peakBottom + capGap - capHeight, barBottom + capGap)
          );

          if (peak > 0.65 && !reduced) {
            ctx.fillStyle = peak > 0.85 ? 'rgba(251,113,133,0.32)' : 'rgba(251,191,36,0.28)';
            ctx.fillRect(xCenter - barWidth * 0.65, upperCapY - 1, barWidth * 1.3, capHeight + 2);
            ctx.fillRect(xCenter - barWidth * 0.65, lowerCapY - 1, barWidth * 1.3, capHeight + 2);
          }

          ctx.fillStyle = capColor;
          ctx.beginPath();
          ctx.roundRect(xCenter - barWidth / 2, upperCapY, barWidth, capHeight, 1.25);
          ctx.roundRect(xCenter - barWidth / 2, lowerCapY, barWidth, capHeight, 1.25);
          ctx.fill();
        }
      }

      // Smooth quadratic Bezier peak envelope curve when signal is present
      if ((active || maxPeak > 0.03) && upperPoints.length >= 2) {
        ctx.beginPath();
        ctx.moveTo(upperPoints[0].x, upperPoints[0].y);
        for (let i = 1; i < upperPoints.length; i++) {
          const prev = upperPoints[i - 1];
          const curr = upperPoints[i];
          const mx = (prev.x + curr.x) / 2;
          const my = (prev.y + curr.y) / 2;
          ctx.quadraticCurveTo(prev.x, prev.y, mx, my);
        }
        ctx.lineTo(upperPoints[upperPoints.length - 1].x, upperPoints[upperPoints.length - 1].y);
        ctx.strokeStyle = 'rgba(0, 240, 255, 0.52)';
        ctx.lineWidth = 1.4;
        ctx.stroke();

        ctx.beginPath();
        ctx.moveTo(lowerPoints[0].x, lowerPoints[0].y);
        for (let i = 1; i < lowerPoints.length; i++) {
          const prev = lowerPoints[i - 1];
          const curr = lowerPoints[i];
          const mx = (prev.x + curr.x) / 2;
          const my = (prev.y + curr.y) / 2;
          ctx.quadraticCurveTo(prev.x, prev.y, mx, my);
        }
        ctx.lineTo(lowerPoints[lowerPoints.length - 1].x, lowerPoints[lowerPoints.length - 1].y);
        ctx.strokeStyle = 'rgba(56, 189, 248, 0.36)';
        ctx.lineWidth = 1.2;
        ctx.stroke();
      }

      if (peakReadoutRef.current) {
        peakReadoutRef.current.textContent = `PEAK: ${Math.round(maxPeak * 100)}%`;
      }

      ctx.restore();
      rafId = requestAnimationFrame(drawFrame);
    };

    rafId = requestAnimationFrame(drawFrame);
    return () => cancelAnimationFrame(rafId);
  }, [barCount]);

  return (
    <div
      data-testid="voice-hud-peak-waveform-card"
      className="rounded-xl bg-[#02060F] border border-cyan-500/30 p-3 space-y-2"
    >
      <div className="flex items-center justify-between font-mono-hud text-[10px]">
        <div className="flex items-center gap-1.5 text-slate-300">
          <span
            className={`w-2 h-2 rounded-full ${
              isActive ? 'bg-emerald-400 animate-pulse' : 'bg-slate-600'
            }`}
          />
          <span className="tracking-wider font-bold">
            {isActive ? 'LIVE WAVEFORM • PEAK HOLD' : 'WAVEFORM • STANDBY'}
          </span>
        </div>
        <span ref={peakReadoutRef} className="text-cyan-300 font-bold">
          PEAK: 0%
        </span>
      </div>
      <canvas
        ref={canvasRef}
        data-testid="voice-hud-peak-waveform-canvas"
        aria-label="Real-time audio waveform canvas with peak hold indicator bars"
        className="w-full h-[88px] block"
      />
    </div>
  );
};
