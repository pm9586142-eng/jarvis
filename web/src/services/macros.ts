import { MacroStep, MacroStepType, ScreenId, VoiceMacro } from '../types/jarvis';

export interface MacroOptionItem {
  value: string;
  label: string;
}

export const MACRO_SCREEN_OPTIONS: Array<{ value: ScreenId; label: string }> = [
  { value: 'smart_home', label: 'Smart Home' },
  { value: 'dashboard', label: 'Command Center' },
  { value: 'chat', label: 'Neural Chat' },
  { value: 'voice', label: 'Voice HUD' },
  { value: 'productivity', label: 'Productivity & Tasks' },
  { value: 'memory', label: 'Memory Vault' },
  { value: 'research', label: 'Research Studio' },
  { value: 'brain_center', label: 'Multi-AI Control Center' },
  { value: 'phone_bridge', label: 'Phone Connect & Mirror' },
  { value: 'music_studio', label: 'Music Studio' },
  { value: 'video_studio', label: 'Video Studio' },
  { value: 'media_control', label: 'YouTube & Media' },
  { value: 'security', label: 'Security Center' },
  { value: 'telemetry', label: 'System Telemetry' },
];

export const MACRO_SMART_HOME_SCENE_OPTIONS: MacroOptionItem[] = [
  { value: 'LAB_FOCUS', label: 'Set Lights to Focus' },
  { value: 'STEALTH', label: 'Engage Stealth Night Lock' },
  { value: 'ALL_ACTIVE', label: 'Full Power Matrix' },
];

export const FOCUS_ROUTINE_TEMPLATE: Omit<VoiceMacro, 'id' | 'createdAt' | 'updatedAt' | 'runCount'> = {
  name: 'Focus Protocol',
  triggerKeyword: 'focus mode',
  enabled: true,
  steps: [
    {
      id: 'tpl_step_open_smart_home',
      type: 'OPEN_SCREEN',
      label: 'Open Smart Home',
      target: 'smart_home',
    },
    {
      id: 'tpl_step_focus_lights',
      type: 'SMART_HOME_SCENE',
      label: 'Set Lights to Focus',
      target: 'LAB_FOCUS',
    },
  ],
};

export interface MacroTemplate {
  id: string;
  name: string;
  category: 'DAILY' | 'SECURITY' | 'PRODUCTIVITY' | 'SYSTEM';
  description: string;
  suggestedKeyword: string;
  steps: MacroStep[];
}

