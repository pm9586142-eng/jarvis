import React, { useEffect, useState } from 'react';
import {
  Activity,
  Check,
  ChevronDown,
  ChevronUp,
  Compass,
  Edit3,
  Globe,
  Music,
  Plus,
  Power,
  Rocket,
  RotateCcw,
  ShieldAlert,
  SlidersHorizontal,
  Sparkles,
  Sun,
  Terminal,
  Trash2,
  X,
  Zap,
} from 'lucide-react';
import {
  requiresUserConfirmation,
  validateSafeWebUrl,
} from '../services/automation';
import { DEFAULT_QUICK_ACTIONS } from '../services/storage';
import { QuickActionItem, ScreenId, SignatureProtocolId } from '../types/jarvis';

interface CommandCenterQuickActionBarProps {
  quickActions: QuickActionItem[];
  onExecuteQuickAction: (action: QuickActionItem) => void;
  onUpdateQuickActions: (next: QuickActionItem[]) => void;
  variant?: 'cosmic' | 'classic';
}

const MODULE_OPTIONS: Array<{ value: ScreenId; label: string }> = [
  { value: 'chat', label: 'AI Chat' },
  { value: 'voice', label: 'Voice HUD' },
  { value: 'messages', label: 'Messages' },
  { value: 'research', label: 'Research Studio' },
  { value: 'productivity', label: 'Tasks & Notes' },
  { value: 'memory', label: 'Memory Vault' },
  { value: 'automation', label: 'Automation Hub' },
  { value: 'security', label: 'Security Center' },
  { value: 'telemetry', label: 'System Diagnostics' },
  { value: 'media_control', label: 'AM Player & Browser' },
  { value: 'video_studio', label: 'Omni Video Studio' },
  { value: 'music_studio', label: 'Lyria Music Core' },
  { value: 'decision_center', label: 'Decision Center' },
  { value: 'settings', label: 'Settings' },
];

const PROTOCOL_OPTIONS: Array<{
  value: SignatureProtocolId;
  label: string;
  description: string;
}> = [
  { value: 'GOOD_MORNING', label: 'Good Morning', description: 'Sync morning briefing & vocal summary' },
  { value: 'FOCUS', label: 'Focus Mode', description: 'Start 10-min focus timer & focus scene' },
  { value: 'MUSIC', label: 'Music Mode', description: 'Resume media or launch AM Player' },
  { value: 'DIAGNOSTICS', label: 'Diagnostics', description: 'Refresh live system diagnostics & telemetry' },
  { value: 'STANDBY', label: 'Standby', description: 'Stop voice capture and enter Cosmic Standby' },
];

const CURATED_PRESETS: QuickActionItem[] = [
  {
    id: 'preset_proto_morning',
    label: 'Good Morning',
    type: 'PROTOCOL',
    value: 'GOOD_MORNING',
  },
  {
    id: 'preset_proto_focus',
    label: 'Focus Mode',
    type: 'PROTOCOL',
    value: 'FOCUS',
  },
  {
    id: 'preset_proto_music',
    label: 'Music Mode',
    type: 'PROTOCOL',
    value: 'MUSIC',
  },
  {
    id: 'preset_proto_diag',
    label: 'Diagnostics',
    type: 'PROTOCOL',
    value: 'DIAGNOSTICS',
  },
  {
    id: 'preset_proto_standby',
    label: 'Standby',
    type: 'PROTOCOL',
    value: 'STANDBY',
    requiresConfirmation: true,
  },
  {
    id: 'preset_briefing',
    label: 'Daily Briefing',
    type: 'PROMPT',
    value: 'Give me a structured daily executive briefing with priorities and focus recommendations.',
  },
  {
    id: 'preset_messages',
    label: 'Open Messages',
    type: 'NAVIGATE',
    value: 'messages',
  },
  {
    id: 'preset_brainstorm',
    label: 'Brainstorm',
    type: 'PROMPT',
    value: 'Help me brainstorm 5 creative approaches and next steps for my top goal.',
  },
  {
    id: 'preset_video_studio',
    label: 'Generate Video',
    type: 'NAVIGATE',
    value: 'video_studio',
  },
];

