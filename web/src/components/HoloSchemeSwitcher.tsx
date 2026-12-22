import React, { useEffect, useState } from 'react';
import { motion } from 'framer-motion';

export type HoloSchemeId = 'classic_cyan' | 'stark_gold' | 'deep_obsidian';

export interface HoloSchemeMeta {
  id: HoloSchemeId;
  label: string;
  shortLabel: string;
  primaryHex: string;
  secondaryHex: string;
  glowRgba: string;
  bgHex: string;
  description: string;
}

export const HOLO_SCHEME_STORAGE_KEY = 'am_ai_holo_scheme_v1';
export const HOLO_SCHEME_EVENT = 'am-holo-scheme-change';

export const HOLO_SCHEMES: HoloSchemeMeta[] = [
  {
    id: 'classic_cyan',
    label: 'Classic Cyan',
    shortLabel: 'Cyan',
    primaryHex: '#00E5FF',
    secondaryHex: '#2F8BFF',
    glowRgba: 'rgba(0, 229, 255, 0.45)',
    bgHex: '#02050B',
    description: 'Deep navy cockpit with electric cyan holograms',
  },
  {
    id: 'stark_gold',
    label: 'Stark Gold',
    shortLabel: 'Gold',
    primaryHex: '#FFB020',
    secondaryHex: '#F59E0B',
    glowRgba: 'rgba(255, 176, 32, 0.48)',
    bgHex: '#090602',
    description: 'Warm amber-gold holographic armor HUD',
  },
  {
    id: 'deep_obsidian',
    label: 'Deep Obsidian',
    shortLabel: 'Obsidian',
    primaryHex: '#CBD5E1',
    secondaryHex: '#38BDF8',
    glowRgba: 'rgba(148, 163, 184, 0.42)',
    bgHex: '#030407',
    description: 'Stealth matte obsidian with ice-platinum rims',
  },
];

export function getHoloSchemeMeta(id: HoloSchemeId): HoloSchemeMeta {
  return HOLO_SCHEMES.find((s) => s.id === id) ?? HOLO_SCHEMES[0];
}

export function readStoredHoloScheme(): HoloSchemeId {
  if (typeof window === 'undefined') return 'classic_cyan';
  try {
    const saved = window.localStorage.getItem(HOLO_SCHEME_STORAGE_KEY);
    if (saved === 'classic_cyan' || saved === 'stark_gold' || saved === 'deep_obsidian') {
      return saved;
    }
  } catch {
    // Ignore storage access restrictions
  }
  return 'classic_cyan';
}

export function applyHoloScheme(scheme: HoloSchemeId): void {
  if (typeof document !== 'undefined') {
    document.documentElement.setAttribute('data-holo-scheme', scheme);
  }
  if (typeof window !== 'undefined') {
    try {
      window.localStorage.setItem(HOLO_SCHEME_STORAGE_KEY, scheme);
    } catch {
      // Ignore storage access restrictions
    }
    window.dispatchEvent(new CustomEvent<HoloSchemeId>(HOLO_SCHEME_EVENT, { detail: scheme }));
  }
}

export function useHoloScheme(): [HoloSchemeId, (next: HoloSchemeId) => void] {
  const [scheme, setScheme] = useState<HoloSchemeId>(() => readStoredHoloScheme());

  useEffect(() => {
    if (typeof document !== 'undefined' && !document.documentElement.getAttribute('data-holo-scheme')) {
      document.documentElement.setAttribute('data-holo-scheme', scheme);
    }
    const onSchemeChange = (evt: Event) => {
      const detail = (evt as CustomEvent<HoloSchemeId>).detail;
      if (detail === 'classic_cyan' || detail === 'stark_gold' || detail === 'deep_obsidian') {
        setScheme(detail);
      }
    };
    const onStorage = (evt: StorageEvent) => {
      if (evt.key === HOLO_SCHEME_STORAGE_KEY) {
        setScheme(readStoredHoloScheme());
      }
    };
    window.addEventListener(HOLO_SCHEME_EVENT, onSchemeChange);
    window.addEventListener('storage', onStorage);
    return () => {
      window.removeEventListener(HOLO_SCHEME_EVENT, onSchemeChange);
      window.removeEventListener('storage', onStorage);
    };
  }, [scheme]);

  const updateScheme = (next: HoloSchemeId) => {
    setScheme(next);
    applyHoloScheme(next);
  };

  return [scheme, updateScheme];
}

interface HoloSchemeSwitcherProps {
  compact?: boolean;
  reducedMotion?: boolean;
  layoutScope?: string;
  className?: string;
  onSelectScheme?: (scheme: HoloSchemeId) => void;
}

export const HoloSchemeSwitcher: React.FC<HoloSchemeSwitcherProps> = ({
  compact = false,
  reducedMotion = false,
  layoutScope = 'default',
  className = '',
  onSelectScheme,
}) => {
  const [activeScheme, setActiveScheme] = useHoloScheme();

  return (
    <div
      role="radiogroup"
      aria-label="Holographic color scheme"
      data-testid={compact ? 'header-holo-scheme-switcher' : 'holo-scheme-switcher'}
      className={`inline-flex items-center gap-1 p-1 rounded-full bg-[#061121]/85 border backdrop-blur-md ${className}`}
      style={{ borderColor: 'rgba(var(--accent-rgb), 0.32)' }}
    >
      {HOLO_SCHEMES.map((scheme) => {
        const isActive = activeScheme === scheme.id;
        return (
          <button
            key={scheme.id}
            type="button"
            role="radio"
            aria-checked={isActive}
            aria-label={`Switch holographic theme to ${scheme.label}`}
            title={scheme.description}
            data-testid={`holo-scheme-${scheme.id}`}
            onClick={() => {
              setActiveScheme(scheme.id);
              onSelectScheme?.(scheme.id);
            }}
            className={`relative min-h-[32px] ${
              compact ? 'px-2 py-1' : 'px-3 py-1'
            } rounded-full inline-flex items-center gap-1.5 font-mono-hud text-[10px] font-bold tracking-wider transition-colors cursor-pointer whitespace-nowrap`}
            style={{
              color: isActive ? scheme.bgHex : 'rgba(226, 232, 240, 0.82)',
            }}
          >
            {isActive && (
              <motion.span
                layoutId={`holoSchemeActivePill-${layoutScope}`}
                aria-hidden="true"
                transition={
                  reducedMotion
                    ? { duration: 0 }
                    : { type: 'spring', stiffness: 400, damping: 32 }
                }
                className="pointer-events-none absolute inset-0 rounded-full"
                style={{
                  backgroundColor: scheme.primaryHex,
                  boxShadow: `0 0 16px ${scheme.glowRgba}`,
                }}
              />
            )}
            <span
              aria-hidden="true"
              className="relative z-10 w-2.5 h-2.5 rounded-full border border-white/40 shrink-0"
              style={{
                backgroundColor: scheme.id === 'deep_obsidian' ? '#0B0F17' : scheme.primaryHex,
                boxShadow:
                  scheme.id === 'deep_obsidian'
                    ? 'inset 0 0 0 1.5px #CBD5E1, 0 0 6px rgba(203,213,225,0.65)'
                    : isActive
                      ? '0 0 0 1px rgba(2,5,11,0.35)'
                      : `0 0 8px ${scheme.glowRgba}`,
              }}
            />
            <span className="relative z-10">
              {compact ? scheme.shortLabel : scheme.label}
            </span>
          </button>
        );
      })}
    </div>
  );
};