export const MACRO_TEMPLATES: MacroTemplate[] = [
  {
    id: 'tpl_morning_routine',
    name: 'Morning Routine',
    category: 'DAILY',
    description: 'Powers on smart home systems, opens Productivity, and delivers your morning AI briefing.',
    suggestedKeyword: 'morning routine',
    steps: [
      {
        id: 'tpl_mr_1',
        type: 'SMART_HOME_SCENE',
        label: 'Full Power Matrix',
        target: 'ALL_ACTIVE',
      },
      {
        id: 'tpl_mr_2',
        type: 'OPEN_SCREEN',
        label: 'Open Productivity & Tasks',
        target: 'productivity',
      },
      {
        id: 'tpl_mr_3',
        type: 'AI_PROMPT',
        label: 'Morning Executive Briefing',
        target: "Give me my concise morning briefing covering today's tasks, priorities, and focus plan.",
      },
      {
        id: 'tpl_mr_4',
        type: 'SPEAK_STATUS',
        label: 'Speak: Morning Greeting',
        target: 'Good morning, Sir. All systems online and morning briefing ready.',
      },
    ],
  },
  {
    id: 'tpl_security_lock',
    name: 'Security Lock',
    category: 'SECURITY',
    description: 'Locks non-essential smart home devices into Stealth mode and opens Security Center.',
    suggestedKeyword: 'security lock',
    steps: [
      {
        id: 'tpl_sl_1',
        type: 'SMART_HOME_SCENE',
        label: 'Engage Stealth Night Lock',
        target: 'STEALTH',
      },
      {
        id: 'tpl_sl_2',
        type: 'OPEN_SCREEN',
        label: 'Open Security Center',
        target: 'security',
      },
      {
        id: 'tpl_sl_3',
        type: 'SPEAK_STATUS',
        label: 'Speak: Perimeter Secured',
        target: 'Stealth night lock engaged and security perimeter active, Sir.',
      },
    ],
  },
  {
    id: 'tpl_focus_protocol',
    name: 'Focus Protocol',
    category: 'PRODUCTIVITY',
    description: 'Opens Smart Home, tunes lighting to Focus 4000K, and confirms deep-work readiness.',
    suggestedKeyword: 'focus mode',
    steps: [
      {
        id: 'tpl_fp_1',
        type: 'OPEN_SCREEN',
        label: 'Open Smart Home',
        target: 'smart_home',
      },
      {
        id: 'tpl_fp_2',
        type: 'SMART_HOME_SCENE',
        label: 'Set Lights to Focus',
        target: 'LAB_FOCUS',
      },
      {
        id: 'tpl_fp_3',
        type: 'SPEAK_STATUS',
        label: 'Speak: Focus Ready',
        target: 'Focus lighting engaged. Ready for deep work, Sir.',
      },
    ],
  },
  {
    id: 'tpl_night_wind_down',
    name: 'Night Wind-Down',
    category: 'DAILY',
    description: 'Engages evening Stealth lighting, opens Music Studio for ambient audio, and says goodnight.',
    suggestedKeyword: 'good night',
    steps: [
      {
        id: 'tpl_nw_1',
        type: 'SMART_HOME_SCENE',
        label: 'Engage Stealth Night Lock',
        target: 'STEALTH',
      },
      {
        id: 'tpl_nw_2',
        type: 'OPEN_SCREEN',
        label: 'Open Music Studio',
        target: 'music_studio',
      },
      {
        id: 'tpl_nw_3',
        type: 'SPEAK_STATUS',
        label: 'Speak: Evening Confirmation',
        target: 'Evening stealth lighting set. Have a restful night, Sir.',
      },
    ],
  },
  {
    id: 'tpl_research_sprint',
    name: 'Deep Research Sprint',
    category: 'PRODUCTIVITY',
    description: 'Sets Focus lights, switches to Research Studio, and opens Google Scholar.',
    suggestedKeyword: 'research mode',
    steps: [
      {
        id: 'tpl_rs_1',
        type: 'SMART_HOME_SCENE',
        label: 'Set Lights to Focus',
        target: 'LAB_FOCUS',
      },
      {
        id: 'tpl_rs_2',
        type: 'OPEN_SCREEN',
        label: 'Open Research Studio',
        target: 'research',
      },
      {
        id: 'tpl_rs_3',
        type: 'OPEN_WEBSITE',
        label: 'Open Google Scholar',
        target: 'https://scholar.google.com',
      },
    ],
  },
  {
    id: 'tpl_system_diagnostic',
    name: 'System Diagnostic Sweep',
    category: 'SYSTEM',
    description: 'Inspects System Telemetry, opens Security Center, and requests a full health summary.',
    suggestedKeyword: 'system check',
    steps: [
      {
        id: 'tpl_sd_1',
        type: 'OPEN_SCREEN',
        label: 'Open System Telemetry',
        target: 'telemetry',
      },
      {
        id: 'tpl_sd_2',
        type: 'OPEN_SCREEN',
        label: 'Open Security Center',
        target: 'security',
      },
      {
        id: 'tpl_sd_3',
        type: 'AI_PROMPT',
        label: 'Run AI: Health Check',
        target: 'Summarize my current system telemetry, pending tasks, and security perimeter status.',
      },
    ],
  },
];

export function instantiateTemplateSteps(
  template: MacroTemplate,
  nowMs = Date.now()
): MacroStep[] {
  return template.steps.map((step, index) => ({
    ...step,
    id: `step_${nowMs}_${index}_${Math.random().toString(36).slice(2, 6)}`,
  }));
}

export function getTemplateCategories(): Array<'ALL' | MacroTemplate['category']> {
  return ['ALL', 'DAILY', 'SECURITY', 'PRODUCTIVITY', 'SYSTEM'];
}

export function filterTemplatesByCategory(
  category: 'ALL' | MacroTemplate['category'] | string
): MacroTemplate[] {
  const clean = String(category || 'ALL').trim().toUpperCase();
  if (!clean || clean === 'ALL') return MACRO_TEMPLATES;
  return MACRO_TEMPLATES.filter((t) => t.category === clean);
}

export function createFocusPresetSteps(): MacroStep[] {
  const stamp = Date.now();
  return [
    {
      id: `step_${stamp}_1`,
      type: 'OPEN_SCREEN',
      label: 'Open Smart Home',
      target: 'smart_home',
    },
    {
      id: `step_${stamp}_2`,
      type: 'SMART_HOME_SCENE',
      label: 'Set Lights to Focus',
      target: 'LAB_FOCUS',
    },
  ];
}