function getQuickActionIcon(action: QuickActionItem) {
  if (action.type === 'PROTOCOL') {
    const id = action.value.trim().toUpperCase();
    if (id === 'GOOD_MORNING') return Sun;
    if (id === 'FOCUS') return Zap;
    if (id === 'MUSIC') return Music;
    if (id === 'DIAGNOSTICS') return Activity;
    if (id === 'STANDBY') return Power;
    return Rocket;
  }
  if (action.type === 'NAVIGATE') return Compass;
  if (action.type === 'WEBSITE') return Globe;
  return Sparkles;
}

function getQuickActionAccent(action: QuickActionItem): string {
  if (action.type === 'PROTOCOL') {
    const id = action.value.trim().toUpperCase();
    if (id === 'STANDBY') {
      return 'text-rose-300 border-rose-400/40 hover:border-rose-300/80 bg-rose-500/10';
    }
    if (id === 'DIAGNOSTICS') {
      return 'text-emerald-300 border-emerald-400/40 hover:border-emerald-300/80 bg-emerald-500/10';
    }
    if (id === 'MUSIC') {
      return 'text-violet-300 border-violet-400/40 hover:border-violet-300/80 bg-violet-500/10';
    }
    return 'text-amber-300 border-amber-400/40 hover:border-amber-300/80 bg-amber-500/10';
  }
  if (action.type === 'NAVIGATE') return 'text-violet-300 border-violet-400/35 hover:border-violet-300/70 bg-violet-500/10';
  if (action.type === 'WEBSITE') return 'text-emerald-300 border-emerald-400/35 hover:border-emerald-300/70 bg-emerald-500/10';
  return 'text-[#00E5FF] border-cyan-400/35 hover:border-[#00E5FF]/80 bg-cyan-500/10';
}

