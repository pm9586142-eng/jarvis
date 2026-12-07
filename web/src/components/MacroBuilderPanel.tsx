import React, { useEffect, useState } from 'react';
import { DragDropProvider } from '@dnd-kit/react';
import { useSortable } from '@dnd-kit/react/sortable';
import { move } from '@dnd-kit/helpers';
import {
  ArrowDown,
  ArrowUp,
  BookMarked,
  ChevronDown,
  ChevronUp,
  Circle,
  Edit3,
  GripVertical,
  Mic,
  MicOff,
  Play,
  Plus,
  Sparkles,
  Square,
  Trash2,
  Wand2,
} from 'lucide-react';
import {
  createFocusPresetSteps,
  filterTemplatesByCategory,
  formatStepSummary,
  getStepTypeBadgeLabel,
  getTemplateCategories,
  instantiateTemplateSteps,
  MACRO_SCREEN_OPTIONS,
  MACRO_SMART_HOME_SCENE_OPTIONS,
  MACRO_TEMPLATES,
  MacroTemplate,
  reorderMacroSteps,
} from '../services/macros';
import { APPROVED_WEBSITES, validateSafeWebUrl } from '../services/automation';
import { MacroStep, MacroStepType, SmartDevice, VoiceMacro } from '../types/jarvis';

interface SortableMacroStepRowProps {
  step: MacroStep;
  index: number;
  totalCount: number;
  onMoveUp: () => void;
  onMoveDown: () => void;
  onRemove: () => void;
}

const SortableMacroStepRow: React.FC<SortableMacroStepRowProps> = ({
  step,
  index,
  totalCount,
  onMoveUp,
  onMoveDown,
  onRemove,
}) => {
  const { ref, handleRef, isDragging } = useSortable({
    id: step.id,
    index,
    disabled: totalCount <= 1,
  });

  return (
    <div
      ref={ref}
      data-testid={`macro-step-row-${index}`}
      className={`p-2.5 rounded-xl bg-[#040812] border flex items-center justify-between gap-2 transition-[border-color,box-shadow,background-color] duration-150 ${
        isDragging
          ? 'relative z-20 border-cyan-300 bg-[#081226] shadow-[0_0_24px_rgba(34,211,238,0.32)] ring-1 ring-cyan-400/60'
          : 'border-slate-800 hover:border-slate-700'
      }`}
    >
      <div className="flex items-center gap-2 min-w-0">
        <button
          ref={handleRef}
          type="button"
          disabled={totalCount <= 1}
          aria-label={`Drag to reorder step ${index + 1}`}
          title="Drag to reorder step"
          data-testid={`macro-step-drag-handle-${index}`}
          className={`p-1.5 rounded-lg transition-colors shrink-0 ${
            totalCount > 1
              ? isDragging
                ? 'text-cyan-300 cursor-grabbing'
                : 'text-slate-400 hover:text-cyan-300 cursor-grab active:cursor-grabbing'
              : 'text-slate-700 cursor-not-allowed opacity-40'
          }`}
        >
          <GripVertical className="w-4 h-4" />
        </button>
        <span className="w-6 h-6 rounded-lg bg-cyan-500/15 text-cyan-300 font-mono-hud text-[11px] font-bold flex items-center justify-center shrink-0">
          {index + 1}
        </span>
        <span className="font-mono-hud text-[10px] px-2 py-0.5 rounded bg-violet-500/15 text-violet-200 shrink-0">
          {getStepTypeBadgeLabel(step.type)}
        </span>
        <span className="text-xs text-slate-100 truncate">
          {formatStepSummary(step)}
        </span>
      </div>
      <div className="flex items-center gap-1 shrink-0">
        <button
          type="button"
          onClick={onMoveUp}
          disabled={index === 0}
          aria-label={`Move step ${index + 1} up`}
          className="p-1.5 rounded-lg text-slate-400 hover:text-white disabled:opacity-30 cursor-pointer"
        >
          <ArrowUp className="w-3.5 h-3.5" />
        </button>
        <button
          type="button"
          onClick={onMoveDown}
          disabled={index === totalCount - 1}
          aria-label={`Move step ${index + 1} down`}
          className="p-1.5 rounded-lg text-slate-400 hover:text-white disabled:opacity-30 cursor-pointer"
        >
          <ArrowDown className="w-3.5 h-3.5" />
        </button>
        <button
          type="button"
          onClick={onRemove}
          aria-label={`Remove step ${index + 1}`}
          className="p-1.5 rounded-lg text-slate-400 hover:text-rose-400 cursor-pointer"
        >
          <Trash2 className="w-3.5 h-3.5" />
        </button>
      </div>
    </div>
  );
};

