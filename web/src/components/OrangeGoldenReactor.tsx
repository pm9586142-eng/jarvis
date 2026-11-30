import React, { useEffect, useId, useMemo, useRef, useState } from 'react';

export type OrangeReactorState = 'BOOT' | 'IDLE' | 'LISTENING' | 'THINKING' | 'SPEAKING' | 'ERROR';

interface OrangeGoldenReactorProps {
  state?: OrangeReactorState;
  audioLevel?: number;
  size?: number;
  reducedMotion?: boolean;
  onClick?: () => void;
  statusLabel?: string;
}

function polarToCartesian(cx: number, cy: number, r: number, angleDeg: number) {
  const rad = (angleDeg * Math.PI) / 180;
  return {
    x: Number((cx + r * Math.cos(rad)).toFixed(2)),
    y: Number((cy + r * Math.sin(rad)).toFixed(2)),
  };
}

export const OrangeGoldenReactor: React.FC<OrangeGoldenReactorProps> = ({
  state = 'IDLE',
  audioLevel = 0,
  size = 380,
  reducedMotion = false,
  onClick,
  statusLabel,
}) => {
  const uid = useId().replace(/:/g, '');
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const [tabHidden, setTabHidden] = useState(() =>
    typeof document !== 'undefined' ? document.hidden : false
  );

  useEffect(() => {
    if (typeof document === 'undefined') return;
    const onVis = () => setTabHidden(document.hidden);
    document.addEventListener('visibilitychange', onVis);
    return () => document.removeEventListener('visibilitychange', onVis);
  }, []);

  const animationsDisabled = reducedMotion || tabHidden;
  const clampedAudio = Math.max(0, Math.min(1, audioLevel));

  // Fine drifting golden holographic energy particles behind the SVG reactor
  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas || animationsDisabled) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    let rafId = 0;
    const dpr = typeof window !== 'undefined' ? Math.min(window.devicePixelRatio || 1, 2) : 1;
    const dim = 460;
    canvas.width = dim * dpr;
    canvas.height = dim * dpr;
    ctx.scale(dpr, dpr);

    const particles = Array.from({ length: 48 }, (_, i) => ({
      angle: (i / 48) * Math.PI * 2,
      radius: 82 + ((i * 29) % 135),
      speed: (0.002 + (i % 5) * 0.0012) * (i % 2 === 0 ? 1 : -1),
      size: 1 + (i % 3) * 0.75,
      alpha: 0.35 + (i % 4) * 0.16,
    }));

    const render = () => {
      ctx.clearRect(0, 0, dim, dim);
      const center = dim / 2;
      const boost = state === 'SPEAKING' || state === 'LISTENING' ? 1.7 + clampedAudio * 2.2 : 1;

      for (const p of particles) {
        p.angle += p.speed * boost;
        const wobble = Math.sin(p.angle * 3) * (state === 'SPEAKING' ? 6 * clampedAudio : 2);
        const x = center + Math.cos(p.angle) * (p.radius + wobble);
        const y = center + Math.sin(p.angle) * (p.radius + wobble);

        ctx.beginPath();
        ctx.arc(x, y, p.size, 0, Math.PI * 2);
        ctx.fillStyle = `rgba(255, 184, 56, ${Math.min(0.95, p.alpha * (0.85 + clampedAudio * 0.5))})`;
        ctx.shadowBlur = 10;
        ctx.shadowColor = '#FF9500';
        ctx.fill();
      }
      ctx.shadowBlur = 0;
      rafId = window.requestAnimationFrame(render);
    };

    rafId = window.requestAnimationFrame(render);
    return () => window.cancelAnimationFrame(rafId);
  }, [animationsDisabled, state, clampedAudio]);

  const outerTicks = useMemo(() => {
    const cx = 220;
    const cy = 220;
    const items: Array<{ x1: number; y1: number; x2: number; y2: number; major: boolean }> = [];
    for (let i = 0; i < 96; i++) {
      const deg = i * (360 / 96);
      const major = i % 8 === 0;
      const rOuter = 186;
      const rInner = major ? 170 : i % 2 === 0 ? 178 : 181;
      const p1 = polarToCartesian(cx, cy, rOuter, deg);
      const p2 = polarToCartesian(cx, cy, rInner, deg);
      items.push({ x1: p1.x, y1: p1.y, x2: p2.x, y2: p2.y, major });
    }
    return items;
  }, []);

  const scale =
    state === 'SPEAKING' || state === 'LISTENING'
      ? 1 + clampedAudio * 0.065
      : state === 'THINKING'
        ? 1.02
        : 1;

  const spinSpeed =
    state === 'BOOT'
      ? 9
      : state === 'THINKING'
        ? 8
        : state === 'LISTENING'
          ? 12
          : state === 'SPEAKING'
            ? 14
            : 28;

  return (
    <div
      className="relative flex flex-col items-center justify-center select-none"
      style={{ width: size, maxWidth: '88vw' }}
    >
      <div
        className="relative w-full aspect-square flex items-center justify-center transition-transform duration-150"
        style={{
          transform: `scale(${scale})`,
          filter:
            state === 'ERROR'
              ? 'drop-shadow(0 0 34px rgba(255, 82, 82, 0.58))'
              : 'drop-shadow(0 0 42px rgba(255, 149, 0, 0.56))',
        }}
      >
        {/* Background golden particle aura canvas */}
        <canvas
          ref={canvasRef}
          aria-hidden="true"
          className="pointer-events-none absolute inset-[-6%] w-[112%] h-[112%]"
        />

        <svg
          viewBox="0 0 440 440"
          className="w-full h-full overflow-visible"
          role="img"
          aria-label={`AM AI Golden Holographic Reactor — ${state}`}
        >
          <defs>
            <radialGradient id={`goldAura-${uid}`} cx="50%" cy="50%" r="50%">
              <stop offset="0%" stopColor="#FFE08A" stopOpacity="0.48" />
              <stop offset="45%" stopColor="#FF9500" stopOpacity="0.22" />
              <stop offset="80%" stopColor="#FF5500" stopOpacity="0.06" />
              <stop offset="100%" stopColor="#000000" stopOpacity="0" />
            </radialGradient>
            <radialGradient id={`goldCore-${uid}`} cx="50%" cy="50%" r="50%">
              <stop offset="0%" stopColor="#FFF2C2" stopOpacity="0.45" />
              <stop offset="50%" stopColor="#3B1D00" stopOpacity="0.88" />
              <stop offset="100%" stopColor="#080400" stopOpacity="0.98" />
            </radialGradient>
          </defs>

          {/* Soft deep amber-golden volumetric halo */}
          <circle cx="220" cy="220" r="216" fill={`url(#goldAura-${uid})`} />

          {/* Outer hairline ring + calibration ticks */}
          <g
            style={{
              transformOrigin: '220px 220px',
              animation: animationsDisabled ? 'none' : `am-spin-slow ${spinSpeed}s linear infinite`,
            }}
          >
            <circle
              cx="220"
              cy="220"
              r="192"
              fill="none"
              stroke="#FFB020"
              strokeOpacity="0.32"
              strokeWidth="1.2"
              strokeDasharray="60 18 18 18"
            />
            {outerTicks.map((t, idx) => (
              <line
                key={idx}
                x1={t.x1}
                y1={t.y1}
                x2={t.x2}
                y2={t.y2}
                stroke={t.major ? '#FFD166' : '#FF8C00'}
                strokeOpacity={t.major ? 0.92 : 0.45}
                strokeWidth={t.major ? 2.1 : 1.1}
              />
            ))}
          </g>

          {/* Counter-rotating segmented golden HUD ring */}
          <g
            style={{
              transformOrigin: '220px 220px',
              animation: animationsDisabled
                ? 'none'
                : `am-spin-reverse ${Math.round(spinSpeed * 0.7)}s linear infinite`,
            }}
          >
            <circle
              cx="220"
              cy="220"
              r="152"
              fill="none"
              stroke="#FF9500"
              strokeOpacity="0.82"
              strokeWidth="3.4"
              strokeDasharray="72 16 24 16 42 16"
            />
            <circle
              cx="220"
              cy="220"
              r="140"
              fill="none"
              stroke="#FFE08A"
              strokeOpacity="0.52"
              strokeWidth="1.3"
              strokeDasharray="10 8"
            />
          </g>

          {/* Tilted 3D holographic orbital ellipses */}
          <g opacity={state === 'IDLE' ? 0.68 : 0.92}>
            <ellipse
              cx="220"
              cy="220"
              rx="184"
              ry="64"
              fill="none"
              stroke="#FFB020"
              strokeOpacity="0.46"
              strokeWidth="1.3"
              transform="rotate(-24 220 220)"
            />
            <ellipse
              cx="220"
              cy="220"
              rx="184"
              ry="64"
              fill="none"
              stroke="#FF7A00"
              strokeOpacity="0.42"
              strokeWidth="1.2"
              strokeDasharray="16 10"
              transform="rotate(24 220 220)"
            />
          </g>

          {/* Inner rotating golden energy polygon */}
          <g
            style={{
              transformOrigin: '220px 220px',
              animation: animationsDisabled
                ? 'none'
                : `am-spin-slow ${Math.round(spinSpeed * 0.55)}s linear infinite`,
            }}
          >
            <circle
              cx="220"
              cy="220"
              r="112"
              fill="none"
              stroke="#FFD166"
              strokeOpacity="0.72"
              strokeWidth="2.4"
              strokeDasharray="36 12"
            />
            <polygon
              points="220,124 303,172 303,268 220,316 137,268 137,172"
              fill="none"
              stroke="#FF9500"
              strokeOpacity="0.52"
              strokeWidth="1.4"
            />
          </g>

          {/* Central Glowing Core Medallion */}
          <circle
            cx="220"
            cy="220"
            r="74"
            fill={`url(#goldCore-${uid})`}
            stroke="#FFB020"
            strokeWidth="3"
            strokeOpacity="0.95"
          />
          <circle
            cx="220"
            cy="220"
            r="64"
            fill="none"
            stroke="#FFE08A"
            strokeOpacity="0.65"
            strokeWidth="1.2"
            strokeDasharray="6 4"
          />
        </svg>

        {/* Central Interactive Core Label */}
        <button
          type="button"
          onClick={onClick}
          data-testid="golden-reactor-core-btn"
          aria-label="AM AI Golden Holographic Reactor Core"
          className="absolute w-[34%] h-[34%] rounded-full flex flex-col items-center justify-center bg-transparent border-0 cursor-pointer focus-visible:outline-none hover:scale-105 transition-transform"
        >
          <span className="font-display text-3xl sm:text-4xl font-black tracking-[0.18em] text-[#FFF3D1] drop-shadow-[0_0_22px_rgba(255,176,32,0.95)] leading-none">
            AM
          </span>
          <span className="font-display text-xs sm:text-sm font-black tracking-[0.3em] text-[#FFB020] mt-1 drop-shadow-[0_0_12px_rgba(255,149,0,0.9)]">
            AI
          </span>
        </button>
      </div>

      {statusLabel && (
        <div className="mt-2 inline-flex items-center gap-2 px-3.5 py-1 rounded-full bg-amber-500/10 border border-amber-400/35">
          <span
            className={`w-2 h-2 rounded-full bg-[#FFB020] ${
              !animationsDisabled ? 'animate-pulse' : ''
            }`}
          />
          <span className="font-mono-hud text-[11px] tracking-[0.2em] text-amber-200 uppercase">
            {statusLabel}
          </span>
        </div>
      )}
    </div>
  );
};