export const CommandCenterQuickActionBar: React.FC<CommandCenterQuickActionBarProps> = ({
  quickActions,
  onExecuteQuickAction,
  onUpdateQuickActions,
  variant = 'cosmic',
}) => {
  const [showCustomizer, setShowCustomizer] = useState(false);
  const [pendingConfirmAction, setPendingConfirmAction] = useState<QuickActionItem | null>(null);

  // Modal form state
  const [editingId, setEditingId] = useState<string | null>(null);
  const [formLabel, setFormLabel] = useState('');
  const [formType, setFormType] = useState<QuickActionItem['type']>('PROMPT');
  const [formValue, setFormValue] = useState('');
  const [formConfirm, setFormConfirm] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);

  useEffect(() => {
    if (!showCustomizer) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setShowCustomizer(false);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [showCustomizer]);

  const resetForm = () => {
    setEditingId(null);
    setFormLabel('');
    setFormType('PROMPT');
    setFormValue('');
    setFormConfirm(false);
    setFormError(null);
  };

  const openCustomizer = (focusAdd = false) => {
    if (focusAdd) resetForm();
    setShowCustomizer(true);
  };

  const handleTriggerAction = (action: QuickActionItem) => {
    const needsConfirm = requiresUserConfirmation(
      `${action.label} ${action.value}`,
      Boolean(action.requiresConfirmation)
    );
    if (needsConfirm) {
      setPendingConfirmAction(action);
      return;
    }
    onExecuteQuickAction(action);
  };

  const handleSaveForm = (e: React.FormEvent) => {
    e.preventDefault();
    const cleanLabel = formLabel.trim().slice(0, 48);
    let cleanValue = formValue.trim();

    if (!cleanLabel) {
      setFormError('Please enter a short button label.');
      return;
    }

    if (formType === 'WEBSITE') {
      const check = validateSafeWebUrl(cleanValue);
      if (!check.ok || !check.url) {
        setFormError(check.error || 'Please enter a valid https:// URL.');
        return;
      }
      cleanValue = check.url;
    } else if (!cleanValue) {
      setFormError(
        formType === 'NAVIGATE'
          ? 'Please select a target screen.'
          : formType === 'PROTOCOL'
            ? 'Please select a JARVIS protocol.'
            : 'Please enter the JARVIS command or prompt.'
      );
      return;
    }

    setFormError(null);

    if (editingId) {
      onUpdateQuickActions(
        quickActions.map((item) =>
          item.id === editingId
            ? {
                ...item,
                label: cleanLabel,
                type: formType,
                value: cleanValue,
                requiresConfirmation: formConfirm,
              }
            : item
        )
      );
    } else {
      const created: QuickActionItem = {
        id: `qa_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
        label: cleanLabel,
        type: formType,
        value: cleanValue,
        requiresConfirmation: formConfirm,
      };
      onUpdateQuickActions([...quickActions, created]);
    }
    resetForm();
  };

  const handleMove = (index: number, delta: -1 | 1) => {
    const target = index + delta;
    if (target < 0 || target >= quickActions.length) return;
    const next = [...quickActions];
    const [moved] = next.splice(index, 1);
    next.splice(target, 0, moved);
    onUpdateQuickActions(next);
  };

  const handleStartEdit = (item: QuickActionItem) => {
    setEditingId(item.id);
    setFormLabel(item.label);
    setFormType(item.type);
    setFormValue(item.value);
    setFormConfirm(Boolean(item.requiresConfirmation));
    setFormError(null);
  };

  const containerCls =
    variant === 'cosmic'
      ? 'w-full max-w-3xl rounded-2xl bg-[#071529]/75 backdrop-blur-xl border border-cyan-500/25 px-3.5 py-3 space-y-2.5 shadow-[0_8px_32px_rgba(0,0,0,0.35)]'
      : 'glass-panel rounded-2xl p-4 space-y-3 border border-cyan-500/25';

  return (
    <>
      <section
        data-testid="command-center-quick-actions-bar"
        aria-label="Customizable JARVIS Quick Actions"
        className={containerCls}
      >
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2 min-w-0">
            <Zap className="w-3.5 h-3.5 text-[#00E5FF] shrink-0" />
            <span className="font-mono-hud text-[10.5px] font-bold tracking-[0.16em] text-[#00E5FF] uppercase truncate">
              PROTOCOLS & COMMANDS
            </span>
            <span className="px-2 py-0.5 rounded-full bg-cyan-500/15 border border-cyan-400/30 font-mono-hud text-[10px] font-bold text-cyan-200">
              {quickActions.length}
            </span>
          </div>

          <button
            type="button"
            data-testid="quick-actions-customize-btn"
            onClick={() => openCustomizer(false)}
            className="min-h-[38px] px-3 py-1.5 rounded-xl bg-[#0B203B]/90 hover:bg-cyan-500/20 border border-cyan-400/35 hover:border-[#00E5FF] font-mono-hud text-[11px] font-semibold text-cyan-100 flex items-center gap-1.5 transition-colors cursor-pointer shrink-0"
          >
            <SlidersHorizontal className="w-3.5 h-3.5 text-[#00E5FF]" />
            <span>Customize</span>
          </button>
        </div>

        {quickActions.length === 0 ? (
          <button
            type="button"
            data-testid="quick-actions-empty-add-btn"
            onClick={() => openCustomizer(true)}
            className="w-full min-h-[46px] rounded-xl bg-[#040B17]/80 border border-dashed border-cyan-500/35 hover:border-[#00E5FF] text-xs text-slate-300 hover:text-cyan-200 flex items-center justify-center gap-2 transition-colors cursor-pointer"
          >
            <Plus className="w-4 h-4 text-[#00E5FF]" />
            <span>No quick commands pinned — Click to add your favorite JARVIS commands</span>
          </button>
        ) : (
          <div className="flex items-center gap-2 overflow-x-auto pb-0.5 scrollbar-thin">
            {quickActions.map((qa) => {
              const Icon = getQuickActionIcon(qa);
              const accentCls = getQuickActionAccent(qa);
              return (
                <button
                  key={qa.id}
                  type="button"
                  data-testid={`quick-action-pill-${qa.id}`}
                  onClick={() => handleTriggerAction(qa)}
                  title={
                    qa.type === 'PROTOCOL'
                      ? `Run protocol: ${qa.value}`
                      : qa.type === 'PROMPT'
                        ? `Run command: ${qa.value}`
                        : qa.type === 'NAVIGATE'
                          ? `Open module: ${qa.value}`
                          : `Open website: ${qa.value}`
                  }
                  className={`min-h-[44px] px-3.5 py-2 rounded-xl border backdrop-blur-md flex items-center gap-2 text-xs font-medium transition-all shrink-0 cursor-pointer ${accentCls}`}
                >
                  <Icon className="w-3.5 h-3.5 shrink-0" />
                  <span className="text-slate-100 whitespace-nowrap">{qa.label}</span>
                  {qa.type === 'PROTOCOL' && (
                    <span className="px-1.5 py-0.5 rounded bg-current/15 font-mono-hud text-[9px] font-bold tracking-wider">
                      PROTO
                    </span>
                  )}
                  {qa.requiresConfirmation && (
                    <ShieldAlert className="w-3 h-3 text-amber-300 shrink-0" />
                  )}
                </button>
              );
            })}

            <button
              type="button"
              data-testid="quick-actions-add-btn"
              onClick={() => openCustomizer(true)}
              aria-label="Add custom quick command"
              className="min-h-[44px] px-3 py-2 rounded-xl bg-[#040B17]/85 border border-cyan-500/25 hover:border-[#00E5FF] text-xs font-medium text-cyan-200 flex items-center gap-1.5 shrink-0 transition-colors cursor-pointer"
            >
              <Plus className="w-3.5 h-3.5 text-[#00E5FF]" />
              <span>Add</span>
            </button>
          </div>
        )}
      </section>

      {/* Confirmation Guard Modal */}
      {pendingConfirmAction && (
        <div
          className="fixed inset-0 z-50 bg-black/75 backdrop-blur-sm flex items-center justify-center p-4"
          onClick={() => setPendingConfirmAction(null)}
        >
          <div
            data-testid="quick-action-confirm-modal"
            className="w-full max-w-md rounded-2xl bg-[#071326] border border-amber-400/50 p-5 space-y-4 shadow-2xl"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-start justify-between gap-2">
              <div className="flex items-center gap-2">
                <ShieldAlert className="w-5 h-5 text-amber-300 shrink-0" />
                <div>
                  <p className="font-mono-hud text-[10px] font-bold tracking-wider text-amber-300">
                    CONFIRMATION REQUIRED
                  </p>
                  <h3 className="text-sm font-bold text-white mt-0.5">
                    Authorize “{pendingConfirmAction.label}”
                  </h3>
                </div>
              </div>
              <button
                type="button"
                onClick={() => setPendingConfirmAction(null)}
                aria-label="Cancel quick action"
                className="p-1.5 text-slate-400 hover:text-white cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            <p className="text-xs text-slate-300 bg-[#040B17] border border-slate-800 rounded-xl p-3 break-words">
              {pendingConfirmAction.type}: {pendingConfirmAction.value}
            </p>
            <div className="flex items-center justify-end gap-2">
              <button
                type="button"
                onClick={() => setPendingConfirmAction(null)}
                className="min-h-[42px] px-4 rounded-xl bg-[#040B17] border border-slate-700 text-xs font-medium text-slate-300 hover:text-white cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={() => {
                  const target = pendingConfirmAction;
                  setPendingConfirmAction(null);
                  onExecuteQuickAction(target);
                }}
                className="min-h-[42px] px-4 rounded-xl bg-[#00E5FF] text-[#02050B] font-bold text-xs cursor-pointer"
              >
                Execute Command
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Customize Quick Commands Modal */}
      {showCustomizer && (
        <div
          className="fixed inset-0 z-50 bg-black/75 backdrop-blur-sm flex items-center justify-center p-4"
          onClick={() => setShowCustomizer(false)}
        >
          <div
            data-testid="quick-actions-customizer-modal"
            className="w-full max-w-2xl max-h-[88dvh] flex flex-col rounded-2xl bg-[#071326] border border-cyan-400/45 shadow-2xl overflow-hidden"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="px-5 py-4 border-b border-cyan-500/20 flex items-center justify-between gap-3">
              <div className="flex items-center gap-2.5">
                <div className="w-9 h-9 rounded-xl bg-cyan-500/15 border border-cyan-400/40 flex items-center justify-center">
                  <Terminal className="w-4 h-4 text-[#00E5FF]" />
                </div>
                <div>
                  <h2 className="font-display text-sm font-bold tracking-wider text-white">
                    CUSTOMIZE QUICK COMMANDS
                  </h2>
                  <p className="text-xs text-slate-400">
                    Pin, reorder, or edit JARVIS commands in your Command Center bar
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => setShowCustomizer(false)}
                aria-label="Close quick commands customizer"
                className="min-w-[40px] min-h-[40px] rounded-xl text-slate-400 hover:text-white hover:bg-slate-800/70 flex items-center justify-center cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="p-5 overflow-y-auto space-y-5">
              {/* Curated JARVIS Presets */}
              <div className="space-y-2">
                <p className="font-mono-hud text-[10px] font-bold tracking-wider text-slate-400 uppercase">
                  Popular JARVIS Presets
                </p>
                <div className="flex flex-wrap gap-2">
                  {CURATED_PRESETS.map((preset) => {
                    const pinned = quickActions.some(
                      (q) => q.label.toLowerCase() === preset.label.toLowerCase() && q.type === preset.type
                    );
                    return (
                      <button
                        key={preset.id}
                        type="button"
                        disabled={pinned}
                        data-testid={`quick-action-preset-${preset.id}`}
                        onClick={() => {
                          onUpdateQuickActions([
                            ...quickActions,
                            {
                              ...preset,
                              id: `qa_${Date.now()}_${Math.random().toString(36).slice(2, 5)}`,
                            },
                          ]);
                        }}
                        className={`min-h-[38px] px-3 py-1.5 rounded-xl border text-xs font-medium flex items-center gap-1.5 transition-colors ${
                          pinned
                            ? 'bg-emerald-500/15 border-emerald-400/40 text-emerald-200 cursor-default'
                            : 'bg-[#040B17] border-cyan-500/30 hover:border-[#00E5FF] text-slate-200 cursor-pointer'
                        }`}
                      >
                        {pinned ? (
                          <Check className="w-3.5 h-3.5 text-emerald-400" />
                        ) : (
                          <Plus className="w-3.5 h-3.5 text-[#00E5FF]" />
                        )}
                        <span>{preset.label}</span>
                      </button>
                    );
                  })}
                </div>
              </div>

              {/* Add / Edit Form */}
              <form
                onSubmit={handleSaveForm}
                className="rounded-xl bg-[#040B17] border border-cyan-500/25 p-4 space-y-3"
              >
                <div className="flex items-center justify-between">
                  <p className="font-mono-hud text-[11px] font-bold text-[#00E5FF] tracking-wider">
                    {editingId ? 'EDIT QUICK COMMAND' : 'ADD NEW QUICK COMMAND'}
                  </p>
                  {editingId && (
                    <button
                      type="button"
                      onClick={resetForm}
                      className="text-xs text-slate-400 hover:text-white cursor-pointer"
                    >
                      Cancel edit
                    </button>
                  )}
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
                  <input
                    type="text"
                    data-testid="quick-action-label-input"
                    value={formLabel}
                    onChange={(e) => setFormLabel(e.target.value)}
                    placeholder="Button label (e.g., Standup Brief)"
                    className="min-h-[42px] bg-[#071326] border border-slate-700 focus:border-[#00E5FF] rounded-xl px-3 py-2 text-xs text-slate-100 focus:outline-none"
                  />
                  <select
                    data-testid="quick-action-type-select"
                    value={formType}
                    onChange={(e) => {
                      const nextType = e.target.value as QuickActionItem['type'];
                      setFormType(nextType);
                      setFormError(null);
                      if (nextType === 'NAVIGATE' && !MODULE_OPTIONS.some((m) => m.value === formValue)) {
                        setFormValue('chat');
                      } else if (nextType === 'PROTOCOL' && !PROTOCOL_OPTIONS.some((p) => p.value === formValue)) {
                        const firstProto = PROTOCOL_OPTIONS[0];
                        setFormValue(firstProto.value);
                        if (!formLabel.trim()) setFormLabel(firstProto.label);
                      } else if (
                        (nextType === 'PROMPT' || nextType === 'WEBSITE') &&
                        (MODULE_OPTIONS.some((m) => m.value === formValue) ||
                          PROTOCOL_OPTIONS.some((p) => p.value === formValue))
                      ) {
                        setFormValue('');
                      }
                    }}
                    aria-label="Quick command action type"
                    className="min-h-[42px] bg-[#071326] border border-slate-700 focus:border-[#00E5FF] rounded-xl px-3 py-2 font-mono-hud text-xs text-cyan-200 focus:outline-none"
                  >
                    <option value="PROTOCOL">RUN PROTOCOL</option>
                    <option value="PROMPT">RUN AI COMMAND</option>
                    <option value="NAVIGATE">OPEN MODULE</option>
                    <option value="WEBSITE">OPEN WEBSITE</option>
                  </select>
                </div>

                {formType === 'PROTOCOL' ? (
                  <div className="space-y-1.5">
                    <select
                      data-testid="quick-action-value-input"
                      value={PROTOCOL_OPTIONS.some((p) => p.value === formValue) ? formValue : 'GOOD_MORNING'}
                      onChange={(e) => {
                        const selected = PROTOCOL_OPTIONS.find((p) => p.value === e.target.value);
                        const isDefaultProtoLabel = PROTOCOL_OPTIONS.some((p) => p.label === formLabel.trim());
                        setFormValue(e.target.value);
                        if ((!formLabel.trim() || isDefaultProtoLabel) && selected) {
                          setFormLabel(selected.label);
                        }
                      }}
                      aria-label="Target JARVIS protocol"
                      className="w-full min-h-[42px] bg-[#071326] border border-slate-700 focus:border-[#00E5FF] rounded-xl px-3 py-2 text-xs text-slate-100 focus:outline-none"
                    >
                      {PROTOCOL_OPTIONS.map((opt) => (
                        <option key={opt.value} value={opt.value}>
                          {opt.label} — {opt.description}
                        </option>
                      ))}
                    </select>
                  </div>
                ) : formType === 'NAVIGATE' ? (
                  <div className="space-y-1.5">
                    <select
                      data-testid="quick-action-value-input"
                      value={formValue || 'chat'}
                      onChange={(e) => {
                        const selected = MODULE_OPTIONS.find((m) => m.value === e.target.value);
                        setFormValue(e.target.value);
                        if (!formLabel.trim() && selected) {
                          setFormLabel(selected.label);
                        }
                      }}
                      aria-label="Target AM AI screen"
                      className="w-full min-h-[42px] bg-[#071326] border border-slate-700 focus:border-[#00E5FF] rounded-xl px-3 py-2 text-xs text-slate-100 focus:outline-none"
                    >
                      {MODULE_OPTIONS.map((opt) => (
                        <option key={opt.value} value={opt.value}>
                          {opt.label} ({opt.value})
                        </option>
                      ))}
                    </select>
                  </div>
                ) : (
                  <input
                    type="text"
                    data-testid="quick-action-value-input"
                    value={formValue}
                    onChange={(e) => setFormValue(e.target.value)}
                    placeholder={
                      formType === 'WEBSITE'
                        ? 'https://example.com'
                        : 'Enter JARVIS command or prompt...'
                    }
                    className="w-full min-h-[42px] bg-[#071326] border border-slate-700 focus:border-[#00E5FF] rounded-xl px-3 py-2 text-xs text-slate-100 focus:outline-none"
                  />
                )}

                {formError && <p className="text-xs text-rose-300">{formError}</p>}

                <div className="flex flex-wrap items-center justify-between gap-3">
                  <label className="flex items-center gap-2 text-xs text-slate-300 cursor-pointer">
                    <input
                      type="checkbox"
                      checked={formConfirm}
                      onChange={(e) => setFormConfirm(e.target.checked)}
                      className="accent-[#00E5FF]"
                    />
                    <span>Ask confirmation before running</span>
                  </label>

                  <button
                    type="submit"
                    data-testid="quick-action-save-btn"
                    className="min-h-[42px] px-4 py-2 rounded-xl bg-gradient-to-r from-[#00E5FF] to-[#2F8BFF] text-[#02050B] font-display text-xs font-bold flex items-center gap-1.5 cursor-pointer"
                  >
                    {editingId ? <Check className="w-3.5 h-3.5" /> : <Plus className="w-3.5 h-3.5" />}
                    <span>{editingId ? 'Update Command' : 'Add Command'}</span>
                  </button>
                </div>
              </form>

              {/* Current Pinned Commands List */}
              <div className="space-y-2">
                <p className="font-mono-hud text-[10px] font-bold tracking-wider text-slate-400 uppercase">
                  Pinned Commands ({quickActions.length})
                </p>
                {quickActions.length === 0 ? (
                  <p className="text-xs text-slate-400">No quick commands configured.</p>
                ) : (
                  <div className="space-y-2">
                    {quickActions.map((item, idx) => (
                      <div
                        key={item.id}
                        data-testid={`quick-action-manage-row-${item.id}`}
                        className="rounded-xl bg-[#040B17] border border-slate-800 px-3 py-2.5 flex items-center justify-between gap-2"
                      >
                        <div className="min-w-0 flex-1">
                          <p className="text-xs font-semibold text-white truncate">{item.label}</p>
                          <p className="font-mono-hud text-[10px] text-slate-400 truncate mt-0.5">
                            {item.type} • {item.value}
                          </p>
                        </div>
                        <div className="flex items-center gap-1 shrink-0">
                          <button
                            type="button"
                            disabled={idx === 0}
                            onClick={() => handleMove(idx, -1)}
                            aria-label={`Move ${item.label} up`}
                            className="min-w-[36px] min-h-[36px] rounded-lg text-slate-300 hover:text-[#00E5FF] disabled:opacity-30 flex items-center justify-center cursor-pointer"
                          >
                            <ChevronUp className="w-4 h-4" />
                          </button>
                          <button
                            type="button"
                            disabled={idx === quickActions.length - 1}
                            onClick={() => handleMove(idx, 1)}
                            aria-label={`Move ${item.label} down`}
                            className="min-w-[36px] min-h-[36px] rounded-lg text-slate-300 hover:text-[#00E5FF] disabled:opacity-30 flex items-center justify-center cursor-pointer"
                          >
                            <ChevronDown className="w-4 h-4" />
                          </button>
                          <button
                            type="button"
                            onClick={() => handleStartEdit(item)}
                            aria-label={`Edit ${item.label}`}
                            className="min-w-[36px] min-h-[36px] rounded-lg text-slate-300 hover:text-[#00E5FF] flex items-center justify-center cursor-pointer"
                          >
                            <Edit3 className="w-3.5 h-3.5" />
                          </button>
                          <button
                            type="button"
                            onClick={() => {
                              onUpdateQuickActions(quickActions.filter((q) => q.id !== item.id));
                              if (editingId === item.id) resetForm();
                            }}
                            aria-label={`Delete ${item.label}`}
                            className="min-w-[36px] min-h-[36px] rounded-lg text-slate-400 hover:text-rose-400 flex items-center justify-center cursor-pointer"
                          >
                            <Trash2 className="w-3.5 h-3.5" />
                          </button>
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            </div>

            <div className="px-5 py-3.5 border-t border-cyan-500/20 flex items-center justify-between gap-2 bg-[#040B17]/80">
              <button
                type="button"
                data-testid="quick-action-reset-btn"
                onClick={() => {
                  onUpdateQuickActions(DEFAULT_QUICK_ACTIONS);
                  resetForm();
                }}
                className="min-h-[40px] px-3 py-1.5 rounded-xl border border-amber-400/40 text-amber-200 hover:bg-amber-500/10 text-xs font-medium flex items-center gap-1.5 cursor-pointer"
              >
                <RotateCcw className="w-3.5 h-3.5" />
                <span>Reset Defaults</span>
              </button>
              <button
                type="button"
                data-testid="quick-action-done-btn"
                onClick={() => setShowCustomizer(false)}
                className="min-h-[40px] px-5 py-1.5 rounded-xl bg-[#00E5FF] text-[#02050B] font-bold text-xs cursor-pointer"
              >
                Done
              </button>
            </div>
          </div>
        </div>
      )}
    </>
  );
};