interface MacroBuilderPanelProps {
  macros: VoiceMacro[];
  devices: SmartDevice[];
  isRecordingMacro: boolean;
  recordedSteps: MacroStep[];
  onStartRecording: () => void;
  onStopRecording: () => void;
  onUpdateRecordedSteps: (next: MacroStep[]) => void;
  onSaveMacro: (macro: {
    id?: string;
    name: string;
    triggerKeyword: string;
    enabled: boolean;
    steps: MacroStep[];
  }) => void;
  onRunMacro: (macro: VoiceMacro) => void;
  onToggleMacroEnabled: (macroId: string) => void;
  onDeleteMacro: (macroId: string) => void;
  onFlashNotice: (msg: string) => void;
}

export const MacroBuilderPanel: React.FC<MacroBuilderPanelProps> = ({
  macros,
  devices,
  isRecordingMacro,
  recordedSteps,
  onStartRecording,
  onStopRecording,
  onUpdateRecordedSteps,
  onSaveMacro,
  onRunMacro,
  onToggleMacroEnabled,
  onDeleteMacro,
  onFlashNotice,
}) => {
  const [editingMacroId, setEditingMacroId] = useState<string | null>(null);
  const [macroName, setMacroName] = useState('');
  const [triggerKeyword, setTriggerKeyword] = useState('');
  const [macroEnabled, setMacroEnabled] = useState(true);
  const [draftSteps, setDraftSteps] = useState<MacroStep[]>([]);
  const [stepType, setStepType] = useState<MacroStepType>('OPEN_SCREEN');
  const [stepTarget, setStepTarget] = useState<string>(MACRO_SCREEN_OPTIONS[0].value);
  const [stepParam, setStepParam] = useState('');
  const [formError, setFormError] = useState<string | null>(null);
  const [listeningKeyword, setListeningKeyword] = useState(false);
  const [showTemplateLibrary, setShowTemplateLibrary] = useState(false);
  const [selectedTemplateCategory, setSelectedTemplateCategory] = useState<string>('ALL');

  const handleImportTemplate = (template: MacroTemplate, append: boolean) => {
    const freshSteps = instantiateTemplateSteps(template);
    if (append && draftSteps.length > 0) {
      const combined = [...draftSteps, ...freshSteps];
      setDraftSteps(combined);
      onUpdateRecordedSteps(combined);
      if (!macroName.trim()) setMacroName(template.name);
      if (!triggerKeyword.trim()) setTriggerKeyword(template.suggestedKeyword);
      onFlashNotice(`Appended ${freshSteps.length} steps from "${template.name}".`);
    } else {
      setEditingMacroId(null);
      setMacroName(template.name);
      setTriggerKeyword(template.suggestedKeyword);
      setMacroEnabled(true);
      setDraftSteps(freshSteps);
      onUpdateRecordedSteps(freshSteps);
      onFlashNotice(`Imported "${template.name}" (${freshSteps.length} steps) into new macro.`);
    }
    setFormError(null);
    setShowTemplateLibrary(false);
  };
  const [showTemplateLibrary, setShowTemplateLibrary] = useState(false);
  const [selectedTemplateCategory, setSelectedTemplateCategory] = useState<string>('ALL');

  const handleImportTemplate = (template: MacroTemplate, append: boolean) => {
    const freshSteps = instantiateTemplateSteps(template);
    if (append && draftSteps.length > 0) {
      const combined = [...draftSteps, ...freshSteps];
      setDraftSteps(combined);
      onUpdateRecordedSteps(combined);
      if (!macroName.trim()) setMacroName(template.name);
      if (!triggerKeyword.trim()) setTriggerKeyword(template.suggestedKeyword);
      onFlashNotice(`Appended ${freshSteps.length} steps from "${template.name}".`);
    } else {
      setEditingMacroId(null);
      setMacroName(template.name);
      setTriggerKeyword(template.suggestedKeyword);
      setMacroEnabled(true);
      setDraftSteps(freshSteps);
      onUpdateRecordedSteps(freshSteps);
      onFlashNotice(`Imported "${template.name}" (${freshSteps.length} steps) into new macro.`);
    }
    setFormError(null);
    setShowTemplateLibrary(false);
  };

  // Sync live recorded steps into the editor whenever recording captures actions
  useEffect(() => {
    if (recordedSteps.length > 0 || isRecordingMacro) {
      setDraftSteps(recordedSteps);
    }
  }, [recordedSteps, isRecordingMacro]);

  type SpeechRecInstance = {
    lang: string;
    interimResults: boolean;
    maxAlternatives: number;
    onresult: ((ev: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void) | null;
    onerror: (() => void) | null;
    onend: (() => void) | null;
    start: () => void;
    stop: () => void;
  };
  type SpeechRecCtor = new () => SpeechRecInstance;

  const speechCtor: SpeechRecCtor | undefined =
    typeof window !== 'undefined'
      ? (
          window as unknown as {
            SpeechRecognition?: SpeechRecCtor;
            webkitSpeechRecognition?: SpeechRecCtor;
          }
        ).SpeechRecognition ||
        (
          window as unknown as {
            webkitSpeechRecognition?: SpeechRecCtor;
          }
        ).webkitSpeechRecognition
      : undefined;

  const handleCaptureKeywordVoice = () => {
    if (!speechCtor) {
      setFormError('Voice capture requires SpeechRecognition; type your trigger keyword directly.');
      return;
    }
    try {
      const rec = new speechCtor();
      rec.lang = 'en-US';
      rec.interimResults = false;
      rec.maxAlternatives = 1;
      setListeningKeyword(true);
      setFormError(null);
      rec.onresult = (ev) => {
        const spoken = String(ev.results?.[0]?.[0]?.transcript || '').trim();
        if (spoken) {
          setTriggerKeyword(spoken);
          if (!macroName.trim()) {
            setMacroName(
              spoken
                .split(/\s+/)
                .map((w) => w.charAt(0).toUpperCase() + w.slice(1))
                .join(' ')
            );
          }
        }
      };
      rec.onerror = () => setListeningKeyword(false);
      rec.onend = () => setListeningKeyword(false);
      rec.start();
    } catch {
      setListeningKeyword(false);
      setFormError('Could not start microphone capture.');
    }
  };

  const handleStepTypeChange = (nextType: MacroStepType) => {
    setStepType(nextType);
    setStepParam('');
    if (nextType === 'OPEN_SCREEN') {
      setStepTarget(MACRO_SCREEN_OPTIONS[0].value);
    } else if (nextType === 'SMART_HOME_SCENE') {
      setStepTarget(MACRO_SMART_HOME_SCENE_OPTIONS[0].value);
    } else if (nextType === 'SMART_HOME_DEVICE') {
      setStepTarget(devices[0]?.id || 'dev_lab_lights');
    } else if (nextType === 'OPEN_WEBSITE') {
      setStepTarget(APPROVED_WEBSITES[0]?.url || 'https://github.com');
    } else {
      setStepTarget('');
    }
  };

  const handleAddStep = () => {
    setFormError(null);
    let label = '';
    let cleanTarget = stepTarget.trim();
    const cleanParam = stepParam.trim();

    if (stepType === 'OPEN_SCREEN') {
      const opt = MACRO_SCREEN_OPTIONS.find((s) => s.value === cleanTarget);
      label = opt ? `Open ${opt.label}` : `Open ${cleanTarget}`;
    } else if (stepType === 'SMART_HOME_SCENE') {
      const opt = MACRO_SMART_HOME_SCENE_OPTIONS.find((s) => s.value === cleanTarget);
      label = opt?.label || `Smart Home Scene: ${cleanTarget}`;
    } else if (stepType === 'SMART_HOME_DEVICE') {
      const dev = devices.find((d) => d.id === cleanTarget);
      label = dev ? `Toggle ${dev.name}` : `Toggle ${cleanTarget}`;
    } else if (stepType === 'OPEN_WEBSITE') {
      const valid = validateSafeWebUrl(cleanTarget);
      if (!valid.ok || !valid.url) {
        setFormError(valid.error || 'Enter a valid HTTPS website URL.');
        return;
      }
      cleanTarget = valid.url;
      label = `Open ${new URL(cleanTarget).hostname}`;
    } else if (stepType === 'AI_PROMPT') {
      if (!cleanTarget) {
        setFormError('Enter a JARVIS AI command or prompt for this step.');
        return;
      }
      label = `Run AI: ${cleanTarget.slice(0, 48)}`;
    } else if (stepType === 'SPEAK_STATUS') {
      if (!cleanTarget) {
        setFormError('Enter the spoken confirmation message for this step.');
        return;
      }
      label = `Speak: ${cleanTarget.slice(0, 48)}`;
    }

    const nextStep: MacroStep = {
      id: `step_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
      type: stepType,
      label,
      target: cleanTarget,
      param: cleanParam || undefined,
    };
    const nextList = [...draftSteps, nextStep];
    setDraftSteps(nextList);
    onUpdateRecordedSteps(nextList);
    if (stepType === 'AI_PROMPT' || stepType === 'SPEAK_STATUS') {
      setStepTarget('');
      setStepParam('');
    }
  };

  const moveStep = (index: number, delta: -1 | 1) => {
    const next = reorderMacroSteps(draftSteps, index, index + delta);
    if (next !== draftSteps) {
      setDraftSteps(next);
      onUpdateRecordedSteps(next);
    }
  };

  const removeStep = (stepId: string) => {
    const next = draftSteps.filter((s) => s.id !== stepId);
    setDraftSteps(next);
    onUpdateRecordedSteps(next);
  };

  const handleLoadFocusPreset = () => {
    const presetSteps = createFocusPresetSteps();
    setEditingMacroId(null);
    setMacroName('Focus Lighting Routine');
    setTriggerKeyword('focus mode');
    setMacroEnabled(true);
    setDraftSteps(presetSteps);
    onUpdateRecordedSteps(presetSteps);
    setFormError(null);
    onFlashNotice('Loaded Focus Preset: Open Smart Home → Set Lights to Focus.');
  };

  const handleSaveSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    setFormError(null);
    if (!macroName.trim()) {
      setFormError('Enter a macro name (e.g. "Focus Lighting Routine").');
      return;
    }
    if (!triggerKeyword.trim()) {
      setFormError('Enter a custom voice keyword to trigger this macro.');
      return;
    }
    if (draftSteps.length === 0) {
      setFormError('Record or add at least one action step.');
      return;
    }
    if (isRecordingMacro) {
      onStopRecording();
    }
    onSaveMacro({
      id: editingMacroId || undefined,
      name: macroName.trim(),
      triggerKeyword: triggerKeyword.trim(),
      enabled: macroEnabled,
      steps: draftSteps,
    });
    setEditingMacroId(null);
    setMacroName('');
    setTriggerKeyword('');
    setMacroEnabled(true);
    setDraftSteps([]);
    onUpdateRecordedSteps([]);
  };

  const handleEditMacro = (macro: VoiceMacro) => {
    setEditingMacroId(macro.id);
    setMacroName(macro.name);
    setTriggerKeyword(macro.triggerKeyword);
    setMacroEnabled(macro.enabled);
    setDraftSteps(macro.steps);
    onUpdateRecordedSteps(macro.steps);
    setFormError(null);
  };

  const activeMacros = macros.filter((m) => !m.isDeleted);

  return (
    <div className="glass-panel-glow rounded-2xl p-5 space-y-5 border border-cyan-400/35">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <div className="flex items-center gap-2">
            <Wand2 className="w-4 h-4 text-cyan-300" />
            <h3 className="font-mono-hud text-xs font-bold text-cyan-300 tracking-wider">
              VOICE MACRO BUILDER ({activeMacros.length} SAVED)
            </h3>
          </div>
          <p className="text-xs text-slate-300 mt-1">
            Record live actions across AM AI—such as opening Smart Home and setting lights to Focus—then bind a custom voice keyword.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={handleLoadFocusPreset}
            className="px-3 py-2 rounded-xl bg-amber-400/15 border border-amber-400/40 hover:bg-amber-400/25 font-mono-hud text-[11px] text-amber-200 flex items-center gap-1.5 cursor-pointer"
          >
            <Sparkles className="w-3.5 h-3.5" />
            <span>FOCUS PRESET</span>
          </button>
          <button
            type="button"
            onClick={() => (isRecordingMacro ? onStopRecording() : onStartRecording())}
            className={`px-3.5 py-2 rounded-xl font-display text-xs font-bold flex items-center gap-1.5 cursor-pointer transition-colors ${
              isRecordingMacro
                ? 'bg-rose-500 hover:bg-rose-400 text-white'
                : 'bg-cyan-400 hover:bg-cyan-300 text-[#02040A]'
            }`}
          >
            {isRecordingMacro ? (
              <>
                <Square className="w-3.5 h-3.5 fill-current" />
                <span>STOP RECORDING ({draftSteps.length})</span>
              </>
            ) : (
              <>
                <Circle className="w-3.5 h-3.5 fill-rose-500 text-rose-500" />
                <span>RECORD LIVE MACRO</span>
              </>
            )}
          </button>
        </div>
      </div>

      {/* Quick Templates Strip + Expandable Template Library */}
      <div className="space-y-3">
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => setShowTemplateLibrary((v) => !v)}
            data-testid="macro-template-library-toggle"
            className="px-3 py-1.5 rounded-xl bg-cyan-500/10 border border-cyan-400/35 hover:bg-cyan-500/20 font-mono-hud text-[11px] text-cyan-200 flex items-center gap-1.5 cursor-pointer"
          >
            <BookMarked className="w-3.5 h-3.5" />
            <span>STEP TEMPLATES ({MACRO_TEMPLATES.length})</span>
            {showTemplateLibrary ? (
              <ChevronUp className="w-3.5 h-3.5" />
            ) : (
              <ChevronDown className="w-3.5 h-3.5" />
            )}
          </button>

          {MACRO_TEMPLATES.slice(0, 2).map((quickTpl) => (
            <button
              key={quickTpl.id}
              type="button"
              onClick={() => handleImportTemplate(quickTpl, false)}
              data-testid={`macro-quick-template-${quickTpl.id}`}
              className="px-3 py-1.5 rounded-xl bg-[#040812] border border-slate-700 hover:border-cyan-400/50 font-mono-hud text-[11px] text-slate-200 cursor-pointer transition-colors"
            >
              + {quickTpl.name}
            </button>
          ))}
        </div>

        {showTemplateLibrary && (
          <div
            data-testid="macro-template-library-panel"
            className="rounded-xl p-4 bg-[#040812]/90 border border-cyan-400/35 space-y-3"
          >
            <div className="flex flex-wrap items-center justify-between gap-2">
              <span className="font-mono-hud text-[11px] font-bold text-cyan-300 tracking-wider">
                STEP TEMPLATE LIBRARY
              </span>
              <div className="flex flex-wrap gap-1.5">
                {getTemplateCategories().map((cat) => (
                  <button
                    key={cat}
                    type="button"
                    onClick={() => setSelectedTemplateCategory(cat)}
                    data-testid={`macro-template-cat-${cat}`}
                    className={`px-2.5 py-1 rounded-lg font-mono-hud text-[10px] border cursor-pointer transition-colors ${
                      selectedTemplateCategory === cat
                        ? 'bg-cyan-400/20 border-cyan-400 text-cyan-200'
                        : 'bg-slate-900/80 border-slate-700 text-slate-400 hover:text-slate-200'
                    }`}
                  >
                    {cat}
                  </button>
                ))}
              </div>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
              {filterTemplatesByCategory(selectedTemplateCategory).map((tpl) => (
                <div
                  key={tpl.id}
                  data-testid={`macro-template-card-${tpl.id}`}
                  className="p-3.5 rounded-xl bg-[#060C1B] border border-slate-800 hover:border-cyan-400/40 space-y-2.5 flex flex-col justify-between"
                >
                  <div className="space-y-1.5">
                    <div className="flex items-center justify-between gap-2">
                      <span className="text-xs font-bold text-slate-100">{tpl.name}</span>
                      <span className="font-mono-hud text-[10px] px-2 py-0.5 rounded bg-amber-400/15 text-amber-200 border border-amber-400/30">
                        {tpl.category}
                      </span>
                    </div>
                    <p className="text-[11px] text-slate-400">{tpl.description}</p>
                    <p className="font-mono-hud text-[10px] text-cyan-300">
                      Voice: &ldquo;{tpl.suggestedKeyword}&rdquo; • {tpl.steps.length} steps
                    </p>
                    <div className="flex flex-wrap gap-1 pt-1">
                      {tpl.steps.map((s, idx) => (
                        <span
                          key={s.id}
                          className="text-[10px] px-2 py-0.5 rounded bg-slate-900 border border-slate-800 text-slate-300"
                        >
                          {idx + 1}. {formatStepSummary(s)}
                        </span>
                      ))}
                    </div>
                  </div>

                  <div className="flex items-center justify-end gap-2 pt-1">
                    {draftSteps.length > 0 && (
                      <button
                        type="button"
                        onClick={() => handleImportTemplate(tpl, true)}
                        data-testid={`macro-template-append-${tpl.id}`}
                        className="px-2.5 py-1.5 rounded-lg border border-cyan-400/40 hover:bg-cyan-400/15 font-mono-hud text-[10px] text-cyan-200 cursor-pointer"
                      >
                        + APPEND STEPS
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => handleImportTemplate(tpl, false)}
                      data-testid={`macro-template-use-${tpl.id}`}
                      className="px-3 py-1.5 rounded-lg bg-cyan-400 hover:bg-cyan-300 text-[#02040A] font-display text-[11px] font-bold cursor-pointer"
                    >
                      USE TEMPLATE
                    </button>
                  </div>
                </div>
              ))}
            </div>
          </div>
        )}
      </div>

      {/* Quick Templates Strip + Expandable Template Library */}
      <div className="space-y-3">
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => setShowTemplateLibrary((v) => !v)}
            data-testid="macro-template-library-toggle"
            className="px-3 py-1.5 rounded-xl bg-cyan-500/10 border border-cyan-400/35 hover:bg-cyan-500/20 font-mono-hud text-[11px] text-cyan-200 flex items-center gap-1.5 cursor-pointer"
          >
            <BookMarked className="w-3.5 h-3.5" />
            <span>STEP TEMPLATES ({MACRO_TEMPLATES.length})</span>
            {showTemplateLibrary ? (
              <ChevronUp className="w-3.5 h-3.5" />
            ) : (
              <ChevronDown className="w-3.5 h-3.5" />
            )}
          </button>

          {MACRO_TEMPLATES.slice(0, 2).map((quickTpl) => (
            <button
              key={quickTpl.id}
              type="button"
              onClick={() => handleImportTemplate(quickTpl, false)}
              data-testid={`macro-quick-template-${quickTpl.id}`}
              className="px-3 py-1.5 rounded-xl bg-[#040812] border border-slate-700 hover:border-cyan-400/50 font-mono-hud text-[11px] text-slate-200 cursor-pointer transition-colors"
            >
              + {quickTpl.name}
            </button>
          ))}
        </div>

        {showTemplateLibrary && (
          <div
            data-testid="macro-template-library-panel"
            className="rounded-xl p-4 bg-[#040812]/90 border border-cyan-400/35 space-y-3"
          >
            <div className="flex flex-wrap items-center justify-between gap-2">
              <span className="font-mono-hud text-[11px] font-bold text-cyan-300 tracking-wider">
                STEP TEMPLATE LIBRARY
              </span>
              <div className="flex flex-wrap gap-1.5">
                {getTemplateCategories().map((cat) => (
                  <button
                    key={cat}
                    type="button"
                    onClick={() => setSelectedTemplateCategory(cat)}
                    data-testid={`macro-template-cat-${cat}`}
                    className={`px-2.5 py-1 rounded-lg font-mono-hud text-[10px] border cursor-pointer transition-colors ${
                      selectedTemplateCategory === cat
                        ? 'bg-cyan-400/20 border-cyan-400 text-cyan-200'
                        : 'bg-slate-900/80 border-slate-700 text-slate-400 hover:text-slate-200'
                    }`}
                  >
                    {cat}
                  </button>
                ))}
              </div>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
              {filterTemplatesByCategory(selectedTemplateCategory).map((tpl) => (
                <div
                  key={tpl.id}
                  data-testid={`macro-template-card-${tpl.id}`}
                  className="p-3.5 rounded-xl bg-[#060C1B] border border-slate-800 hover:border-cyan-400/40 space-y-2.5 flex flex-col justify-between"
                >
                  <div className="space-y-1.5">
                    <div className="flex items-center justify-between gap-2">
                      <span className="text-xs font-bold text-slate-100">{tpl.name}</span>
                      <span className="font-mono-hud text-[10px] px-2 py-0.5 rounded bg-amber-400/15 text-amber-200 border border-amber-400/30">
                        {tpl.category}
                      </span>
                    </div>
                    <p className="text-[11px] text-slate-400">{tpl.description}</p>
                    <p className="font-mono-hud text-[10px] text-cyan-300">
                      Voice: &ldquo;{tpl.suggestedKeyword}&rdquo; • {tpl.steps.length} steps
                    </p>
                    <div className="flex flex-wrap gap-1 pt-1">
                      {tpl.steps.map((s, idx) => (
                        <span
                          key={s.id}
                          className="text-[10px] px-2 py-0.5 rounded bg-slate-900 border border-slate-800 text-slate-300"
                        >
                          {idx + 1}. {formatStepSummary(s)}
                        </span>
                      ))}
                    </div>
                  </div>

                  <div className="flex items-center justify-end gap-2 pt-1">
                    {draftSteps.length > 0 && (
                      <button
                        type="button"
                        onClick={() => handleImportTemplate(tpl, true)}
                        data-testid={`macro-template-append-${tpl.id}`}
                        className="px-2.5 py-1.5 rounded-lg border border-cyan-400/40 hover:bg-cyan-400/15 font-mono-hud text-[10px] text-cyan-200 cursor-pointer"
                      >
                        + APPEND STEPS
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => handleImportTemplate(tpl, false)}
                      data-testid={`macro-template-use-${tpl.id}`}
                      className="px-3 py-1.5 rounded-lg bg-cyan-400 hover:bg-cyan-300 text-[#02040A] font-display text-[11px] font-bold cursor-pointer"
                    >
                      USE TEMPLATE
                    </button>
                  </div>
                </div>
              ))}
            </div>
          </div>
        )}
      </div>

      {isRecordingMacro && (
        <div className="rounded-xl px-4 py-3 bg-rose-500/10 border border-rose-400/40 text-xs text-rose-200 flex flex-wrap items-center justify-between gap-2">
          <span>
            Live Recording Active: navigate to Smart Home, trigger Focus lighting, toggle devices, or run commands—every action appends automatically below.
          </span>
          <span className="font-mono-hud text-[11px] font-bold">
            {draftSteps.length} STEP(S) CAPTURED
          </span>
        </div>
      )}

      {/* Macro Form & Sequence Editor */}
      <form onSubmit={handleSaveSubmit} className="space-y-4">
        <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
          <div>
            <label className="block font-mono-hud text-[10px] text-slate-400 mb-1">
              MACRO NAME
            </label>
            <input
              type="text"
              value={macroName}
              onChange={(e) => setMacroName(e.target.value)}
              placeholder='e.g. "Focus Lighting Routine"'
              className="w-full bg-[#040812] border border-slate-700 focus:border-cyan-400 rounded-xl px-3.5 py-2 text-xs text-slate-100 focus:outline-none"
            />
          </div>

          <div>
            <label className="block font-mono-hud text-[10px] text-slate-400 mb-1">
              CUSTOM VOICE KEYWORD TRIGGER
            </label>
            <div className="flex gap-2">
              <input
                type="text"
                value={triggerKeyword}
                onChange={(e) => setTriggerKeyword(e.target.value)}
                placeholder='e.g. "focus mode" or "lab lights"'
                className="flex-1 bg-[#040812] border border-slate-700 focus:border-cyan-400 rounded-xl px-3.5 py-2 text-xs text-slate-100 focus:outline-none"
              />
              {speechCtor && (
                <button
                  type="button"
                  onClick={handleCaptureKeywordVoice}
                  aria-label="Capture voice keyword using microphone"
                  className={`px-3 py-2 rounded-xl border font-mono-hud text-xs flex items-center gap-1 cursor-pointer ${
                    listeningKeyword
                      ? 'bg-rose-500/20 border-rose-400 text-rose-200'
                      : 'bg-[#040812] border-slate-700 text-cyan-300 hover:border-cyan-400'
                  }`}
                >
                  {listeningKeyword ? <MicOff className="w-3.5 h-3.5" /> : <Mic className="w-3.5 h-3.5" />}
                  <span>{listeningKeyword ? 'LISTENING' : 'VOICE'}</span>
                </button>
              )}
            </div>
          </div>
        </div>

        {/* Recorded / Planned Steps List */}
        <div className="space-y-2">
          <div className="flex items-center justify-between">
            <span className="font-mono-hud text-[10px] text-cyan-300 tracking-wider">
              ACTION SEQUENCE ({draftSteps.length} STEPS)
            </span>
            {draftSteps.length > 0 && (
              <button
                type="button"
                onClick={() => {
                  setDraftSteps([]);
                  onUpdateRecordedSteps([]);
                }}
                className="font-mono-hud text-[10px] text-slate-400 hover:text-rose-300 cursor-pointer"
              >
                CLEAR STEPS
              </button>
            )}
          </div>

          {draftSteps.length === 0 ? (
            <div className="rounded-xl border border-dashed border-slate-700 bg-[#040812]/70 p-4 text-center text-xs text-slate-400">
              No steps yet. Click <span className="text-cyan-300 font-semibold">RECORD LIVE MACRO</span>, load the <span className="text-amber-300 font-semibold">FOCUS PRESET</span>, or add actions below.
            </div>
          ) : (
            <DragDropProvider
              onDragEnd={(event) => {
                if (event.canceled) return;
                const next = move(draftSteps, event);
                if (next !== draftSteps) {
                  setDraftSteps(next);
                  onUpdateRecordedSteps(next);
                }
              }}
            >
              <div className="space-y-2" data-testid="macro-steps-reorderable-list">
                {draftSteps.map((step, index) => (
                  <SortableMacroStepRow
                    key={step.id}
                    step={step}
                    index={index}
                    totalCount={draftSteps.length}
                    onMoveUp={() => moveStep(index, -1)}
                    onMoveDown={() => moveStep(index, 1)}
                    onRemove={() => removeStep(step.id)}
                  />
                ))}
              </div>
            </DragDropProvider>
          )}
        </div>

        {/* Manual + Add Step Row */}
        <div className="pt-2 border-t border-slate-800 grid grid-cols-1 sm:grid-cols-4 gap-2">
          <select
            value={stepType}
            onChange={(e) => handleStepTypeChange(e.target.value as MacroStepType)}
            aria-label="Macro step action type"
            className="bg-[#040812] border border-slate-700 rounded-xl px-3 py-2 font-mono-hud text-xs text-cyan-200 focus:outline-none"
          >
            <option value="OPEN_SCREEN">Open Screen / Module</option>
            <option value="SMART_HOME_SCENE">Set Smart Home Scene</option>
            <option value="SMART_HOME_DEVICE">Toggle Smart Device</option>
            <option value="AI_PROMPT">Run AI Command</option>
            <option value="OPEN_WEBSITE">Open HTTPS Website</option>
            <option value="SPEAK_STATUS">Speak Status Reply</option>
          </select>

          <div className="sm:col-span-2">
            {stepType === 'OPEN_SCREEN' ? (
              <select
                value={stepTarget}
                onChange={(e) => setStepTarget(e.target.value)}
                aria-label="Target screen"
                className="w-full bg-[#040812] border border-slate-700 rounded-xl px-3 py-2 text-xs text-slate-100 focus:outline-none"
              >
                {MACRO_SCREEN_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            ) : stepType === 'SMART_HOME_SCENE' ? (
              <select
                value={stepTarget}
                onChange={(e) => setStepTarget(e.target.value)}
                aria-label="Smart Home lighting scene"
                className="w-full bg-[#040812] border border-slate-700 rounded-xl px-3 py-2 text-xs text-slate-100 focus:outline-none"
              >
                {MACRO_SMART_HOME_SCENE_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            ) : stepType === 'SMART_HOME_DEVICE' ? (
              <select
                value={stepTarget}
                onChange={(e) => setStepTarget(e.target.value)}
                aria-label="Smart Home device"
                className="w-full bg-[#040812] border border-slate-700 rounded-xl px-3 py-2 text-xs text-slate-100 focus:outline-none"
              >
                {devices.map((dev) => (
                  <option key={dev.id} value={dev.id}>
                    {dev.name} ({dev.room})
                  </option>
                ))}
              </select>
            ) : (
              <input
                type="text"
                value={stepTarget}
                onChange={(e) => setStepTarget(e.target.value)}
                placeholder={
                  stepType === 'OPEN_WEBSITE'
                    ? 'https://github.com'
                    : stepType === 'SPEAK_STATUS'
                      ? 'Focus mode activated, Sir.'
                      : 'Summarize my pending tasks...'
                }
                className="w-full bg-[#040812] border border-slate-700 rounded-xl px-3 py-2 text-xs text-slate-100 focus:border-cyan-400 focus:outline-none"
              />
            )}
          </div>

          <button
            type="button"
            onClick={handleAddStep}
            className="px-3 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 border border-cyan-400/35 font-mono-hud text-xs text-cyan-200 flex items-center justify-center gap-1.5 cursor-pointer"
          >
            <Plus className="w-3.5 h-3.5" />
            <span>ADD STEP</span>
          </button>
        </div>

        {formError && <p className="font-mono-hud text-xs text-rose-400">{formError}</p>}

        <div className="flex flex-wrap items-center justify-between gap-2">
          <label className="flex items-center gap-2 text-xs text-slate-300 cursor-pointer">
            <input
              type="checkbox"
              checked={macroEnabled}
              onChange={(e) => setMacroEnabled(e.target.checked)}
              className="accent-cyan-400"
            />
            <span>Voice keyword active</span>
          </label>
          <div className="flex items-center gap-2">
            {editingMacroId && (
              <button
                type="button"
                onClick={() => {
                  setEditingMacroId(null);
                  setMacroName('');
                  setTriggerKeyword('');
                  setDraftSteps([]);
                  onUpdateRecordedSteps([]);
                }}
                className="px-3 py-2 rounded-xl border border-slate-700 font-mono-hud text-xs text-slate-300 cursor-pointer"
              >
                CANCEL EDIT
              </button>
            )}
            <button
              type="submit"
              className="px-4 py-2 rounded-xl bg-emerald-400 hover:bg-emerald-300 text-[#02040A] font-display text-xs font-bold cursor-pointer"
            >
              {editingMacroId ? 'UPDATE MACRO' : 'SAVE VOICE MACRO'}
            </button>
          </div>
        </div>
      </form>

      {/* Saved Macros List */}
      {activeMacros.length > 0 && (
        <div className="pt-4 border-t border-slate-800 space-y-2.5">
          <h4 className="font-mono-hud text-[11px] font-bold text-slate-300 tracking-wider">
            SAVED VOICE MACROS
          </h4>
          <div className="grid grid-cols-1 lg:grid-cols-2 gap-3">
            {activeMacros.map((macro) => (
              <div
                key={macro.id}
                className={`p-3.5 rounded-xl bg-[#040812] border space-y-2.5 ${
                  macro.enabled ? 'border-cyan-400/35' : 'border-slate-800 opacity-75'
                }`}
              >
                <div className="flex items-start justify-between gap-2">
                  <div className="min-w-0">
                    <div className="flex items-center gap-2 flex-wrap">
                      <span className="text-xs font-bold text-slate-100">{macro.name}</span>
                      <span className="font-mono-hud text-[10px] px-2 py-0.5 rounded-full bg-cyan-500/15 text-cyan-200 border border-cyan-400/30">
                        Voice: &ldquo;{macro.triggerKeyword}&rdquo;
                      </span>
                    </div>
                    <p className="font-mono-hud text-[10px] text-slate-400 mt-1">
                      {macro.steps.length} steps • {macro.runCount} runs •{' '}
                      {macro.syncStatus === 'synced' ? 'Synced' : 'Local Cache'}
                    </p>
                  </div>
                  <button
                    type="button"
                    onClick={() => onToggleMacroEnabled(macro.id)}
                    className={`px-2 py-0.5 rounded font-mono-hud text-[10px] cursor-pointer ${
                      macro.enabled
                        ? 'bg-emerald-500/20 text-emerald-300'
                        : 'bg-slate-800 text-slate-400'
                    }`}
                  >
                    {macro.enabled ? 'ON' : 'OFF'}
                  </button>
                </div>

                <div className="flex flex-wrap gap-1.5">
                  {macro.steps.map((s, idx) => (
                    <span
                      key={s.id}
                      className="text-[10px] px-2 py-0.5 rounded bg-slate-900 border border-slate-800 text-slate-300"
                    >
                      {idx + 1}. {formatStepSummary(s)}
                    </span>
                  ))}
                </div>

                <div className="flex items-center justify-end gap-2 pt-1">
                  <button
                    type="button"
                    onClick={() => handleEditMacro(macro)}
                    className="px-2.5 py-1.5 rounded-lg border border-slate-700 hover:border-cyan-400 font-mono-hud text-[10px] text-slate-300 flex items-center gap-1 cursor-pointer"
                  >
                    <Edit3 className="w-3 h-3" />
                    <span>EDIT</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => onDeleteMacro(macro.id)}
                    className="px-2.5 py-1.5 rounded-lg border border-slate-700 hover:border-rose-400 font-mono-hud text-[10px] text-rose-300 flex items-center gap-1 cursor-pointer"
                  >
                    <Trash2 className="w-3 h-3" />
                    <span>DELETE</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => onRunMacro(macro)}
                    className="px-3 py-1.5 rounded-lg bg-cyan-400 hover:bg-cyan-300 text-[#02040A] font-display text-[11px] font-bold flex items-center gap-1 cursor-pointer"
                  >
                    <Play className="w-3 h-3 fill-current" />
                    <span>RUN</span>
                  </button>
                </div>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
};