export function reorderMacroSteps(
  steps: MacroStep[],
  fromIndex: number,
  toIndex: number
): MacroStep[] {
  if (fromIndex === toIndex) return steps;
  if (fromIndex < 0 || fromIndex >= steps.length) return steps;
  if (toIndex < 0 || toIndex >= steps.length) return steps;
  const copy = [...steps];
  const [moved] = copy.splice(fromIndex, 1);
  copy.splice(toIndex, 0, moved);
  return copy;
}

export function normalizeMacroPhrase(rawText: string): string {
  return String(rawText || '')
    .trim()
    .replace(
      /^(?:(?:hey|ok|okay|hi|hello)\s+)?(?:am\s+ai|am|jarvis)[,!?:.\s-]*/i,
      ''
    )
    .replace(/[.!?।]+$/g, '')
    .replace(/\s+/g, ' ')
    .trim()
    .toLowerCase();
}

export function stripMacroInvocationPrefix(normalizedInput: string): string {
  return normalizedInput
    .replace(/^(?:run|activate|execute|trigger|start)\s+(?:macro\s+)?/i, '')
    .replace(/^macro\s+/i, '')
    .trim();
}

export function matchMacroByVoiceOrText(
  macros: VoiceMacro[],
  rawInput: string
): VoiceMacro | null {
  const normalized = normalizeMacroPhrase(rawInput);
  if (!normalized) return null;
  const withoutVerb = stripMacroInvocationPrefix(normalized);

  const active = (macros || [])
    .filter((m) => m && m.enabled !== false && !m.isDeleted && m.triggerKeyword.trim().length > 0 && m.steps.length > 0)
    .sort((a, b) => b.triggerKeyword.trim().length - a.triggerKeyword.trim().length);

  for (const macro of active) {
    const kw = normalizeMacroPhrase(macro.triggerKeyword);
    if (!kw) continue;
    if (normalized === kw || withoutVerb === kw) {
      return macro;
    }
  }
  return null;
}

export function formatStepSummary(step: MacroStep): string {
  switch (step.type) {
    case 'OPEN_SCREEN': {
      const opt = MACRO_SCREEN_OPTIONS.find((s) => s.value === step.target);
      return step.label || (opt ? `Open ${opt.label}` : `Open ${step.target}`);
    }
    case 'SMART_HOME_SCENE': {
      const opt = MACRO_SMART_HOME_SCENE_OPTIONS.find((s) => s.value === step.target);
      return step.label || opt?.label || `Smart Home Scene: ${step.target}`;
    }
    case 'SMART_HOME_DEVICE':
      return step.label || `Toggle ${step.target}`;
    case 'AI_PROMPT':
      return step.label || `Ask AM AI: ${step.target.slice(0, 48)}`;
    case 'OPEN_WEBSITE':
      return step.label || `Open ${step.target}`;
    case 'SPEAK_STATUS':
      return step.label || `Speak: "${step.target.slice(0, 40)}"`;
    default:
      return step.label || step.target;
  }
}

export function getStepTypeBadgeLabel(type: MacroStepType): string {
  switch (type) {
    case 'OPEN_SCREEN':
      return 'OPEN SCREEN';
    case 'SMART_HOME_SCENE':
      return 'LIGHT SCENE';
    case 'SMART_HOME_DEVICE':
      return 'DEVICE TOGGLE';
    case 'AI_PROMPT':
      return 'AI COMMAND';
    case 'OPEN_WEBSITE':
      return 'HTTPS LINK';
    case 'SPEAK_STATUS':
      return 'VOICE REPLY';
    default:
      return type;
  }
}

export function mergeMacrosSnapshot(
  localMacros: VoiceMacro[],
  cloudMacros: VoiceMacro[]
): VoiceMacro[] {
  const byId = new Map<string, VoiceMacro>();
  for (const item of localMacros || []) {
    if (item?.id) byId.set(item.id, item);
  }
  for (const incoming of cloudMacros || []) {
    if (!incoming?.id) continue;
    const existing = byId.get(incoming.id);
    const incomingTs = incoming.updatedAt || incoming.createdAt || 0;
    const existingTs = existing ? existing.updatedAt || existing.createdAt || 0 : -1;
    if (!existing || incomingTs >= existingTs) {
      if (existing?.isDeleted && !incoming.isDeleted && incomingTs <= existingTs) {
        continue;
      }
      byId.set(incoming.id, { ...incoming, syncStatus: 'synced' });
    }
  }
  return Array.from(byId.values())
    .filter((m) => !m.isDeleted)
    .sort((a, b) => (b.updatedAt || b.createdAt || 0) - (a.updatedAt || a.createdAt || 0));
}
