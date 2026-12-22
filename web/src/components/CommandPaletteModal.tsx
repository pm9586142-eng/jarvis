import React, { useEffect, useMemo, useRef, useState } from 'react';
import { AnimatePresence, motion } from 'framer-motion';
import {
  Activity,
  Bot,
  Brain,
  Clock,
  Command,
  Cpu,
  Globe,
  Home,
  ListTodo,
  MessageCircle,
  MessageSquare,
  Mic,
  Palette,
  PlayCircle,
  Search,
  Settings,
  Shield,
  Sparkles,
  X,
} from 'lucide-react';
import { ScreenId, SignatureProtocolId } from '../types/jarvis';
import { HOLO_SCHEMES, HoloSchemeId, useHoloScheme } from './HoloSchemeSwitcher';

export interface CommandPaletteAction {
  id: string;
  label: string;
  description: string;
  category: 'NAVIGATE' | 'THEME' | 'CORE' | 'PROTOCOL';
  keywords?: string;
  icon: React.ComponentType<{ className?: string }>;
  accentHex?: string;
  run: () => void;
}

interface CommandPaletteModalProps {
  isOpen: boolean;
  onClose: () => void;
  reducedMotion?: boolean;
  onNavigate: (screen: ScreenId) => void;
  onActivateVoice?: () => void;
  onRunProtocol?: (protocol: SignatureProtocolId) => void;
  onToggleHudPanels?: () => void;
  onSelectCoreMode?: (mode: 'arc_reactor' | 'hologram_3d') => void;
  onStartFocusTimer?: () => void;
  onSyncHudThemePreset?: (scheme: HoloSchemeId) => void;
}

