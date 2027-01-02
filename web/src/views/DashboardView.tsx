import React, { useEffect, useMemo, useRef, useState } from 'react';
import { AnimatePresence, motion } from 'framer-motion';
import {
  Activity,
  ArrowRight,
  Bot,
  Brain,
  Calendar,
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  Circle,
  Clock,
  Code2,
  Command,
  Cpu,
  Database,
  Eye,
  FileText,
  Globe,
  ListTodo,
  Menu,
  MessageSquare,
  Mic,
  Palette,
  Paperclip,
  Play,
  PlayCircle,
  Plus,
  Search,
  Send,
  Settings,
  Shield,
  Smartphone,
  Sparkles,
  Square,
  User,
  Volume2,
  X,
  Zap,
} from 'lucide-react';
import {
  getTimeGreeting,
} from '../services/dailySummary';
import { AMReactor, AMReactorState, AMReactorSubsystemArc } from '../components/AMReactor';
import { CommandCenterBottomBar } from '../components/CommandCenterBottomBar';
import { CommandCenterQuickActionBar } from '../components/CommandCenterQuickActionBar';
import {
  LiveIntelligenceFeedPanel,
  LlmStatusPanel,
  MemoryInsightsPanel,
  MissionTimelinePanel,
  SystemMonitorPanel,
} from '../components/CommandCenterPanels';
import { CommandPaletteModal } from '../components/CommandPaletteModal';
import { DashboardLayoutMode } from '../components/HeaderHud';
import {
  HOLO_SCHEMES,
  HoloSchemeSwitcher,
  getHoloSchemeMeta,
  useHoloScheme,
} from '../components/HoloSchemeSwitcher';
import { HologramSphere3D } from '../components/HologramSphere3D';
import { QuantumCoreCanvas } from '../components/QuantumCoreCanvas';
import type { PendingChatAttachment } from './ChatView';
import { openApprovedWebsiteSafely } from '../services/automation';
import { formatJoinedDate } from '../services/authClient';
import { DEFAULT_QUICK_ACTIONS } from '../services/storage';
import {
  ActiveEngineAttribution,
  AgentCollaborationLog,
  AgentId,
  AmAiUserProfile,
  BrowserTelemetry,
  CenterCoreVisualMode,
  ChatSession,
  ConnectionState,
  CustomAgent,
  DailyBriefingData,
  MemoryItem,
  NoteItem,
  QuickActionItem,
  ScreenId,
  SecurityLogItem,
  SecurityReport,
  SignatureProtocolId,
  StartupSummaryStatus,
  SystemEventEntry,
  TaskItem,
} from '../types/jarvis';

export type { SignatureProtocolId };

const MAX_DASHBOARD_ATTACHMENT_BYTES = 4 * 1024 * 1024;

function isTextLikeAttachment(file: File): boolean {
  const mime = (file.type || '').toLowerCase();
  const name = file.name.toLowerCase();
  return (
    mime.startsWith('text/') ||
    mime === 'application/json' ||
    /\.(txt|md|markdown|csv|json|log|yaml|yml)$/i.test(name)
  );
}

interface DashboardViewProps {
  telemetry: BrowserTelemetry;
  securityReport: SecurityReport;
  connectionState: ConnectionState;
  layoutMode: DashboardLayoutMode;
  classicMode?: boolean;
  centerCoreVisualMode?: CenterCoreVisualMode;
  onChangeCenterCoreVisualMode?: (mode: CenterCoreVisualMode) => void;
  isListening: boolean;
  isSpeaking: boolean;
  isThinking: boolean;
  audioLevel: number;
  transcript: string;
  voiceError: string | null;
  speechRecognitionSupported: boolean;
  reducedMotion: boolean;
  powerSaving: boolean;
  telemetryIntervalMs: number;
  dailyBriefing: DailyBriefingData | null;
  briefingLoading: boolean;
  spokenDailySummary: string;
  startupSummaryStatus: StartupSummaryStatus;
  startupSummaryDismissed: boolean;
  autoSpeakDailySummary: boolean;
  isSpeechPaused: boolean;
  memories: MemoryItem[];
  notes?: NoteItem[];
  sessions: ChatSession[];
  tasks: TaskItem[];
  securityLogs: SecurityLogItem[];
  collaborationLogs: AgentCollaborationLog[];
  customAgents: CustomAgent[];
  systemEvents?: SystemEventEntry[];
  activeEngine?: ActiveEngineAttribution;
  localModelReady?: boolean;
  pendingSyncCount?: number;
  mediaPlayingTitle?: string | null;
  isMediaPlaying?: boolean;
  weatherCity?: string;
  language?: string;
  phoneConnected?: boolean;
  onOpenPhonePanel?: () => void;
  onOpenMobileMenu?: () => void;
  onUpdateWeatherCity?: (city: string) => void;
  onTogglePowerSaving: () => void;
  onToggleClassicMode?: () => void;
  onRunProtocol?: (protocol: SignatureProtocolId) => void;
  onSyncNow?: () => void;
  onLockGate?: () => void;
  onSubmitCommand?: (rawText: string, attachment?: PendingChatAttachment) => void;
  onMediaPlayPause?: () => void;
  onMediaNext?: () => void;
  onMediaPrev?: () => void;
  onRefreshBriefing: () => void;
  onSpeakBriefing: (text?: string) => void;
  onPauseBriefing: () => void;
  onResumeBriefing: () => void;
  onDismissStartupSummary: () => void;
  onToggleAutoSpeakDailySummary: () => void;
  onTalkToJarvis: () => void;
  onStopListening: () => void;
  onStopSpeaking: () => void;
  onNavigate: (
    screen: ScreenId,
    options?: {
      navKey?: string;
      productivityFilter?: 'ALL' | 'PENDING' | 'COMPLETED';
      productivityTab?: 'all' | 'tasks' | 'notes';
      mediaSection?: 'youtube' | 'browser';
      openSessionsDrawer?: boolean;
    }
  ) => void;
  onSelectAgentAndChat: (agentId: AgentId, enableWebSearch?: boolean) => void;
  onAddQuickTask: (title: string, priority: TaskItem['priority']) => void;
  onToggleTask: (id: string) => void;
  onRunWorkflow: () => void;
  quickActions?: QuickActionItem[];
  onUpdateQuickActions?: (next: QuickActionItem[]) => void;
  currentUser?: AmAiUserProfile | null;
  onOpenAuthModal?: () => void;
  onLogout?: () => Promise<void> | void;
}

