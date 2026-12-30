import { AgentRiskLevel } from './sharedAgentContract.js';

export interface WebToolDescriptor {
  name: string;
  serverId?: string;
  rawToolName?: string;
  category: string;
  description: string;
  requiredParams: string[];
  riskLevel: AgentRiskLevel;
  requiresConfirmation: boolean;
  timeoutMs: number;
  permission: string;
}

export interface WebToolLogEntry {
  id: string;
  timestamp: number;
  toolName: string;
  status: string;
  riskLevel: string;
  durationMs: number;
  summary: string;
}

export interface WebToolValidation {
  valid: boolean;
  errors: string[];
  tool: WebToolDescriptor | null;
  effectiveRisk?: AgentRiskLevel;
  requiresConfirmation?: boolean;
  reason?: string;
}

export interface WebToolRegistry {
  listTools: () => WebToolDescriptor[];
  getTool: (name: string) => WebToolDescriptor | null;
  registerMcpTools: (serverId: string, tools: Array<{ name: string; description?: string }>) => number;
  validateInvocation: (toolName: string, params?: Record<string, unknown>) => WebToolValidation;
  executeTool: (options: {
    toolName: string;
    params?: Record<string, unknown>;
    confirmed?: boolean;
    timeoutMs?: number;
    handler: (params: Record<string, unknown>, tool: WebToolDescriptor) => Promise<Record<string, unknown>> | Record<string, unknown>;
  }) => Promise<Record<string, unknown>>;
  getLogs: () => WebToolLogEntry[];
  clearLogs: () => void;
}

export const CORE_WEB_TOOLS: readonly WebToolDescriptor[];
export function createWebToolRegistry(options?: { maxLogs?: number }): WebToolRegistry;