export const CommandPaletteModal: React.FC<CommandPaletteModalProps> = ({
  isOpen,
  onClose,
  reducedMotion = false,
  onNavigate,
  onActivateVoice,
  onRunProtocol,
  onToggleHudPanels,
  onSelectCoreMode,
  onStartFocusTimer,
  onSyncHudThemePreset,
}) => {
  const [query, setQuery] = useState('');
  const [selectedIndex, setSelectedIndex] = useState(0);
  const inputRef = useRef<HTMLInputElement | null>(null);
  const [, setHoloScheme] = useHoloScheme();

  const actions = useMemo<CommandPaletteAction[]>(() => {
    const items: CommandPaletteAction[] = [
      {
        id: 'nav-home',
        label: 'Go to Command Dashboard',
        description: 'Return to AM AI central HUD',
        category: 'NAVIGATE',
        keywords: 'home dashboard main cosmic',
        icon: Home,
        run: () => onNavigate('dashboard'),
      },
      {
        id: 'nav-chat',
        label: 'Open AI Chat',
        description: 'Start a neural conversation',
        category: 'NAVIGATE',
        keywords: 'chat message ask prompt',
        icon: MessageSquare,
        run: () => onNavigate('chat'),
      },
      {
        id: 'nav-voice',
        label: 'Open Voice Assistant',
        description: 'Full voice HUD and live transcript',
        category: 'NAVIGATE',
        keywords: 'voice mic talk speak',
        icon: Mic,
        run: () => onNavigate('voice'),
      },
      {
        id: 'nav-messages',
        label: 'Open AM AI Messages',
        description: 'Check message threads and inbox',
        category: 'NAVIGATE',
        keywords: 'messages inbox sms',
        icon: MessageCircle,
        run: () => onNavigate('messages'),
      },
      {
        id: 'nav-player',
        label: 'Open AM Player',
        description: 'YouTube & media playback console',
        category: 'NAVIGATE',
        keywords: 'music video youtube media player',
        icon: PlayCircle,
        run: () => onNavigate('media_control'),
      },
      {
        id: 'nav-memory',
        label: 'Open Memory Vault',
        description: 'Inspect stored directives and context',
        category: 'NAVIGATE',
        keywords: 'memory vault directives brain',
        icon: Brain,
        run: () => onNavigate('memory'),
      },
      {
        id: 'nav-tasks',
        label: 'Open Tasks & Notes',
        description: 'Manage missions and quick notes',
        category: 'NAVIGATE',
        keywords: 'tasks notes todo planner mission',
        icon: ListTodo,
        run: () => onNavigate('productivity'),
      },
      {
        id: 'nav-agents',
        label: 'Open Agents & Workflows',
        description: 'Coordinate autonomous agents',
        category: 'NAVIGATE',
        keywords: 'agent workflow multi automation',
        icon: Bot,
        run: () => onNavigate('multi_agent'),
      },
      {
        id: 'nav-telemetry',
        label: 'Open Telemetry & CLI',
        description: 'Browser diagnostics and live logs',
        category: 'NAVIGATE',
        keywords: 'telemetry cli stats system monitor',
        icon: Activity,
        run: () => onNavigate('telemetry'),
      },
      {
        id: 'nav-security',
        label: 'Open Security Audit',
        description: 'Inspect DEFCON level and audit logs',
        category: 'NAVIGATE',
        keywords: 'security defcon audit logs shield',
        icon: Shield,
        run: () => onNavigate('security'),
      },
      {
        id: 'nav-settings',
        label: 'Open Settings',
        description: 'Configure engines, themes, and voice',
        category: 'NAVIGATE',
        keywords: 'settings config preferences theme',
        icon: Settings,
        run: () => onNavigate('settings'),
      },
    ];

    for (const scheme of HOLO_SCHEMES) {
      items.push({
        id: `theme-${scheme.id}`,
        label: `Theme: ${scheme.label}`,
        description: scheme.description,
        category: 'THEME',
        keywords: `color theme palette hologram ${scheme.id} ${scheme.label}`,
        icon: Palette,
        accentHex: scheme.primaryHex,
        run: () => {
          setHoloScheme(scheme.id);
          onSyncHudThemePreset?.(scheme.id);
        },
      });
    }

    if (onActivateVoice) {
      items.push({
        id: 'core-voice',
        label: 'Activate Voice Now',
        description: 'Start listening with AM AI microphone',
        category: 'CORE',
        keywords: 'listen microphone talk hey am',
        icon: Mic,
        run: onActivateVoice,
      });
    }

    if (onSelectCoreMode) {
      items.push(
        {
          id: 'core-arc',
          label: 'Core Visual: Arc Reactor',
          description: 'Switch centerpiece to 2D holographic reactor',
          category: 'CORE',
          keywords: 'reactor 2d core svg',
          icon: Cpu,
          run: () => onSelectCoreMode('arc_reactor'),
        },
        {
          id: 'core-3d',
          label: 'Core Visual: 3D Hologram Sphere',
          description: 'Switch centerpiece to interactive WebGL sphere',
          category: 'CORE',
          keywords: '3d sphere webgl hologram globe',
          icon: Globe,
          run: () => onSelectCoreMode('hologram_3d'),
        }
      );
    }

    if (onToggleHudPanels) {
      items.push({
        id: 'core-hud-panels',
        label: 'Toggle HUD Telemetry Panels',
        description: 'Show or hide the 4 live telemetry cards',
        category: 'CORE',
        keywords: 'hud panels telemetry toggle show hide',
        icon: Activity,
        run: onToggleHudPanels,
      });
    }

    if (onStartFocusTimer) {
      items.push({
        id: 'core-focus-timer',
        label: 'Start 10-Minute Focus Timer',
        description: 'Lock in with the dashboard countdown',
        category: 'CORE',
        keywords: 'focus timer pomodoro 10m',
        icon: Clock,
        run: onStartFocusTimer,
      });
    }

    if (onRunProtocol) {
      items.push(
        {
          id: 'proto-morning',
          label: 'Run Good Morning Protocol',
          description: 'Morning greeting and briefing sequence',
          category: 'PROTOCOL',
          keywords: 'protocol morning briefing',
          icon: Sparkles,
          run: () => onRunProtocol('GOOD_MORNING'),
        },
        {
          id: 'proto-diagnostics',
          label: 'Run System Diagnostics',
          description: 'Check subsystem connectivity and status',
          category: 'PROTOCOL',
          keywords: 'protocol diagnostics check health',
          icon: Activity,
          run: () => onRunProtocol('DIAGNOSTICS'),
        },
        {
          id: 'proto-standby',
          label: 'Engage Standby Mode',
          description: 'Quiet low-activity standby state',
          category: 'PROTOCOL',
          keywords: 'protocol standby sleep quiet',
          icon: Cpu,
          run: () => onRunProtocol('STANDBY'),
        }
      );
    }

    return items;
  }, [
    onNavigate,
    onActivateVoice,
    onRunProtocol,
    onToggleHudPanels,
    onSelectCoreMode,
    onStartFocusTimer,
    onSyncHudThemePreset,
    setHoloScheme,
  ]);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return actions;
    return actions.filter((a) =>
      `${a.label} ${a.description} ${a.category} ${a.keywords || ''}`.toLowerCase().includes(q)
    );
  }, [actions, query]);

  useEffect(() => {
    if (isOpen) {
      setQuery('');
      setSelectedIndex(0);
      window.setTimeout(() => inputRef.current?.focus(), 30);
    }
  }, [isOpen]);

  useEffect(() => {
    setSelectedIndex(0);
  }, [query]);

  useEffect(() => {
    if (!isOpen) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        e.preventDefault();
        onClose();
      } else if (e.key === 'ArrowDown') {
        e.preventDefault();
        setSelectedIndex((prev) => (filtered.length === 0 ? 0 : (prev + 1) % filtered.length));
      } else if (e.key === 'ArrowUp') {
        e.preventDefault();
        setSelectedIndex((prev) =>
          filtered.length === 0 ? 0 : (prev - 1 + filtered.length) % filtered.length
        );
      } else if (e.key === 'Enter' && filtered[selectedIndex]) {
        e.preventDefault();
        filtered[selectedIndex].run();
        onClose();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [isOpen, filtered, selectedIndex, onClose]);

  return (
    <AnimatePresence>
      {isOpen && (
        <motion.div
          role="dialog"
          aria-modal="true"
          aria-label="AM AI Command Palette"
          data-testid="command-palette-modal"
          initial={reducedMotion ? false : { opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          transition={{ duration: reducedMotion ? 0 : 0.16 }}
          onClick={onClose}
          className="fixed inset-0 z-[70] bg-black/75 backdrop-blur-sm flex items-start justify-center pt-[12vh] px-4"
        >
          <motion.div
            initial={reducedMotion ? false : { opacity: 0, scale: 0.96, y: -12 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={reducedMotion ? { opacity: 0 } : { opacity: 0, scale: 0.97, y: -8 }}
            transition={{ duration: reducedMotion ? 0 : 0.2, ease: [0.16, 1, 0.3, 1] }}
            onClick={(e) => e.stopPropagation()}
            className="w-full max-w-xl rounded-2xl hud-corner-brackets bg-[#061224]/95 backdrop-blur-xl overflow-hidden shadow-[0_24px_64px_rgba(0,0,0,0.85)]"
            style={{
              border: '1px solid rgba(var(--accent-rgb), 0.48)',
              boxShadow:
                '0 24px 64px rgba(0,0,0,0.85), 0 0 36px rgba(var(--accent-rgb), 0.2)',
            }}
          >
            <div className="flex items-center gap-2.5 px-4 py-3 border-b border-cyan-500/20">
              <Search className="w-4 h-4 text-[#00E5FF] shrink-0" />
              <input
                ref={inputRef}
                type="text"
                data-testid="command-palette-input"
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Type a command, screen, theme, or protocol..."
                aria-label="Search commands"
                className="flex-1 bg-transparent text-sm text-slate-100 placeholder:text-slate-400 focus:outline-none"
              />
              <kbd className="hidden sm:inline-flex items-center gap-1 px-1.5 py-0.5 rounded bg-slate-900 border border-slate-700 font-mono-hud text-[9px] text-slate-400">
                ESC
              </kbd>
              <button
                type="button"
                onClick={onClose}
                aria-label="Close command palette"
                className="min-w-[36px] min-h-[36px] rounded-lg flex items-center justify-center text-slate-400 hover:text-white cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="max-h-[54vh] overflow-y-auto p-2 space-y-1">
              {filtered.length === 0 ? (
                <p className="text-center font-mono-hud text-xs text-slate-400 py-8">
                  No matching commands for “{query}”.
                </p>
              ) : (
                filtered.map((action, idx) => {
                  const Icon = action.icon;
                  const active = idx === selectedIndex;
                  return (
                    <button
                      key={action.id}
                      type="button"
                      data-testid={`command-palette-item-${action.id}`}
                      onMouseEnter={() => setSelectedIndex(idx)}
                      onClick={() => {
                        action.run();
                        onClose();
                      }}
                      className={`w-full min-h-[46px] px-3 py-2 rounded-xl flex items-center gap-3 text-left transition-colors cursor-pointer ${
                        active
                          ? 'bg-cyan-500/18 border border-cyan-400/50 text-white'
                          : 'border border-transparent text-slate-200 hover:bg-slate-800/50'
                      }`}
                    >
                      <span
                        className="w-8 h-8 rounded-lg flex items-center justify-center bg-[#040B17] border border-cyan-500/25 shrink-0 text-[#00E5FF]"
                        style={
                          action.accentHex
                            ? { borderColor: action.accentHex, color: action.accentHex }
                            : undefined
                        }
                      >
                        <Icon className="w-4 h-4" />
                      </span>
                      <div className="min-w-0 flex-1">
                        <p className="text-xs sm:text-sm font-medium truncate">{action.label}</p>
                        <p className="font-mono-hud text-[10px] text-slate-400 truncate">
                          {action.description}
                        </p>
                      </div>
                      <span className="font-mono-hud text-[9px] px-1.5 py-0.5 rounded bg-slate-900/90 border border-slate-700/80 text-cyan-200 shrink-0">
                        {action.category}
                      </span>
                    </button>
                  );
                })
              )}
            </div>

            <div className="px-4 py-2 border-t border-cyan-500/15 bg-[#040B17]/80 flex items-center justify-between font-mono-hud text-[9px] text-slate-400">
              <span className="inline-flex items-center gap-1.5">
                <Command className="w-3 h-3 text-[#00E5FF]" />
                <span>AM AI Quick Command Palette</span>
              </span>
              <span>↑↓ Navigate • Enter Run • Esc Close</span>
            </div>
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>
  );
};