export const DashboardView: React.FC<DashboardViewProps> = ({
  telemetry,
  securityReport,
  connectionState,
  layoutMode,
  classicMode = false,
  centerCoreVisualMode = 'arc_reactor',
  onChangeCenterCoreVisualMode,
  isListening,
  isSpeaking,
  isThinking,
  audioLevel,
  transcript,
  voiceError,
  speechRecognitionSupported,
  reducedMotion,
  powerSaving,
  dailyBriefing,
  briefingLoading,
  spokenDailySummary,
  startupSummaryStatus,
  startupSummaryDismissed,
  isSpeechPaused,
  memories,
  sessions,
  tasks,
  securityLogs,
  collaborationLogs,
  customAgents,
  activeEngine = 'Cloud AI',
  localModelReady = false,
  mediaPlayingTitle = null,
  isMediaPlaying = false,
  language = 'EN',
  phoneConnected = false,
  onOpenPhonePanel,
  onOpenMobileMenu,
  onToggleClassicMode,
  onRunProtocol,
  onSubmitCommand,
  onMediaPlayPause,
  onMediaNext,
  onMediaPrev,
  onSpeakBriefing,
  onDismissStartupSummary,
  onTalkToJarvis,
  onStopListening,
  onStopSpeaking,
  onNavigate,
  onSelectAgentAndChat,
  onAddQuickTask,
  onToggleTask,
  onRunWorkflow,
  quickActions,
  onUpdateQuickActions,
  currentUser = null,
  onOpenAuthModal,
  onLogout,
}) => {
  const [now, setNow] = useState(() => new Date());
  const [localCenterVisual, setLocalCenterVisual] = useState<CenterCoreVisualMode>(centerCoreVisualMode);
  const [localQuickActions, setLocalQuickActions] = useState<QuickActionItem[]>(DEFAULT_QUICK_ACTIONS);
  const [commandInput, setCommandInput] = useState('');
  const [pendingAttachment, setPendingAttachment] = useState<PendingChatAttachment | null>(null);
  const [attachmentError, setAttachmentError] = useState<string | null>(null);
  const [showProfileModal, setShowProfileModal] = useState(false);
  const [showHudPanels, setShowHudPanels] = useState(true);
  const [paletteOpen, setPaletteOpen] = useState(false);
  const [mobileSchemeOpen, setMobileSchemeOpen] = useState(false);
  const [holoScheme, setHoloScheme] = useHoloScheme();
  const activeHoloMeta = getHoloSchemeMeta(holoScheme);
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const [focusActive, setFocusActive] = useState(false);
  const [focusSecondsLeft, setFocusSecondsLeft] = useState(600);
  const [actionToast, setActionToast] = useState<string | null>(null);

  useEffect(() => {
    if (classicMode) return;
    const handleKeyDown = (e: KeyboardEvent) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        setMobileSchemeOpen(false);
        setPaletteOpen((v) => !v);
      } else if (e.key === 'Escape' && mobileSchemeOpen) {
        setMobileSchemeOpen(false);
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [classicMode, mobileSchemeOpen]);

  const resolvedQuickActions = quickActions ?? localQuickActions;
  const handleQuickActionsChange = (next: QuickActionItem[]) => {
    if (onUpdateQuickActions) {
      onUpdateQuickActions(next);
    } else {
      setLocalQuickActions(next);
    }
  };

  const showQuickToast = (msg: string) => {
    setActionToast(msg);
    window.setTimeout(() => {
      setActionToast((curr) => (curr === msg ? null : curr));
    }, 3800);
  };

  const handleExecuteQuickAction = (action: QuickActionItem) => {
    if (action.type === 'PROTOCOL') {
      const protoId = action.value.trim().toUpperCase() as SignatureProtocolId;
      if (protoId === 'FOCUS') {
        triggerFocusTimer();
        return;
      }
      if (onRunProtocol) {
        onRunProtocol(protoId);
      }
      const msg =
        protoId === 'GOOD_MORNING'
          ? 'Good Morning Protocol initiated'
          : protoId === 'MUSIC'
            ? 'Music Mode activated'
            : protoId === 'DIAGNOSTICS'
              ? 'Running System Diagnostics…'
              : protoId === 'STANDBY'
                ? 'Standby Mode engaged'
                : `Protocol executed: ${action.label}`;
      showQuickToast(msg);
      return;
    }
    if (action.type === 'WEBSITE') {
      const res = openApprovedWebsiteSafely(action.value);
      if (res.opened) {
        showQuickToast(`Opened ${action.label} in a new tab`);
      } else if (res.error) {
        showQuickToast(res.error);
      }
      return;
    }
    if (action.type === 'NAVIGATE') {
      onNavigate(action.value as ScreenId);
      return;
    }
    if (onSubmitCommand) {
      onSubmitCommand(action.value);
      showQuickToast(`Dispatched: ${action.label}`);
    }
  };

  useEffect(() => {
    if (!focusActive) return;
    const t = window.setInterval(() => {
      setFocusSecondsLeft((prev) => {
        if (prev <= 1) {
          window.clearInterval(t);
          setFocusActive(false);
          return 600;
        }
        return prev - 1;
      });
    }, 1000);
    return () => window.clearInterval(t);
  }, [focusActive]);

  const triggerFocusTimer = () => {
    setFocusActive(true);
    setFocusSecondsLeft(600);
    if (onRunProtocol) {
      onRunProtocol('FOCUS');
    }
    setActionToast('10-Minute Focus Mode Active — Locked in');
    window.setTimeout(() => setActionToast(null), 4000);
  };

  const triggerSaveIdea = () => {
    onAddQuickTask('Idea: AM AI Cosmic Brainwave Idea (' + new Date().toLocaleTimeString() + ')', 'HIGH');
    setActionToast('Idea successfully saved to Tasks & Memory Vault!');
    window.setTimeout(() => setActionToast(null), 4000);
  };

  const activeCenterVisual = onChangeCenterCoreVisualMode
    ? centerCoreVisualMode
    : localCenterVisual;

  const handleSelectCenterVisual = (mode: CenterCoreVisualMode) => {
    if (onChangeCenterCoreVisualMode) {
      onChangeCenterCoreVisualMode(mode);
    } else {
      setLocalCenterVisual(mode);
    }
  };

  useEffect(() => {
    const timer = window.setInterval(() => setNow(new Date()), 30000);
    return () => window.clearInterval(timer);
  }, []);

  const toolCallCount = securityLogs.filter((l) => l.eventType === 'TOOL_EXEC').length;

  const speakableBriefing =
    spokenDailySummary ||
    (dailyBriefing
      ? `${dailyBriefing.greeting} Tasks: ${dailyBriefing.tasksSummary}. ${dailyBriefing.aiLine}`
      : 'AM AI Command Matrix nominal, Sir.');

  const reactorState: AMReactorState = useMemo(() => {
    if (isSpeaking && !isSpeechPaused) return 'SPEAKING';
    if (isListening) return 'LISTENING';
    if (isThinking) return 'THINKING';
    if (!telemetry.online || connectionState === 'offline') return 'OFFLINE';
    if (connectionState === 'key_missing' || securityReport.defconLevel === 1) return 'ERROR';
    return 'IDLE';
  }, [
    isSpeaking,
    isSpeechPaused,
    isListening,
    isThinking,
    telemetry.online,
    connectionState,
    securityReport.defconLevel,
  ]);

  const subsystemArcs: AMReactorSubsystemArc[] = useMemo(
    () => [
      { id: 'core', label: 'CORE', status: 'online' },
      {
        id: 'ai',
        label: 'AI',
        status:
          connectionState === 'online' || localModelReady
            ? 'online'
            : connectionState === 'key_missing'
              ? 'degraded'
              : 'offline',
      },
      {
        id: 'voice',
        label: 'VOICE',
        status: speechRecognitionSupported ? 'online' : 'degraded',
      },
      { id: 'memory', label: 'MEMORY', status: 'online' },
      {
        id: 'media',
        label: 'MEDIA',
        status: isMediaPlaying || telemetry.online ? 'online' : 'offline',
      },
    ],
    [connectionState, localModelReady, speechRecognitionSupported, isMediaPlaying, telemetry.online]
  );

  const dynamicGreeting = useMemo(() => {
    const raw = getTimeGreeting(now.getHours());
    return raw;
  }, [now]);

  const greetingLead = dynamicGreeting.replace(/\s*Sir\.?$/i, '');

  const handleAttachmentPick = async (file: File) => {
    setAttachmentError(null);
    if (file.size > MAX_DASHBOARD_ATTACHMENT_BYTES) {
      setAttachmentError(`File "${file.name}" exceeds the 4 MB limit.`);
      return;
    }

    const isText = isTextLikeAttachment(file);
    const isPdf = file.type === 'application/pdf' || file.name.toLowerCase().endsWith('.pdf');
    const isDocx =
      file.type === 'application/vnd.openxmlformats-officedocument.wordprocessingml.document' ||
      file.name.toLowerCase().endsWith('.docx');
    const isImage = (file.type || '').startsWith('image/');

    if (!isText && !isPdf && !isDocx && !isImage) {
      setAttachmentError('Select an image, PDF, DOCX, or text/JSON/MD file.');
      return;
    }

    try {
      if (isText) {
        const textContent = await file.text();
        setPendingAttachment({
          name: file.name,
          mimeType: file.type || 'text/plain',
          sizeBytes: file.size,
          textContent: textContent.slice(0, 60000),
          useAsTextContext: true,
        });
        return;
      }

      const dataUrl = await new Promise<string>((resolve, reject) => {
        const reader = new FileReader();
        reader.onload = () => resolve(String(reader.result || ''));
        reader.onerror = () => reject(new Error('Failed to read file'));
        reader.readAsDataURL(file);
      });
      const base64Data = dataUrl.includes(',') ? dataUrl.split(',')[1] : dataUrl;
      setPendingAttachment({
        name: file.name,
        mimeType: isPdf
          ? 'application/pdf'
          : isDocx
            ? 'application/vnd.openxmlformats-officedocument.wordprocessingml.document'
            : file.type || 'image/png',
        sizeBytes: file.size,
        base64Data,
        previewDataUrl: isImage ? dataUrl : undefined,
        useAsTextContext: false,
      });
    } catch {
      setAttachmentError(`Could not read "${file.name}".`);
    }
  };

  const handleSendCommand = (e?: React.FormEvent) => {
    e?.preventDefault();
    const trimmed = commandInput.trim();
    if (!trimmed && !pendingAttachment) return;
    const textToSend = trimmed || (pendingAttachment ? `Analyze attached file: ${pendingAttachment.name}` : '');
    const attached = pendingAttachment ?? undefined;
    setCommandInput('');
    setPendingAttachment(null);
    setAttachmentError(null);
    onSubmitCommand?.(textToSend, attached);
  };

  const handleCorePrimaryAction = () => {
    if (isListening) {
      onStopListening();
    } else if (isSpeaking && !isSpeechPaused) {
      onStopSpeaking();
    } else {
      onTalkToJarvis();
    }
  };

  // =========================================================================
  // NEW CINEMATIC JARVIS-INSPIRED CENTER DASHBOARD (DEFAULT)
  // =========================================================================
  if (!classicMode) {
    const connectionStatus = !telemetry.online || connectionState === 'offline'
      ? {
          label: 'System Offline',
          dotCls: 'bg-slate-400',
          pillCls: 'border-slate-600/70 bg-slate-900/75 text-slate-300',
        }
      : connectionState === 'connecting'
        ? {
            label: 'Syncing...',
            dotCls: 'bg-amber-400 animate-pulse',
            pillCls: 'border-amber-400/45 bg-amber-500/10 text-amber-200',
          }
        : connectionState === 'key_missing'
          ? {
              label: 'Key Required',
              dotCls: 'bg-amber-400',
              pillCls: 'border-amber-400/50 bg-amber-500/10 text-amber-200',
            }
          : {
              label: 'System Online',
              dotCls: 'bg-emerald-400 shadow-[0_0_8px_#10B981]',
              pillCls: 'border-emerald-400/40 bg-[#071828]/85 text-emerald-200',
            };

    const voiceStatusLabel = isListening
      ? 'Listening'
      : isSpeaking && !isSpeechPaused
        ? 'Speaking'
        : isSpeechPaused
          ? 'Voice Paused'
          : speechRecognitionSupported
            ? 'Voice Ready'
            : 'TTS Ready';

    const aiStatusLabel =
      connectionState === 'online' && telemetry.online
        ? 'AI Connected'
        : localModelReady || connectionState === 'connecting'
          ? 'AI Standby'
          : 'AI Offline';

    const mediaStatusLabel =
      isMediaPlaying && mediaPlayingTitle
        ? `Playing: ${mediaPlayingTitle}`
        : mediaPlayingTitle
          ? `Paused: ${mediaPlayingTitle}`
          : 'Media Ready';

    const quickShortcuts: Array<{
      id: string;
      label: string;
      icon: React.ComponentType<{ className?: string }>;
      iconAccent: string;
      borderAccent: string;
      onClick: () => void;
    }> = [
      {
        id: 'am_player',
        label: 'AM Player',
        icon: PlayCircle,
        iconAccent: 'text-rose-400',
        borderAccent: 'hover:border-rose-400/55',
        onClick: () => onNavigate('media_control', { navKey: 'youtube', mediaSection: 'youtube' }),
      },
      {
        id: 'browser',
        label: 'Browser',
        icon: Globe,
        iconAccent: 'text-[#00E5FF]',
        borderAccent: 'hover:border-[#00E5FF]/60',
        onClick: () => onNavigate('media_control', { navKey: 'browser', mediaSection: 'browser' }),
      },
      {
        id: 'memory',
        label: 'Memory',
        icon: Brain,
        iconAccent: 'text-violet-300',
        borderAccent: 'hover:border-violet-400/60',
        onClick: () => onNavigate('memory', { navKey: 'memory_vault' }),
      },
      {
        id: 'tasks_notes',
        label: 'Tasks & Notes',
        icon: ListTodo,
        iconAccent: 'text-emerald-400',
        borderAccent: 'hover:border-emerald-400/60',
        onClick: () =>
          onNavigate('productivity', {
            navKey: 'tasks',
            productivityTab: 'all',
            productivityFilter: 'ALL',
          }),
      },
    ];

    const waveBarMultipliers = [0.28, 0.48, 0.78, 1.0, 0.68, 0.92, 0.52, 0.34, 0.22];
    const activeWaveGain = isListening || (isSpeaking && !isSpeechPaused)
      ? Math.max(0.32, audioLevel)
      : isThinking
        ? 0.24
        : 0.1;

    return (
      <div
        data-testid="am-cosmic-reference-hud"
        className="relative min-h-[calc(100dvh-1rem)] flex flex-col justify-between pb-16 lg:pb-2 px-3 sm:px-6 lg:px-10 pt-2 text-slate-100 overflow-x-hidden"
      >
        {/* Subtle Cinematic Cosmic Horizon & Holographic Grid Backdrop */}
        <div
          aria-hidden="true"
          className="pointer-events-none fixed inset-0 z-0 overflow-hidden"
        >
          <div className="absolute inset-0 hud-grid-fine opacity-70" />
          <div
            className={`absolute left-1/2 top-[34%] -translate-x-1/2 -translate-y-1/2 w-[740px] h-[740px] rounded-full opacity-50 blur-3xl ${
              !reducedMotion && !powerSaving ? 'am-halo-pulse' : ''
            }`}
            style={{
              background:
                'radial-gradient(circle, rgba(var(--accent-rgb),0.24) 0%, rgba(47,139,255,0.12) 38%, rgba(124,58,237,0.06) 58%, rgba(2,5,11,0) 76%)',
            }}
          />
          <div
            className="absolute inset-x-0 bottom-[-26%] h-[420px] rounded-[100%] opacity-55"
            style={{
              background:
                'radial-gradient(ellipse at 50% 0%, rgba(var(--accent-rgb),0.24) 0%, rgba(var(--accent-rgb),0.08) 42%, rgba(2,5,11,0) 74%)',
              borderTop: '1px solid rgba(var(--accent-rgb), 0.32)',
            }}
          />
        </div>

        {/* A. MINIMAL TOP HEADER (Home Only) */}
        <header
          data-testid="home-minimal-header"
          className="relative z-10 w-full max-w-6xl mx-auto flex items-center justify-between gap-3 py-2 border-b border-cyan-500/15"
        >
          <div className="flex items-center gap-2 min-w-0">
            {onOpenMobileMenu && (
              <button
                type="button"
                onClick={onOpenMobileMenu}
                aria-label="Open navigation menu"
                className="lg:hidden min-w-[44px] min-h-[44px] rounded-xl bg-[#071326]/90 border border-cyan-500/30 text-cyan-200 flex items-center justify-center cursor-pointer hover:border-[#00E5FF]"
              >
                <Menu className="w-5 h-5" />
              </button>
            )}
            <div
              data-testid="home-connection-pill"
              className={`inline-flex items-center gap-2 px-3 py-1.5 rounded-full border backdrop-blur-md text-xs font-medium tracking-wide ${connectionStatus.pillCls}`}
            >
              <span className={`w-2 h-2 rounded-full shrink-0 ${connectionStatus.dotCls}`} />
              <span className="truncate">{connectionStatus.label}</span>
            </div>
          </div>

          <div className="text-center shrink-0">
            <h1 className="font-display text-lg sm:text-2xl font-black tracking-[0.22em] text-white leading-none hud-text-glow">
              AM <span className="text-[#00E5FF]">AI</span>
            </h1>
            <p className="font-mono-hud text-[9px] sm:text-[10px] tracking-[0.28em] text-cyan-200/75 uppercase mt-1">
              COSMIC INTELLIGENCE
            </p>
          </div>

          <div className="flex items-center gap-1.5 sm:gap-2">
            <button
              type="button"
              data-testid="home-command-palette-btn"
              onClick={() => {
                setMobileSchemeOpen(false);
                setPaletteOpen(true);
              }}
              aria-label="Open Command Palette (Ctrl+K)"
              title="Command Palette (⌘K / Ctrl+K)"
              className="min-h-[44px] min-w-[44px] px-2.5 rounded-full bg-[#071326]/85 border border-cyan-500/30 hover:border-[#00E5FF] text-cyan-200 flex items-center justify-center gap-1 font-mono-hud text-[10px] font-bold transition-colors cursor-pointer"
            >
              <Command className="w-4 h-4 text-[#00E5FF]" />
              <span className="hidden md:inline">⌘K</span>
            </button>

            <div className="relative sm:hidden">
              <button
                type="button"
                data-testid="home-mobile-scheme-btn"
                onClick={() => setMobileSchemeOpen((v) => !v)}
                aria-label={`Change holographic theme (current: ${activeHoloMeta.label})`}
                aria-expanded={mobileSchemeOpen}
                aria-haspopup="menu"
                title={`Theme: ${activeHoloMeta.label}`}
                className="min-w-[44px] min-h-[44px] rounded-full bg-[#071326]/85 border border-cyan-500/30 hover:border-[#00E5FF] flex items-center justify-center transition-colors cursor-pointer"
              >
                <Palette
                  className="w-4 h-4"
                  style={{ color: activeHoloMeta.primaryHex }}
                />
              </button>

              <AnimatePresence>
                {mobileSchemeOpen && (
                  <motion.div
                    role="menu"
                    aria-label="Holographic color schemes"
                    data-testid="home-mobile-scheme-menu"
                    initial={reducedMotion ? false : { opacity: 0, y: -6, scale: 0.97 }}
                    animate={{ opacity: 1, y: 0, scale: 1 }}
                    exit={reducedMotion ? { opacity: 0 } : { opacity: 0, y: -4, scale: 0.97 }}
                    transition={{ duration: reducedMotion ? 0 : 0.16, ease: 'easeOut' }}
                    className="absolute right-0 mt-2 w-48 rounded-xl bg-[#040B17]/95 backdrop-blur-xl border border-cyan-400/50 shadow-[0_12px_36px_rgba(0,0,0,0.85),0_0_20px_rgba(var(--accent-rgb),0.18)] p-1.5 space-y-1 z-50"
                  >
                    <p className="px-2 py-1 font-mono-hud text-[9px] font-bold tracking-[0.16em] text-cyan-300/80 uppercase">
                      Holo Scheme
                    </p>
                    {HOLO_SCHEMES.map((scheme) => {
                      const isActive = holoScheme === scheme.id;
                      return (
                        <button
                          key={scheme.id}
                          type="button"
                          role="menuitemradio"
                          aria-checked={isActive}
                          data-testid={`home-mobile-scheme-${scheme.id}`}
                          onClick={() => {
                            setHoloScheme(scheme.id);
                            setMobileSchemeOpen(false);
                          }}
                          className={`w-full min-h-[40px] px-2.5 py-1.5 rounded-lg flex items-center gap-2 text-left text-xs font-medium cursor-pointer transition-colors ${
                            isActive
                              ? 'bg-cyan-500/20 text-white border border-cyan-400/45'
                              : 'text-slate-200 hover:bg-slate-800/70 border border-transparent'
                          }`}
                        >
                          <span
                            aria-hidden="true"
                            className="w-2.5 h-2.5 rounded-full border border-white/40 shrink-0"
                            style={{
                              backgroundColor:
                                scheme.id === 'deep_obsidian' ? '#0B0F17' : scheme.primaryHex,
                              boxShadow:
                                scheme.id === 'deep_obsidian'
                                  ? 'inset 0 0 0 1.5px #CBD5E1'
                                  : `0 0 6px ${scheme.glowRgba}`,
                            }}
                          />
                          <span>{scheme.label}</span>
                        </button>
                      );
                    })}
                  </motion.div>
                )}
              </AnimatePresence>
            </div>

            {onOpenPhonePanel && (
              <button
                type="button"
                data-testid="home-phone-bridge-btn"
                onClick={onOpenPhonePanel}
                aria-label={phoneConnected ? 'Phone Connected — Open Screen Mirror' : 'Connect Android Phone'}
                title={phoneConnected ? 'Phone Connected' : 'Connect Phone'}
                className={`min-h-[44px] px-3 rounded-full border flex items-center gap-1.5 text-xs font-medium transition-colors cursor-pointer ${
                  phoneConnected
                    ? 'bg-emerald-500/15 border-emerald-400/60 text-emerald-200 hover:bg-emerald-500/25'
                    : 'bg-[#071326]/85 border-amber-400/40 hover:border-amber-300 text-amber-200'
                }`}
              >
                <Smartphone className="w-4 h-4" />
                <span className="hidden sm:inline">{phoneConnected ? 'Phone Live' : 'Phone'}</span>
              </button>
            )}
            <button
              type="button"
              data-testid="home-settings-shortcut"
              onClick={() => onNavigate('settings', { navKey: 'settings' })}
              aria-label="Open Settings"
              title="Settings"
              className="min-w-[44px] min-h-[44px] rounded-full bg-[#071326]/85 border border-cyan-500/30 hover:border-[#00E5FF] text-slate-200 hover:text-[#00E5FF] flex items-center justify-center transition-colors cursor-pointer"
            >
              <Settings className="w-4 h-4" />
            </button>

            <button
              type="button"
              data-testid="home-profile-btn"
              onClick={() => setShowProfileModal((v) => !v)}
              aria-label="User Info & Profile"
              title="User Info"
              className="min-w-[44px] min-h-[44px] rounded-full bg-[#071326]/85 border border-cyan-400/40 hover:border-[#00E5FF] text-cyan-200 flex items-center justify-center transition-colors cursor-pointer overflow-hidden"
            >
              {currentUser?.avatarUrl ? (
                <img
                  src={currentUser.avatarUrl}
                  alt={currentUser.displayName}
                  className="w-8 h-8 rounded-full object-cover"
                />
              ) : (
                <User className="w-4 h-4" />
              )}
            </button>
          </div>
        </header>

        {/* B + C. CENTER HOLOGRAPHIC CORE + DYNAMIC GREETING */}
        <main className="relative z-10 flex-1 w-full max-w-5xl mx-auto flex flex-col items-center justify-center py-4 sm:py-6 space-y-5">
          {/* Core Visual & Holographic Color Scheme Switchers */}
          <div className="flex flex-wrap items-center justify-center gap-2.5">
            <div className="inline-flex items-center gap-1 px-1.5 py-1 rounded-full bg-[#061121]/80 border border-cyan-500/25 backdrop-blur-md">
              <button
                type="button"
                data-testid="core-mode-reactor-btn"
                onClick={() => handleSelectCenterVisual('arc_reactor')}
                className={`px-3 py-1 rounded-full font-mono-hud text-[10px] font-bold tracking-wider transition-colors cursor-pointer ${
                  activeCenterVisual === 'arc_reactor'
                    ? 'bg-[#00E5FF] text-[#02050B]'
                    : 'text-cyan-200/80 hover:text-white hover:bg-cyan-500/15'
                }`}
              >
                ARC REACTOR
              </button>
              <button
                type="button"
                data-testid="core-mode-3d-btn"
                onClick={() => handleSelectCenterVisual('hologram_3d')}
                className={`px-3 py-1 rounded-full font-mono-hud text-[10px] font-bold tracking-wider transition-colors cursor-pointer ${
                  activeCenterVisual === 'hologram_3d'
                    ? 'bg-[#00E5FF] text-[#02050B]'
                    : 'text-cyan-200/80 hover:text-white hover:bg-cyan-500/15'
                }`}
              >
                3D HOLOGRAM
              </button>
            </div>

            <HoloSchemeSwitcher reducedMotion={reducedMotion} layoutScope="dashboard" />
          </div>

          {/* Core & Dynamic Greeting Horizontal Centerpiece on Desktop / Stacked on Mobile */}
          <motion.div
            initial={reducedMotion ? false : { opacity: 0, y: 12 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: reducedMotion ? 0 : 0.45, ease: [0.16, 1, 0.3, 1] }}
            className="w-full flex flex-col md:flex-row items-center justify-center gap-5 md:gap-8"
          >
            <div className="relative flex items-center justify-center shrink-0">
              {activeCenterVisual === 'hologram_3d' ? (
                <div className="w-[260px] sm:w-[310px] aspect-square rounded-full border border-cyan-400/40 bg-[#040D1B]/75 shadow-[0_0_54px_rgba(0,229,255,0.22)] overflow-hidden flex items-center justify-center">
                  <HologramSphere3D
                    size="hero"
                    powerSaving={powerSaving}
                    centerTopLabel="AM AI"
                    centerBottomLabel={reactorState}
                    onClick={handleCorePrimaryAction}
                  />
                </div>
              ) : (
                <AMReactor
                  state={reactorState}
                  audioLevel={
                    isListening || (isSpeaking && !isSpeechPaused)
                      ? Math.max(0.32, audioLevel)
                      : audioLevel
                  }
                  size="lg"
                  hudVariant="standard"
                  reducedMotion={reducedMotion}
                  powerSaving={powerSaving}
                  subsystems={subsystemArcs}
                  onClick={handleCorePrimaryAction}
                />
              )}
            </div>

            {/* Dynamic Greeting Callout ("Good morning/afternoon/evening, Sir." + "I am AM AI. How can I help you today?") */}
            <motion.div
              data-testid="home-greeting-card"
              whileHover={
                reducedMotion
                  ? undefined
                  : {
                      y: -4,
                      borderColor: 'rgba(var(--accent-rgb), 0.78)',
                      boxShadow:
                        '0 18px 42px rgba(0, 0, 0, 0.56), 0 0 28px rgba(var(--accent-rgb), 0.34), inset 0 1px 0 rgba(var(--accent-rgb), 0.32)',
                    }
              }
              transition={{
                type: 'spring',
                stiffness: 320,
                damping: 24,
                borderColor: { duration: 0.22, ease: 'easeOut' },
                boxShadow: { duration: 0.25, ease: 'easeOut' },
              }}
              className="w-full max-w-[330px] rounded-2xl hud-panel-interactive hud-corner-brackets px-5 py-4 text-center md:text-left"
            >
              <h2 className="text-xl sm:text-2xl font-bold tracking-tight text-white">
                {greetingLead} <span className="text-[#00E5FF] hud-text-glow">Sir.</span>
              </h2>
              <p className="text-sm sm:text-[15px] text-slate-200/90 mt-1.5 leading-relaxed">
                I am AM AI. How can I help you today?
              </p>
              {(transcript || voiceError || isThinking) && (
                <p className="mt-2.5 pt-2 border-t border-cyan-500/20 font-mono-hud text-[11px] text-cyan-200/90 truncate">
                  {voiceError
                    ? voiceError
                    : transcript
                      ? `“${transcript}”`
                      : 'Processing your request...'}
                </p>
              )}
            </motion.div>
          </motion.div>

          {/* D. VOICE ACTIVATION CONTROL WITH FLANKING AUDIO WAVEFORMS */}
          <div className="flex items-center justify-center gap-3 sm:gap-5 w-full max-w-xl">
            <div
              aria-hidden="true"
              className="hidden sm:flex items-center gap-1 h-8 flex-1 justify-end"
            >
              {waveBarMultipliers.map((mult, idx) => {
                const heightPx = Math.max(
                  5,
                  Math.round(6 + mult * 24 * (reducedMotion ? 0.45 : activeWaveGain * 2.1))
                );
                return (
                  <span
                    key={`wl-${idx}`}
                    className="w-1 rounded-full bg-gradient-to-t from-[#2F8BFF] to-[#00E5FF] transition-all duration-150"
                    style={{
                      height: `${Math.min(28, heightPx)}px`,
                      opacity: isListening || isSpeaking ? 0.95 : 0.45,
                    }}
                  />
                );
              })}
            </div>

            <button
              type="button"
              data-testid="talk-to-am-btn"
              onClick={handleCorePrimaryAction}
              className={`min-h-[48px] px-6 py-2.5 rounded-full border backdrop-blur-md flex items-center justify-center gap-2.5 font-medium text-sm tracking-wide cursor-pointer transition-all shadow-[0_0_26px_rgba(0,229,255,0.18)] ${
                isListening
                  ? 'bg-rose-500/20 border-rose-400 text-rose-100 hover:bg-rose-500/30'
                  : isSpeaking && !isSpeechPaused
                    ? 'bg-amber-500/20 border-amber-400 text-amber-100 hover:bg-amber-500/30'
                    : 'bg-[#07182E]/90 border-[#00E5FF]/60 hover:border-[#00E5FF] text-white hover:bg-[#0B2240]'
              }`}
            >
              {isListening ? (
                <>
                  <Square className="w-4 h-4 fill-current text-rose-300" />
                  <span>Listening... Tap to Stop</span>
                </>
              ) : isSpeaking && !isSpeechPaused ? (
                <>
                  <Square className="w-4 h-4 fill-current text-amber-300" />
                  <span>Speaking... Tap to Stop</span>
                </>
              ) : (
                <>
                  <Mic className="w-4 h-4 text-[#00E5FF]" />
                  <span>Activate Voice</span>
                </>
              )}
            </button>

            <div
              aria-hidden="true"
              className="hidden sm:flex items-center gap-1 h-8 flex-1 justify-start"
            >
              {[...waveBarMultipliers].reverse().map((mult, idx) => {
                const heightPx = Math.max(
                  5,
                  Math.round(6 + mult * 24 * (reducedMotion ? 0.45 : activeWaveGain * 2.1))
                );
                return (
                  <span
                    key={`wr-${idx}`}
                    className="w-1 rounded-full bg-gradient-to-t from-[#2F8BFF] to-[#00E5FF] transition-all duration-150"
                    style={{
                      height: `${Math.min(28, heightPx)}px`,
                      opacity: isListening || isSpeaking ? 0.95 : 0.45,
                    }}
                  />
                );
              })}
            </div>
          </div>

          {/* E. LARGE CENTRAL CHAT INPUT */}
          <form
            onSubmit={handleSendCommand}
            className="w-full max-w-3xl space-y-2"
          >
            {pendingAttachment && (
              <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-[#081A33] border border-cyan-400/40 text-xs text-cyan-100">
                <FileText className="w-3.5 h-3.5 text-[#00E5FF]" />
                <span className="truncate max-w-[220px]">{pendingAttachment.name}</span>
                <button
                  type="button"
                  onClick={() => setPendingAttachment(null)}
                  aria-label="Remove attachment"
                  className="text-slate-400 hover:text-white cursor-pointer"
                >
                  <X className="w-3.5 h-3.5" />
                </button>
              </div>
            )}
            {attachmentError && (
              <p className="text-xs text-rose-300 px-2">{attachmentError}</p>
            )}

            <div className="w-full min-h-[58px] rounded-full bg-[#071529]/88 backdrop-blur-xl border border-cyan-400/45 focus-within:border-[#00E5FF] focus-within:shadow-[0_0_28px_rgba(0,229,255,0.22)] px-3 sm:px-4 py-1.5 flex items-center gap-2 transition-all">
              <span className="w-9 h-9 rounded-full bg-[#0B203B] border border-cyan-500/30 flex items-center justify-center shrink-0">
                <MessageSquare className="w-4 h-4 text-[#00E5FF]" />
              </span>

              <input
                type="text"
                data-testid="dashboard-chat-input"
                value={commandInput}
                onChange={(e) => setCommandInput(e.target.value)}
                placeholder="Ask AM AI anything..."
                aria-label="Ask AM AI anything"
                className="flex-1 min-w-0 bg-transparent text-sm sm:text-base text-slate-100 placeholder:text-slate-400 focus:outline-none px-1.5"
              />

              <input
                ref={fileInputRef}
                type="file"
                accept="image/*,.pdf,.docx,.txt,.md,.csv,.json"
                className="hidden"
                onChange={(e) => {
                  const file = e.target.files?.[0];
                  if (file) void handleAttachmentPick(file);
                  e.target.value = '';
                }}
              />

              <button
                type="button"
                data-testid="dashboard-attach-btn"
                onClick={() => fileInputRef.current?.click()}
                aria-label="Attach image or document"
                title="Attach image or document"
                className="min-w-[44px] min-h-[44px] rounded-full text-slate-300 hover:text-[#00E5FF] hover:bg-cyan-500/10 flex items-center justify-center transition-colors cursor-pointer shrink-0"
              >
                <Paperclip className="w-4 h-4" />
              </button>

              <button
                type="button"
                data-testid="dashboard-input-mic-btn"
                onClick={isListening ? onStopListening : onTalkToJarvis}
                aria-label={isListening ? 'Stop voice input' : 'Start voice input'}
                title={isListening ? 'Stop listening' : 'Voice input'}
                className={`min-w-[44px] min-h-[44px] rounded-full flex items-center justify-center transition-colors cursor-pointer shrink-0 ${
                  isListening
                    ? 'bg-rose-500/20 text-rose-300'
                    : 'text-slate-300 hover:text-[#00E5FF] hover:bg-cyan-500/10'
                }`}
              >
                <Mic className="w-4 h-4" />
              </button>

              <button
                type="submit"
                data-testid="dashboard-chat-send-btn"
                aria-label="Send message to AM AI"
                title="Send"
                className="min-w-[44px] min-h-[44px] rounded-full bg-gradient-to-r from-[#00E5FF] to-[#2F8BFF] text-[#02050B] hover:brightness-110 flex items-center justify-center shadow-[0_0_20px_rgba(0,229,255,0.4)] transition-all cursor-pointer shrink-0"
              >
                <Send className="w-4 h-4" />
              </button>
            </div>
          </form>

          {/* 4. QUICK ACCESS SHORTCUTS (Max 4 Compact Cards) */}
          <div
            data-testid="home-quick-shortcuts"
            className="w-full max-w-3xl grid grid-cols-2 sm:grid-cols-4 gap-3 pt-1"
          >
            {quickShortcuts.map((item, idx) => {
              const Icon = item.icon;
              return (
                <motion.button
                  key={item.id}
                  type="button"
                  data-testid={`shortcut-${item.id}`}
                  onClick={item.onClick}
                  initial={reducedMotion ? false : { opacity: 0, y: 10 }}
                  animate={{ opacity: 1, y: 0 }}
                  whileHover={
                    reducedMotion
                      ? undefined
                      : {
                          y: -4,
                          scale: 1.02,
                          borderColor: 'rgba(var(--accent-rgb), 0.78)',
                          boxShadow:
                            '0 16px 38px rgba(0, 0, 0, 0.52), 0 0 24px rgba(var(--accent-rgb), 0.3), inset 0 1px 0 rgba(var(--accent-rgb), 0.28)',
                        }
                  }
                  whileTap={reducedMotion ? undefined : { scale: 0.97 }}
                  transition={{
                    delay: reducedMotion ? 0 : 0.04 * idx,
                    duration: reducedMotion ? 0 : 0.28,
                    ease: [0.16, 1, 0.3, 1],
                    borderColor: { duration: 0.22, ease: 'easeOut' },
                    boxShadow: { duration: 0.25, ease: 'easeOut' },
                  }}
                  className={`min-h-[68px] rounded-2xl hud-panel-interactive ${item.borderAccent} px-3 py-3 flex flex-col items-center justify-center gap-1.5 text-center cursor-pointer`}
                >
                  <Icon className={`w-5 h-5 ${item.iconAccent}`} />
                  <span className="text-xs sm:text-[13px] font-medium text-slate-100">
                    {item.label}
                  </span>
                </motion.button>
              );
            })}
          </div>

          {/* 4b. CUSTOMIZABLE QUICK COMMANDS BAR */}
          <CommandCenterQuickActionBar
            quickActions={resolvedQuickActions}
            onExecuteQuickAction={handleExecuteQuickAction}
            onUpdateQuickActions={handleQuickActionsChange}
            variant="cosmic"
          />

          {/* 4b2. DEDICATED FREEFALL MODULE CARD */}
          <button
            type="button"
            data-testid="home-freefall-card"
            onClick={() => onNavigate('freefall', { navKey: 'freefall' })}
            className="w-full max-w-2xl rounded-2xl hud-panel-interactive border border-cyan-400/50 hover:border-[#00E5FF] bg-[#061327]/85 px-4 py-3.5 flex items-center justify-between gap-3 text-left cursor-pointer transition-colors"
          >
            <div className="flex items-center gap-3 min-w-0">
              <div className="w-10 h-10 rounded-full bg-cyan-500/15 border border-cyan-400/50 flex items-center justify-center shrink-0">
                <Eye className="w-5 h-5 text-[#00E5FF]" />
              </div>
              <div className="min-w-0">
                <div className="flex items-center gap-2 flex-wrap">
                  <span className="font-mono-hud text-xs font-bold text-slate-100 tracking-wider">FREEFALL</span>
                  <span className="font-mono-hud text-[9px] px-1.5 py-0.5 rounded bg-cyan-500/15 border border-cyan-400/45 text-cyan-200">
                    GUIDE FIRST
                  </span>
                </div>
                <p className="text-[11px] text-slate-400 truncate">
                  Live visual guidance, privacy-gated screen vision, instant commands &amp; local export
                </p>
              </div>
            </div>
            <ArrowRight className="w-4 h-4 text-[#00E5FF] shrink-0" />
          </button>

          {/* 4c. COLLAPSIBLE INTERACTIVE HUD TELEMETRY PANELS */}
          <div className="w-full max-w-5xl space-y-2.5 pt-1">
            <div className="flex items-center justify-center">
              <button
                type="button"
                data-testid="home-hud-panels-toggle"
                aria-expanded={showHudPanels}
                aria-controls="home-hud-panels-grid"
                onClick={() => setShowHudPanels((v) => !v)}
                className="min-h-[40px] inline-flex items-center gap-2 px-4 py-1.5 rounded-full bg-[#061327]/85 border border-cyan-500/30 hover:border-[#00E5FF]/70 font-mono-hud text-[10px] tracking-[0.18em] text-cyan-200 hover:text-white transition-colors cursor-pointer"
              >
                <Activity className="w-3.5 h-3.5 text-[#00E5FF]" />
                <span>{showHudPanels ? 'HIDE HUD TELEMETRY' : 'SHOW HUD TELEMETRY'}</span>
                {showHudPanels ? (
                  <ChevronUp className="w-3.5 h-3.5 text-cyan-300" />
                ) : (
                  <ChevronDown className="w-3.5 h-3.5 text-cyan-300" />
                )}
              </button>
            </div>

            <AnimatePresence initial={false}>
              {showHudPanels && (
                <motion.section
                  id="home-hud-panels-grid"
                  data-testid="home-hud-panels-grid"
                  aria-label="Interactive HUD Telemetry Panels"
                  initial={reducedMotion ? false : { opacity: 0, height: 0 }}
                  animate={{ opacity: 1, height: 'auto' }}
                  exit={reducedMotion ? { opacity: 0 } : { opacity: 0, height: 0 }}
                  transition={{ duration: reducedMotion ? 0 : 0.28, ease: [0.16, 1, 0.3, 1] }}
                  className="overflow-hidden"
                >
                  <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 pt-1">
                    {/* Panel 1: System Telemetry */}
                    <motion.button
                      type="button"
                      onClick={() => onNavigate('telemetry', { navKey: 'telemetry' })}
                      whileHover={
                        reducedMotion
                          ? undefined
                          : {
                              y: -4,
                              borderColor: 'rgba(var(--accent-rgb), 0.78)',
                              boxShadow:
                                '0 18px 42px rgba(0, 0, 0, 0.56), 0 0 28px rgba(var(--accent-rgb), 0.34), inset 0 1px 0 rgba(var(--accent-rgb), 0.32)',
                            }
                      }
                      transition={{
                        type: 'spring',
                        stiffness: 320,
                        damping: 24,
                        borderColor: { duration: 0.22, ease: 'easeOut' },
                        boxShadow: { duration: 0.25, ease: 'easeOut' },
                      }}
                      className="text-left rounded-2xl hud-panel-interactive hud-corner-brackets p-3.5 space-y-2 cursor-pointer"
                    >
                      <div className="flex items-center justify-between">
                        <span className="font-mono-hud text-[10px] font-bold tracking-[0.16em] text-cyan-300 flex items-center gap-1.5">
                          <Activity className="w-3.5 h-3.5 text-[#00E5FF]" />
                          TELEMETRY
                        </span>
                        <span
                          className={`font-mono-hud text-[9px] px-1.5 py-0.5 rounded border ${
                            telemetry.online
                              ? 'border-emerald-400/45 bg-emerald-500/12 text-emerald-300'
                              : 'border-amber-400/45 bg-amber-500/12 text-amber-200'
                          }`}
                        >
                          {telemetry.online ? 'ONLINE' : 'OFFLINE'}
                        </span>
                      </div>
                      <div className="font-mono-hud text-xs text-slate-100 space-y-1">
                        <div className="flex justify-between">
                          <span className="text-slate-400">CPU Cores</span>
                          <span className="text-cyan-200 font-bold">{telemetry.cpuCores}</span>
                        </div>
                        <div className="flex justify-between">
                          <span className="text-slate-400">JS Heap</span>
                          <span className="text-sky-200">
                            {telemetry.heapUsedMb !== null
                              ? `${telemetry.heapUsedMb} MB`
                              : telemetry.deviceMemoryGb !== null
                                ? `${telemetry.deviceMemoryGb} GB`
                                : 'Restricted'}
                          </span>
                        </div>
                        <div className="flex justify-between">
                          <span className="text-slate-400">Power</span>
                          <span className="text-emerald-300">
                            {telemetry.batteryPercent !== null
                              ? `${telemetry.batteryPercent}%${telemetry.isCharging ? ' +' : ''}`
                              : 'AC / N/A'}
                          </span>
                        </div>
                      </div>
                    </motion.button>

                    {/* Panel 2: AI Core & Agents */}
                    <motion.button
                      type="button"
                      onClick={() => onNavigate('multi_agent', { navKey: 'multi_agent' })}
                      whileHover={
                        reducedMotion
                          ? undefined
                          : {
                              y: -4,
                              borderColor: 'rgba(var(--accent-rgb), 0.78)',
                              boxShadow:
                                '0 18px 42px rgba(0, 0, 0, 0.56), 0 0 28px rgba(var(--accent-rgb), 0.34), inset 0 1px 0 rgba(var(--accent-rgb), 0.32)',
                            }
                      }
                      transition={{
                        type: 'spring',
                        stiffness: 320,
                        damping: 24,
                        borderColor: { duration: 0.22, ease: 'easeOut' },
                        boxShadow: { duration: 0.25, ease: 'easeOut' },
                      }}
                      className="text-left rounded-2xl hud-panel-interactive hud-corner-brackets p-3.5 space-y-2 cursor-pointer"
                    >
                      <div className="flex items-center justify-between">
                        <span className="font-mono-hud text-[10px] font-bold tracking-[0.16em] text-cyan-300 flex items-center gap-1.5">
                          <Bot className="w-3.5 h-3.5 text-[#00E5FF]" />
                          NEURAL CORE
                        </span>
                        <span className="font-mono-hud text-[9px] px-1.5 py-0.5 rounded border border-cyan-400/40 bg-cyan-500/12 text-cyan-200">
                          {reactorState}
                        </span>
                      </div>
                      <div className="font-mono-hud text-xs text-slate-100 space-y-1">
                        <div className="flex justify-between gap-2">
                          <span className="text-slate-400">Engine</span>
                          <span className="text-cyan-200 font-bold truncate">{activeEngine}</span>
                        </div>
                        <div className="flex justify-between">
                          <span className="text-slate-400">Agents</span>
                          <span className="text-sky-200">{6 + customAgents.length} Active</span>
                        </div>
                        <div className="flex justify-between">
                          <span className="text-slate-400">DEFCON</span>
                          <span
                            className={
                              securityReport.defconLevel === 1
                                ? 'text-rose-300 font-bold'
                                : 'text-emerald-300'
                            }
                          >
                            LVL {securityReport.defconLevel}
                          </span>
                        </div>
                      </div>
                    </motion.button>

                    {/* Panel 3: Memory Vault */}
                    <motion.button
                      type="button"
                      onClick={() => onNavigate('memory', { navKey: 'memory_vault' })}
                      whileHover={
                        reducedMotion
                          ? undefined
                          : {
                              y: -4,
                              borderColor: 'rgba(var(--accent-rgb), 0.78)',
                              boxShadow:
                                '0 18px 42px rgba(0, 0, 0, 0.56), 0 0 28px rgba(var(--accent-rgb), 0.34), inset 0 1px 0 rgba(var(--accent-rgb), 0.32)',
                            }
                      }
                      transition={{
                        type: 'spring',
                        stiffness: 320,
                        damping: 24,
                        borderColor: { duration: 0.22, ease: 'easeOut' },
                        boxShadow: { duration: 0.25, ease: 'easeOut' },
                      }}
                      className="text-left rounded-2xl hud-panel-interactive hud-corner-brackets p-3.5 space-y-2 cursor-pointer"
                    >
                      <div className="flex items-center justify-between">
                        <span className="font-mono-hud text-[10px] font-bold tracking-[0.16em] text-violet-300 flex items-center gap-1.5">
                          <Database className="w-3.5 h-3.5 text-violet-300" />
                          MEMORY VAULT
                        </span>
                        <span className="font-mono-hud text-[9px] text-cyan-200">
                          {memories.length} items
                        </span>
                      </div>
                      <div className="font-mono-hud text-xs text-slate-100 space-y-1">
                        <div className="flex justify-between">
                          <span className="text-slate-400">Sessions</span>
                          <span className="text-cyan-200">{sessions.length}</span>
                        </div>
                        <div className="flex justify-between">
                          <span className="text-slate-400">Tool Calls</span>
                          <span className="text-emerald-300">{toolCallCount}</span>
                        </div>
                        <div className="flex justify-between">
                          <span className="text-slate-400">Language</span>
                          <span className="text-sky-200">{language}</span>
                        </div>
                      </div>
                    </motion.button>

                    {/* Panel 4: Interactive Mission Queue */}
                    <motion.div
                      whileHover={
                        reducedMotion
                          ? undefined
                          : {
                              y: -4,
                              borderColor: 'rgba(var(--accent-rgb), 0.78)',
                              boxShadow:
                                '0 18px 42px rgba(0, 0, 0, 0.56), 0 0 28px rgba(var(--accent-rgb), 0.34), inset 0 1px 0 rgba(var(--accent-rgb), 0.32)',
                            }
                      }
                      transition={{
                        type: 'spring',
                        stiffness: 320,
                        damping: 24,
                        borderColor: { duration: 0.22, ease: 'easeOut' },
                        boxShadow: { duration: 0.25, ease: 'easeOut' },
                      }}
                      className="rounded-2xl hud-panel-interactive hud-corner-brackets p-3.5 space-y-2"
                    >
                      <button
                        type="button"
                        onClick={() =>
                          onNavigate('productivity', {
                            navKey: 'tasks',
                            productivityTab: 'tasks',
                            productivityFilter: 'ALL',
                          })
                        }
                        className="w-full flex items-center justify-between cursor-pointer"
                      >
                        <span className="font-mono-hud text-[10px] font-bold tracking-[0.16em] text-amber-300 flex items-center gap-1.5">
                          <ListTodo className="w-3.5 h-3.5 text-amber-300" />
                          MISSIONS
                        </span>
                        <span className="font-mono-hud text-[9px] text-cyan-200">
                          {tasks.filter((t) => !t.isCompleted).length} open →
                        </span>
                      </button>

                      {tasks.length === 0 ? (
                        <p className="font-mono-hud text-[10px] text-slate-400 py-1">
                          Queue clear — add a task or idea.
                        </p>
                      ) : (
                        <div className="space-y-1.5">
                          {tasks
                            .slice()
                            .sort((a, b) => Number(a.isCompleted) - Number(b.isCompleted))
                            .slice(0, 2)
                            .map((task) => (
                              <button
                                key={task.id}
                                type="button"
                                onClick={() => onToggleTask(task.id)}
                                className="w-full flex items-center gap-2 text-left rounded-lg px-1.5 py-1 hover:bg-cyan-500/10 transition-colors cursor-pointer"
                              >
                                {task.isCompleted ? (
                                  <CheckCircle2 className="w-3.5 h-3.5 text-emerald-400 shrink-0" />
                                ) : (
                                  <Circle className="w-3.5 h-3.5 text-cyan-400 shrink-0" />
                                )}
                                <span
                                  className={`text-[11px] truncate ${
                                    task.isCompleted ? 'text-slate-500 line-through' : 'text-slate-100'
                                  }`}
                                >
                                  {task.title}
                                </span>
                              </button>
                            ))}
                        </div>
                      )}
                    </motion.div>
                  </div>
                </motion.section>
              )}
            </AnimatePresence>
          </div>
        </main>

        {/* 5. COMPACT SINGLE-ROW SYSTEM STATUS BAR (Real State Only) */}
        <footer
          data-testid="home-system-status-bar"
          className="relative z-10 w-full max-w-4xl mx-auto rounded-xl bg-[#051021]/85 backdrop-blur-md border border-cyan-500/25 px-3 sm:px-5 py-2.5 flex flex-wrap items-center justify-around gap-x-4 gap-y-2 text-xs text-slate-200"
        >
          <div className="flex items-center gap-2">
            <Cpu
              className={`w-3.5 h-3.5 shrink-0 ${
                connectionState === 'online' && telemetry.online ? 'text-emerald-400' : 'text-amber-300'
              }`}
            />
            <span>{aiStatusLabel}</span>
          </div>

          <span className="hidden sm:inline text-cyan-500/35" aria-hidden="true">|</span>

          <div className="flex items-center gap-2">
            <Mic
              className={`w-3.5 h-3.5 shrink-0 ${
                isListening ? 'text-rose-300' : 'text-[#00E5FF]'
              }`}
            />
            <span>{voiceStatusLabel}</span>
          </div>

          <span className="hidden sm:inline text-cyan-500/35" aria-hidden="true">|</span>

          <div className="flex items-center gap-2">
            <Database className="w-3.5 h-3.5 shrink-0 text-violet-300" />
            <span>Memory Active ({memories.length})</span>
          </div>

          <span className="hidden sm:inline text-cyan-500/35" aria-hidden="true">|</span>

          <div className="flex items-center gap-2 max-w-[200px]">
            <Play
              className={`w-3.5 h-3.5 shrink-0 ${
                isMediaPlaying ? 'text-emerald-400' : 'text-[#00E5FF]'
              }`}
            />
            <span className="truncate">{mediaStatusLabel}</span>
          </div>
        </footer>

        {/* Compact User Info Modal */}
        <AnimatePresence>
          {showProfileModal && (
            <motion.div
              initial={reducedMotion ? false : { opacity: 0 }}
              animate={{ opacity: 1 }}
              exit={{ opacity: 0 }}
              transition={{ duration: reducedMotion ? 0 : 0.18 }}
              className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4"
              onClick={() => setShowProfileModal(false)}
            >
              <motion.div
                initial={reducedMotion ? false : { opacity: 0, scale: 0.95, y: 10 }}
                animate={{ opacity: 1, scale: 1, y: 0 }}
                exit={reducedMotion ? { opacity: 0 } : { opacity: 0, scale: 0.96, y: 8 }}
                transition={{ duration: reducedMotion ? 0 : 0.22, ease: [0.16, 1, 0.3, 1] }}
                className="w-full max-w-sm rounded-2xl hud-corner-brackets bg-[#071326] border border-cyan-400/45 p-5 space-y-4 shadow-2xl"
                onClick={(e) => e.stopPropagation()}
              >
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-2.5 min-w-0">
                  {currentUser?.avatarUrl ? (
                    <img
                      src={currentUser.avatarUrl}
                      alt={currentUser.displayName}
                      className="w-10 h-10 rounded-full object-cover border border-[#00E5FF]/60 shrink-0"
                    />
                  ) : (
                    <div className="w-10 h-10 rounded-full bg-[#00E5FF]/15 border border-[#00E5FF]/50 flex items-center justify-center shrink-0">
                      <User className="w-4 h-4 text-[#00E5FF]" />
                    </div>
                  )}
                  <div className="min-w-0">
                    <p className="font-display text-sm font-bold text-white tracking-wider">USER INFO</p>
                    <p className="font-mono-hud text-[10px] text-cyan-300 truncate">
                      {currentUser ? currentUser.displayName : 'AM AI • Guest Session'}
                    </p>
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => setShowProfileModal(false)}
                  aria-label="Close user info dialog"
                  className="p-1.5 rounded-lg text-slate-400 hover:text-white cursor-pointer"
                >
                  <X className="w-4 h-4" />
                </button>
              </div>

              {currentUser ? (
                <div className="space-y-2 font-mono-hud text-xs">
                  <div className="flex items-center justify-between gap-2 px-3 py-2 rounded-xl bg-[#040B17] border border-slate-800">
                    <span className="text-slate-400">Display Name</span>
                    <span className="text-white font-semibold truncate">{currentUser.displayName}</span>
                  </div>
                  <div className="flex items-center justify-between gap-2 px-3 py-2 rounded-xl bg-[#040B17] border border-slate-800">
                    <span className="text-slate-400">Email</span>
                    <span className="text-cyan-200 font-semibold truncate">{currentUser.email}</span>
                  </div>
                  <div className="flex items-center justify-between px-3 py-2 rounded-xl bg-[#040B17] border border-slate-800">
                    <span className="text-slate-400">Joined</span>
                    <span className="text-cyan-200 font-semibold">
                      {formatJoinedDate(currentUser.joinedAt || currentUser.createdAt)}
                    </span>
                  </div>
                  <div className="flex items-center justify-between px-3 py-2 rounded-xl bg-[#040B17] border border-slate-800">
                    <span className="text-slate-400">Account Status</span>
                    <span className="text-emerald-300 font-semibold">
                      {currentUser.emailVerified ? 'Verified' : 'Pending'}
                    </span>
                  </div>
                </div>
              ) : (
                <div className="rounded-xl bg-[#040B17] border border-slate-800 p-3.5 text-xs text-slate-300 space-y-2">
                  <p>Sign in with Google or Email to personalize AM AI greetings and save your profile.</p>
                </div>
              )}

              <div className="grid grid-cols-2 gap-2 pt-1">
                <button
                  type="button"
                  data-testid="user-info-open-profile-btn"
                  onClick={() => {
                    setShowProfileModal(false);
                    onNavigate('profile', { navKey: 'profile' });
                  }}
                  className="min-h-[42px] rounded-xl bg-[#00E5FF] text-[#02050B] font-bold text-xs cursor-pointer"
                >
                  {currentUser ? 'Edit Profile' : 'Open Profile'}
                </button>
                {currentUser ? (
                  <button
                    type="button"
                    onClick={() => {
                      setShowProfileModal(false);
                      void onLogout?.();
                    }}
                    className="min-h-[42px] rounded-xl bg-[#040B17] border border-amber-400/40 hover:border-amber-300 text-xs font-medium text-amber-200 cursor-pointer"
                  >
                    Log Out
                  </button>
                ) : (
                  <button
                    type="button"
                    onClick={() => {
                      setShowProfileModal(false);
                      onOpenAuthModal?.();
                    }}
                    className="min-h-[42px] rounded-xl bg-[#040B17] border border-cyan-500/35 hover:border-[#00E5FF] text-xs font-medium text-cyan-200 cursor-pointer"
                  >
                    Sign In
                  </button>
                )}
              </div>

              <div className="flex items-center justify-between gap-2 pt-1">
                {onToggleClassicMode && (
                  <button
                    type="button"
                    onClick={() => {
                      setShowProfileModal(false);
                      onToggleClassicMode();
                    }}
                    className="text-[11px] font-mono-hud text-slate-400 hover:text-cyan-200 cursor-pointer"
                  >
                    Switch to Classic Cockpit
                  </button>
                )}
                <button
                  type="button"
                  onClick={() => {
                    setShowProfileModal(false);
                    onNavigate('settings');
                  }}
                  className="ml-auto px-3 py-1.5 rounded-lg border border-slate-700 text-[11px] font-mono-hud text-slate-300 hover:text-white cursor-pointer"
                >
                  Settings
                </button>
              </div>
              </motion.div>
            </motion.div>
          )}
        </AnimatePresence>
        {/* Floating Action Toast Notification */}
        <AnimatePresence>
          {actionToast && (
            <motion.div
              role="status"
              aria-live="polite"
              initial={reducedMotion ? false : { opacity: 0, y: -10 }}
              animate={{ opacity: 1, y: 0 }}
              exit={reducedMotion ? { opacity: 0 } : { opacity: 0, y: -8 }}
              transition={{ duration: reducedMotion ? 0 : 0.2 }}
              className="fixed top-20 left-1/2 -translate-x-1/2 z-50 bg-[#081329]/95 border border-cyan-400/60 shadow-[0_0_25px_rgba(6,182,212,0.4)] text-cyan-200 px-4 py-2.5 rounded-xl font-mono-hud text-xs flex items-center gap-2 backdrop-blur-md"
            >
              <Sparkles className="w-4 h-4 text-cyan-300 animate-spin" />
              <span>{actionToast}</span>
            </motion.div>
          )}
        </AnimatePresence>

        {/* Floating Quick-Action Buttons */}
        <aside
          aria-label="Quick Actions"
          className="fixed bottom-20 lg:bottom-6 right-4 sm:right-6 z-40 flex flex-col gap-2.5 items-end pointer-events-auto"
        >
          <button
            type="button"
            id="float-focus-timer-btn"
            data-testid="float-focus-timer-btn"
            aria-label="10-Minute Focus Mode Timer"
            onClick={triggerFocusTimer}
            className={`flex items-center gap-2 px-3.5 py-2 rounded-xl backdrop-blur-md shadow-lg border transition-all duration-300 cursor-pointer font-mono-hud text-xs ${
              focusActive
                ? 'bg-amber-500/20 border-amber-400 text-amber-200 shadow-[0_0_20px_rgba(245,158,11,0.4)] animate-pulse'
                : 'bg-[#081329]/90 border-cyan-500/40 text-cyan-300 hover:bg-cyan-500/20 hover:border-cyan-400 shadow-[0_0_15px_rgba(6,182,212,0.25)]'
            }`}
          >
            <Clock className={`w-4 h-4 ${focusActive ? 'text-amber-300' : 'text-cyan-400'}`} />
            <span>
              {focusActive
                ? `FOCUS: ${Math.floor(focusSecondsLeft / 60)}:${(focusSecondsLeft % 60).toString().padStart(2, '0')}`
                : '10m Focus'}
            </span>
          </button>

          <button
            type="button"
            id="float-save-idea-btn"
            data-testid="float-save-idea-btn"
            aria-label="Save Current Idea"
            onClick={triggerSaveIdea}
            className="flex items-center gap-2 px-3.5 py-2 rounded-xl bg-[#081329]/90 border border-violet-500/40 text-violet-300 hover:bg-violet-500/20 hover:border-violet-400 backdrop-blur-md shadow-[0_0_15px_rgba(168,85,247,0.25)] transition-all duration-300 cursor-pointer font-mono-hud text-xs"
          >
            <Sparkles className="w-4 h-4 text-violet-400" />
            <span>Save Idea</span>
          </button>
        </aside>

        <CommandPaletteModal
          isOpen={paletteOpen}
          onClose={() => setPaletteOpen(false)}
          reducedMotion={reducedMotion}
          onNavigate={onNavigate}
          onActivateVoice={handleCorePrimaryAction}
          onRunProtocol={onRunProtocol}
          onToggleHudPanels={() => setShowHudPanels((v) => !v)}
          onSelectCoreMode={handleSelectCenterVisual}
          onStartFocusTimer={triggerFocusTimer}
        />
      </div>
    );
  }

  // =========================================================================
  // CLASSIC MODE DASHBOARD (?classic=1 or Classic Toggle, branded AM AI)
  // =========================================================================
  const summaryStatusBadge = (() => {
    switch (startupSummaryStatus) {
      case 'speaking':
        return { label: 'SPEAKING', cls: 'bg-cyan-500/20 border-cyan-400/60 text-cyan-200' };
      case 'paused':
        return { label: 'PAUSED', cls: 'bg-amber-500/20 border-amber-400/60 text-amber-200' };
      case 'awaiting_gesture':
        return { label: 'TAP TO PLAY', cls: 'bg-amber-500/20 border-amber-400/70 text-amber-200' };
      case 'preparing':
        return { label: 'PREPARING', cls: 'bg-sky-500/15 border-sky-400/50 text-sky-200' };
      case 'completed':
        return { label: 'DELIVERED', cls: 'bg-emerald-500/15 border-emerald-400/50 text-emerald-200' };
      case 'muted':
        return { label: 'MUTED', cls: 'bg-slate-800 border-slate-600 text-slate-300' };
      case 'disabled':
        return { label: 'MANUAL', cls: 'bg-slate-900 border-slate-700 text-slate-400' };
      case 'unsupported':
        return { label: 'TEXT ONLY', cls: 'bg-slate-900 border-slate-700 text-slate-400' };
      default:
        return { label: 'READY', cls: 'bg-cyan-500/10 border-cyan-400/40 text-cyan-200' };
    }
  })();

  const aiCoreOverview = [
    {
      label: 'AM AI Core',
      value: isThinking ? 'Thinking' : connectionState === 'offline' ? 'Standby' : 'Active',
      tone: connectionState === 'offline' ? 'text-amber-300' : 'text-cyan-300',
    },
    {
      label: 'Memory',
      value: `Connected (${memories.length})`,
      tone: 'text-emerald-300',
    },
    {
      label: 'Voice',
      value: isListening
        ? 'Listening'
        : isSpeaking
          ? 'Speaking'
          : speechRecognitionSupported
            ? 'Online'
            : 'TTS Only',
      tone: isListening ? 'text-rose-300' : 'text-cyan-300',
    },
    {
      label: 'Agents',
      value: `Running (${6 + customAgents.length})`,
      tone: 'text-sky-300',
    },
    {
      label: 'Engine',
      value: activeEngine,
      tone: connectionState === 'online' ? 'text-emerald-300' : 'text-amber-300',
    },
    {
      label: 'System',
      value: securityReport.defconLevel === 1 ? 'Lockdown' : 'Optimal',
      tone: securityReport.defconLevel === 1 ? 'text-rose-300' : 'text-emerald-300',
    },
  ];

  const activeAgentCards: Array<{
    name: string;
    role: string;
    status: string;
    icon: React.ComponentType<{ className?: string }>;
    color: string;
    onClick: () => void;
  }> = [
    {
      name: 'Coding Agent',
      role: 'DUM-E • Code & Build',
      status: 'ACTIVE',
      icon: Code2,
      color: 'text-amber-300 border-amber-400/30',
      onClick: () => onSelectAgentAndChat('DUM_E_ENGINEER'),
    },
    {
      name: 'Research Agent',
      role: 'VERONICA • Web Intel',
      status: 'READY',
      icon: Search,
      color: 'text-cyan-300 border-cyan-400/30',
      onClick: () => onSelectAgentAndChat('VERONICA_RESEARCH', true),
    },
    {
      name: 'Memory Agent',
      role: `${memories.length} Vault Directives`,
      status: 'SYNCED',
      icon: Database,
      color: 'text-emerald-300 border-emerald-400/30',
      onClick: () => onNavigate('memory'),
    },
    {
      name: 'Browser Agent',
      role: 'Search & Tool Bridges',
      status: 'ONLINE',
      icon: Globe,
      color: 'text-sky-300 border-sky-400/30',
      onClick: () => onNavigate('plugins'),
    },
    {
      name: 'Task Agent',
      role: 'FRIDAY • Schedule Ops',
      status: 'RUNNING',
      icon: ListTodo,
      color: 'text-violet-300 border-violet-400/30',
      onClick: () => onSelectAgentAndChat('FRIDAY_COORDINATOR'),
    },
    {
      name: 'System Agent',
      role: 'HOMER • Telemetry/SEC',
      status: 'GUARD',
      icon: Shield,
      color: 'text-rose-300 border-rose-400/30',
      onClick: () => onSelectAgentAndChat('HOMER_DIAGNOSTICS'),
    },
  ];

  const batteryAvailable = telemetry.batteryPercent !== null;
  const batteryLevel = batteryAvailable ? Math.max(0, Math.min(100, telemetry.batteryPercent!)) : null;
  const isCharging = telemetry.isCharging === true;
  const arcRadius = 42;
  const arcCircumference = 2 * Math.PI * arcRadius;
  const arcDashOffset =
    batteryLevel !== null ? arcCircumference * (1 - batteryLevel / 100) : arcCircumference * 0.25;
  const arcStrokeColor = !batteryAvailable
    ? '#64748b'
    : isCharging
      ? '#10b981'
      : (batteryLevel ?? 100) <= 20
        ? '#f43f5e'
        : (batteryLevel ?? 100) <= 40
          ? '#fbbf24'
          : '#00f0ff';

  return (
    <div data-testid="am-classic-dashboard" className="space-y-4 pb-16 lg:pb-2">
      <div className="flex flex-wrap items-center justify-between gap-2 px-3 py-2 rounded-xl bg-amber-500/10 border border-amber-400/35">
        <span className="font-mono-hud text-xs text-amber-200">
          AM AI CLASSIC MODE — Preserved Classic Workspace (?classic=1)
        </span>
        {onToggleClassicMode && (
          <button
            type="button"
            onClick={onToggleClassicMode}
            className="px-3 py-1 rounded-lg bg-[#00E5FF] text-[#02050B] font-mono-hud text-[10px] font-bold cursor-pointer"
          >
            RETURN TO COSMIC HUD
          </button>
        )}
      </div>

      <div
        className={`grid gap-4 ${
          layoutMode === 'focus'
            ? 'grid-cols-1 max-w-4xl mx-auto'
            : layoutMode === 'compact'
              ? 'grid-cols-1 lg:grid-cols-2'
              : 'grid-cols-1 lg:grid-cols-12'
        }`}
      >
        {layoutMode !== 'focus' && (
          <div className={`${layoutMode === 'compact' ? '' : 'lg:col-span-3'} space-y-4`}>
            <div className="glass-panel rounded-2xl p-4 space-y-3 border border-cyan-500/25">
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-2">
                  <Cpu className="w-4 h-4 text-cyan-300" />
                  <h3 className="font-mono-hud text-xs font-bold text-cyan-300 tracking-wider">
                    AM AI CORE OVERVIEW
                  </h3>
                </div>
                <span className="w-2 h-2 rounded-full bg-cyan-400 animate-pulse" />
              </div>

              <div className="grid grid-cols-2 gap-2">
                {aiCoreOverview.map((item) => (
                  <div
                    key={item.label}
                    className="rounded-xl bg-[#040916] border border-slate-800/90 px-2.5 py-2"
                  >
                    <p className="font-mono-hud text-[9px] text-slate-400 uppercase">{item.label}</p>
                    <p className={`font-mono-hud text-[11px] font-bold mt-0.5 truncate ${item.tone}`}>
                      {item.value}
                    </p>
                  </div>
                ))}
              </div>
            </div>

            <div className="glass-panel rounded-2xl p-4 space-y-2.5 border border-cyan-500/20">
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-2">
                  <Bot className="w-4 h-4 text-sky-300" />
                  <h3 className="font-mono-hud text-xs font-bold text-sky-300 tracking-wider">
                    ACTIVE AGENTS
                  </h3>
                </div>
                <button
                  type="button"
                  onClick={() => onNavigate('multi_agent')}
                  className="font-mono-hud text-[10px] text-cyan-300 hover:text-cyan-200 cursor-pointer"
                >
                  Hub →
                </button>
              </div>
              <div className="grid grid-cols-1 gap-2">
                {activeAgentCards.map((card) => {
                  const Icon = card.icon;
                  return (
                    <button
                      key={card.name}
                      type="button"
                      onClick={card.onClick}
                      className={`w-full text-left p-2.5 rounded-xl bg-[#040916] hover:bg-cyan-500/10 border transition-all flex items-center gap-2.5 cursor-pointer ${card.color}`}
                    >
                      <Icon className="w-4 h-4 shrink-0" />
                      <div className="min-w-0 flex-1">
                        <p className="text-xs font-semibold text-slate-100 truncate">{card.name}</p>
                        <p className="text-[10px] text-slate-400 truncate">{card.role}</p>
                      </div>
                    </button>
                  );
                })}
              </div>
            </div>

            <LlmStatusPanel
              connectionState={connectionState}
              onConfigureSettings={() => onNavigate('settings')}
            />
          </div>
        )}

        <div
          className={`${
            layoutMode === 'focus'
              ? ''
              : layoutMode === 'compact'
                ? 'lg:col-span-2'
                : 'lg:col-span-6'
          } space-y-4`}
        >
          {!startupSummaryDismissed && (
            <section className="glass-panel rounded-2xl p-4 space-y-3 border border-cyan-400/35">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex items-center gap-2">
                  <Volume2 className="w-4 h-4 text-cyan-300" />
                  <h2 className="font-mono-hud text-xs font-bold text-cyan-300 tracking-wider">
                    AM AI DAILY VOICE SUMMARY
                  </h2>
                  <span
                    className={`px-2 py-0.5 rounded-full border font-mono-hud text-[9px] font-bold ${summaryStatusBadge.cls}`}
                  >
                    {summaryStatusBadge.label}
                  </span>
                </div>
                <div className="flex items-center gap-1.5">
                  <button
                    type="button"
                    onClick={() => onSpeakBriefing(speakableBriefing)}
                    className="px-3 py-1 rounded-lg bg-cyan-400 text-[#02040A] font-mono-hud text-[10px] font-bold cursor-pointer"
                  >
                    PLAY
                  </button>
                  <button
                    type="button"
                    onClick={onDismissStartupSummary}
                    className="p-1 text-slate-400 hover:text-white cursor-pointer"
                  >
                    <X className="w-3.5 h-3.5" />
                  </button>
                </div>
              </div>
              <p className="text-xs text-slate-200 bg-[#040916]/85 border border-slate-800 rounded-xl px-3 py-2">
                {speakableBriefing}
              </p>
            </section>
          )}

          <div className="glass-panel-glow rounded-2xl p-5">
            <div className="flex flex-wrap items-center justify-between gap-2 pb-2">
              <div>
                <p className="font-mono-hud text-[10px] tracking-[0.22em] text-cyan-400">
                  AM AI – COSMIC INTELLIGENCE (CLASSIC VIEW)
                </p>
                <h1 className="font-display text-lg sm:text-xl font-bold tracking-wider text-slate-100">
                  {dailyBriefing?.greeting || 'Welcome back to AM AI, Sir.'}
                </h1>
              </div>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={() =>
                    handleSelectCenterVisual(
                      activeCenterVisual === 'hologram_3d' ? 'arc_reactor' : 'hologram_3d'
                    )
                  }
                  className="px-2.5 py-1.5 rounded-lg bg-[#071326] border border-cyan-500/40 font-mono-hud text-[10px] text-cyan-200 cursor-pointer"
                >
                  {activeCenterVisual === 'hologram_3d' ? '2D CORE' : '3D HOLOGRAM'}
                </button>
                <button
                  type="button"
                  onClick={() => onNavigate('chat')}
                  className="px-3.5 py-2 rounded-xl bg-cyan-400 text-[#02040A] font-display text-[11px] font-bold cursor-pointer"
                >
                  AI CHAT
                </button>
              </div>
            </div>
            <div className="h-[260px] sm:h-[300px] w-full">
              {activeCenterVisual === 'hologram_3d' ? (
                <HologramSphere3D
                  size="md"
                  powerSaving={powerSaving}
                  onClick={isListening ? onStopListening : onTalkToJarvis}
                />
              ) : (
                <QuantumCoreCanvas
                  audioPulse={isListening || isSpeaking ? Math.max(0.35, audioLevel) : audioLevel}
                  nodeCount={64}
                  reducedMotion={reducedMotion}
                  showCoreLabel={true}
                />
              )}
            </div>
          </div>

          <div className="glass-panel rounded-2xl p-4 space-y-3 border border-cyan-500/25">
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-2.5">
              <button
                type="button"
                onClick={() => onNavigate('productivity')}
                className="p-3 rounded-xl bg-cyan-500/15 border border-cyan-400/40 text-left cursor-pointer"
              >
                <Plus className="w-4 h-4 text-cyan-300" />
                <p className="text-xs font-semibold text-slate-100 mt-1">Start New Task</p>
              </button>
              <button
                type="button"
                onClick={() => onNavigate('productivity')}
                className="p-3 rounded-xl bg-[#070F20] border border-slate-700 text-left cursor-pointer"
              >
                <Calendar className="w-4 h-4 text-amber-300" />
                <p className="text-xs font-semibold text-slate-100 mt-1">Tasks &amp; Notes</p>
              </button>
              <button
                type="button"
                onClick={isListening ? onStopListening : onTalkToJarvis}
                className="p-3 rounded-xl bg-[#070F20] border border-slate-700 text-left cursor-pointer"
              >
                <Mic className="w-4 h-4 text-cyan-300" />
                <p className="text-xs font-semibold text-slate-100 mt-1">Voice</p>
              </button>
              <button
                type="button"
                onClick={onRunWorkflow}
                className="p-3 rounded-xl bg-[#070F20] border border-slate-700 text-left cursor-pointer"
              >
                <Play className="w-4 h-4 text-violet-300" />
                <p className="text-xs font-semibold text-slate-100 mt-1">Workflows</p>
              </button>
            </div>
          </div>

          <CommandCenterQuickActionBar
            quickActions={resolvedQuickActions}
            onExecuteQuickAction={handleExecuteQuickAction}
            onUpdateQuickActions={handleQuickActionsChange}
            variant="classic"
          />
          <button
            type="button"
            data-testid="home-freefall-card-classic"
            onClick={() => onNavigate('freefall', { navKey: 'freefall' })}
            className="w-full rounded-xl bg-[#070F20] border border-cyan-400/45 hover:border-cyan-300 px-4 py-3 flex items-center justify-between gap-3 text-left cursor-pointer transition-colors"
          >
            <div className="flex items-center gap-2.5 min-w-0">
              <Eye className="w-4 h-4 text-cyan-300 shrink-0" />
              <div className="min-w-0">
                <span className="font-mono-hud text-xs font-bold text-cyan-200">FREEFALL • GUIDE FIRST</span>
                <p className="text-[11px] text-slate-400 truncate">Live screen guidance, Readiness Doctor &amp; local JSON/JSONL export</p>
              </div>
            </div>
            <ArrowRight className="w-4 h-4 text-cyan-300 shrink-0" />
          </button>
          {actionToast && (
            <div
              role="status"
              aria-live="polite"
              className="px-4 py-2 rounded-xl bg-[#081329]/95 border border-cyan-400/60 shadow-[0_0_20px_rgba(6,182,212,0.3)] text-cyan-200 font-mono-hud text-xs flex items-center gap-2"
            >
              <Sparkles className="w-3.5 h-3.5 text-cyan-300 shrink-0" />
              <span>{actionToast}</span>
            </div>
          )}
        </div>

        {layoutMode !== 'focus' && (
          <div className={`${layoutMode === 'compact' ? 'lg:col-span-1' : 'lg:col-span-3'} space-y-4`}>
            <LiveIntelligenceFeedPanel
              sessions={sessions}
              tasks={tasks}
              securityLogs={securityLogs}
              collaborationLogs={collaborationLogs}
              onNavigate={(scr) => onNavigate(scr)}
            />
            <MissionTimelinePanel
              tasks={tasks}
              onToggleTask={onToggleTask}
              onOpenCalendar={() => onNavigate('productivity', { productivityFilter: 'ALL' })}
            />
            <SystemMonitorPanel telemetry={telemetry} onOpenTelemetry={() => onNavigate('telemetry')} />
            <MemoryInsightsPanel
              memories={memories}
              sessions={sessions}
              toolCallCount={toolCallCount}
              onViewMemoryMap={() => onNavigate('memory')}
            />
            <div className="glass-panel rounded-2xl p-3 flex items-center gap-3">
              <Zap className="w-5 h-5 text-cyan-300" />
              <div className="font-mono-hud text-xs">
                <p className="text-slate-400">POWER BUS</p>
                <p className="font-bold text-cyan-200">
                  {batteryLevel !== null ? `${batteryLevel}%` : 'NOMINAL (BROWSER)'}
                </p>
              </div>
              <svg viewBox="0 0 120 120" className="w-12 h-12 ml-auto -rotate-90">
                <circle cx="60" cy="60" r={arcRadius} fill="none" stroke="#0f172a" strokeWidth="8" />
                <circle
                  cx="60"
                  cy="60"
                  r={arcRadius}
                  fill="none"
                  stroke={arcStrokeColor}
                  strokeWidth="8"
                  strokeDasharray={arcCircumference}
                  strokeDashoffset={arcDashOffset}
                />
              </svg>
            </div>
          </div>
        )}
      </div>

      <CommandCenterBottomBar
        telemetry={telemetry}
        dailyBriefing={dailyBriefing}
        briefingLoading={briefingLoading}
        isListening={isListening}
        isSpeaking={isSpeaking}
        isThinking={isThinking}
        audioLevel={audioLevel}
        transcript={transcript}
        voiceError={voiceError}
        speechRecognitionSupported={speechRecognitionSupported}
        reducedMotion={reducedMotion}
        activeEngine={activeEngine}
        mediaPlayingTitle={mediaPlayingTitle}
        isMediaPlaying={isMediaPlaying}
        onMediaPlayPause={onMediaPlayPause}
        onMediaNext={onMediaNext}
        onMediaPrev={onMediaPrev}
        onSubmitCommand={onSubmitCommand}
        onTalkToJarvis={onTalkToJarvis}
        onStopListening={onStopListening}
        onStopSpeaking={onStopSpeaking}
        onExecutiveBriefing={() => onSpeakBriefing(speakableBriefing)}
      />

      {/* Floating Action Toast Notification */}
      {actionToast && (
        <div
          role="status"
          aria-live="polite"
          className="fixed top-20 left-1/2 -translate-x-1/2 z-50 bg-[#081329]/95 border border-cyan-400/60 shadow-[0_0_25px_rgba(6,182,212,0.4)] text-cyan-200 px-4 py-2.5 rounded-xl font-mono-hud text-xs flex items-center gap-2 backdrop-blur-md transition-all duration-300"
        >
          <Sparkles className="w-4 h-4 text-cyan-300 animate-spin" />
          <span>{actionToast}</span>
        </div>
      )}

      {/* Floating Quick-Action Buttons */}
      <aside
        aria-label="Quick Actions"
        className="fixed bottom-24 right-5 z-40 flex flex-col gap-2.5 items-end pointer-events-auto"
      >
        <button
          type="button"
          id="float-focus-timer-btn"
          data-testid="float-focus-timer-btn"
          aria-label="10-Minute Focus Mode Timer"
          onClick={triggerFocusTimer}
          className={`flex items-center gap-2 px-3.5 py-2 rounded-xl backdrop-blur-md shadow-lg border transition-all duration-300 cursor-pointer font-mono-hud text-xs ${
            focusActive
              ? 'bg-amber-500/20 border-amber-400 text-amber-200 shadow-[0_0_20px_rgba(245,158,11,0.4)] animate-pulse'
              : 'bg-[#081329]/90 border-cyan-500/40 text-cyan-300 hover:bg-cyan-500/20 hover:border-cyan-400 shadow-[0_0_15px_rgba(6,182,212,0.25)]'
          }`}
        >
          <Clock className={`w-4 h-4 ${focusActive ? 'text-amber-300' : 'text-cyan-400'}`} />
          <span>
            {focusActive
              ? `FOCUS: ${Math.floor(focusSecondsLeft / 60)}:${(focusSecondsLeft % 60).toString().padStart(2, '0')}`
              : '10m Focus'}
          </span>
        </button>

        <button
          type="button"
          id="float-save-idea-btn"
          data-testid="float-save-idea-btn"
          aria-label="Save Current Idea"
          onClick={triggerSaveIdea}
          className="flex items-center gap-2 px-3.5 py-2 rounded-xl bg-[#081329]/90 border border-violet-500/40 text-violet-300 hover:bg-violet-500/20 hover:border-violet-400 backdrop-blur-md shadow-[0_0_15px_rgba(168,85,247,0.25)] transition-all duration-300 cursor-pointer font-mono-hud text-xs"
        >
          <Sparkles className="w-4 h-4 text-violet-400" />
          <span>Save Idea</span>
        </button>
      </aside>
    </div>
  );
};
