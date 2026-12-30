export type AgentPlatform = 'ANDROID' | 'WEB';
export type AgentLanguage = 'en' | 'hi' | 'hi-en' | 'hinglish';
export type AgentTaskStatus =
  | 'IDLE'
  | 'OBSERVING'
  | 'PLANNING'
  | 'AWAITING_CLARIFICATION'
  | 'AWAITING_CONFIRMATION'
  | 'EXECUTING'
  | 'PAUSED'
  | 'VERIFYING'
  | 'SUCCEEDED'
  | 'UNVERIFIED'
  | 'FAILED'
  | 'CANCELLED';

export type AgentRiskLevel = 'LOW' | 'MEDIUM' | 'HIGH' | 'BLOCKED';
export type StepVerificationStatus =
  | 'PENDING'
  | 'RUNNING'
  | 'AWAITING_USER'
  | 'VERIFIED'
  | 'UNVERIFIED'
  | 'FAILED'
  | 'BLOCKED'
  | 'SKIPPED';

export interface WebAgentStep {
  id: string;
  type: string;
  description: string;
  url?: string;
  target?: string;
  targetLabel?: string;
  selector?: string;
  direction?: 'up' | 'down';
  text?: string;
  riskLevel: AgentRiskLevel;
  requiresConfirmation: boolean;
  riskReason?: string;
  status: StepVerificationStatus;
  detail: string;
  verificationNote: string;
  durationMs: number;
}

export interface DomElementSummary {
  index: number;
  tag: string;
  role: string;
  type: string;
  label: string;
  selector: string;
  disabled: boolean;
  isSensitive: boolean;
  href: string;
}

export interface DomObservation {
  url: string;
  hostname: string;
  title: string;
  siteHint: string;
  loading: boolean;
  hasOtpOrPasswordPrompt: boolean;
  hasCaptcha: boolean;
  hasVisibleError: boolean;
  injectionFiltered: boolean;
  visibleText: string[];
  elements: DomElementSummary[];
  structureHash: string;
  observedAt: number;
}

export interface SharedAgentTaskRecord {
  id: string;
  platform: AgentPlatform;
  rawCommand: string;
  language: AgentLanguage;
  status: AgentTaskStatus;
  activeApp: string;
  resultSummary: string;
  stepsJson: string;
  stepCount: number;
  startedAt: number;
  finishedAt: number;
  deleted?: boolean;
}

export interface WebAgentPlan {
  language: AgentLanguage;
  blocked: boolean;
  blockReason: string | null;
  targetDomain: string;
  steps: WebAgentStep[];
}

export interface VerificationResult {
  verified: boolean;
  needsReplan: boolean;
  note: string;
}

export const AGENT_PLATFORMS: readonly AgentPlatform[];
export const AGENT_LANGUAGES: readonly AgentLanguage[];
export const AGENT_STATUSES: readonly AgentTaskStatus[];
export const RISK_LEVELS: Readonly<{
  LOW: 'LOW';
  MEDIUM: 'MEDIUM';
  HIGH: 'HIGH';
  BLOCKED: 'BLOCKED';
}>;

export function redactSensitiveSecrets(raw: string): string;
export function fenceUntrustedText(raw: string): { text: string; injectionFlagged: boolean };
export function detectAgentLanguage(input: string): AgentLanguage;
export function classifyActionRisk(action: Record<string, unknown>): {
  level: AgentRiskLevel;
  requiresConfirmation: boolean;
  reason: string;
};
export function buildWebAgentPlan(rawCommand: string, currentObservation?: DomObservation | null): WebAgentPlan;
export function verifyBrowserStep(
  action: Partial<WebAgentStep>,
  outcome: Record<string, unknown> | null,
  beforeObs: DomObservation | null,
  afterObs: DomObservation | null
): VerificationResult;

export class WebLoopDetector {
  constructor(maxSteps?: number, maxRetries?: number);
  recordAction(action: Partial<WebAgentStep>, domHash?: string): boolean;
  canRetry(stepId: string): boolean;
}

export function normalizeStatus(raw: string): AgentTaskStatus;
export function normalizeLanguage(raw: string): AgentLanguage;
export function toFirestoreAgentTaskDoc(
  task: {
    platform?: AgentPlatform;
    rawCommand: string;
    language?: string;
    status: string;
    activeApp?: string;
    resultSummary?: string;
    steps?: Array<Partial<WebAgentStep> & { desc?: string; risk?: string; note?: string; ms?: number }>;
    startedAt?: number;
    finishedAt?: number;
    deleted?: boolean;
  },
  userId: string
): Record<string, unknown>;
export interface WebScreenPrivacyResult {
  allowed: boolean;
  reason: string | null;
}

export type RecipientCheckStatus = 'NOT_APPLICABLE' | 'MATCHED' | 'UNVERIFIED' | 'MISMATCH';

export interface RecipientCheckResult {
  status: RecipientCheckStatus;
  requiresManualConfirmation: boolean;
  expectedRecipient: string;
  detectedCandidate: string | null;
  reason: string | null;
}

export function evaluateWebScreenPrivacy(params?: {
  url?: string;
  title?: string;
  visibleText?: string | string[];
  hasPasswordInput?: boolean;
}): WebScreenPrivacyResult;

export function verifyRecipientMatch(
  expectedRecipient: string,
  visibleHeaderCandidates?: string[],
  actionType?: string
): RecipientCheckResult;

export function isValidBridgeEnvelope(data: unknown, expectedNonce?: string): boolean;
