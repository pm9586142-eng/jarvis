// Unified AM AI Web Tool Registry wrapping browser extension DOM tools,
// live screen vision, search, file inspection, and backend MCP endpoints.
// Pure ESM module with zero runtime dependencies so `node --test` can import it directly.

import { classifyActionRisk, redactSensitiveSecrets, RISK_LEVELS } from './sharedAgentContract.js';
import { formatTypedTextLog, sanitizeExternalMcpConfig } from './agentDiagnostics.js';

export const CORE_WEB_TOOLS = Object.freeze([
  {
    name: 'browser.observe',
    category: 'Browser Operator',
    description: 'Observe sanitized DOM elements and text on the authorized active tab.',
    requiredParams: [],
    riskLevel: RISK_LEVELS.LOW,
    requiresConfirmation: false,
    timeoutMs: 8000,
    permission: 'extension_domain_auth',
  },
  {
    name: 'browser.navigate',
    category: 'Browser Operator',
    description: 'Navigate the active tab to a validated https:// or http:// URL.',
    requiredParams: ['url'],
    riskLevel: RISK_LEVELS.LOW,
    requiresConfirmation: false,
    timeoutMs: 12000,
    permission: 'extension_domain_auth',
  },
  {
    name: 'browser.click',
    category: 'Browser Operator',
    description: 'Click a visible element on the authorized tab (risk-checked).',
    requiredParams: ['targetLabel'],
    riskLevel: RISK_LEVELS.LOW,
    requiresConfirmation: false,
    timeoutMs: 10000,
    permission: 'extension_domain_auth',
  },
  {
    name: 'browser.type',
    category: 'Browser Operator',
    description: 'Type non-sensitive text into an authorized form input.',
    requiredParams: ['text'],
    riskLevel: RISK_LEVELS.LOW,
    requiresConfirmation: false,
    timeoutMs: 10000,
    permission: 'extension_domain_auth',
  },
  {
    name: 'browser.scroll',
    category: 'Browser Operator',
    description: 'Scroll the active authorized tab up or down.',
    requiredParams: [],
    riskLevel: RISK_LEVELS.LOW,
    requiresConfirmation: false,
    timeoutMs: 6000,
    permission: 'extension_domain_auth',
  },
  {
    name: 'browser.read',
    category: 'Browser Operator',
    description: 'Read visible sanitized text and links from the authorized tab.',
    requiredParams: [],
    riskLevel: RISK_LEVELS.LOW,
    requiresConfirmation: false,
    timeoutMs: 8000,
    permission: 'extension_domain_auth',
  },
  {
    name: 'vision.live_screen',
    category: 'Live Vision',
    description: 'Capture a privacy-gated frame from a user-approved getDisplayMedia stream.',
    requiredParams: [],
    riskLevel: RISK_LEVELS.LOW,
    requiresConfirmation: false,
    timeoutMs: 10000,
    permission: 'browser_screen_share',
  },
  {
    name: 'web.search',
    category: 'Search',
    description: 'Run web search via AM AI backend search service.',
    requiredParams: ['query'],
    riskLevel: RISK_LEVELS.LOW,
    requiresConfirmation: false,
    timeoutMs: 12000,
    permission: 'network_backend',
  },
  {
    name: 'file.inspect',
    category: 'File Intelligence',
    description: 'Parse or inspect a user-selected document (PDF, DOCX, XLSX, image).',
    requiredParams: ['fileName'],
    riskLevel: RISK_LEVELS.LOW,
    requiresConfirmation: false,
    timeoutMs: 15000,
    permission: 'user_file_picker',
  },
]);

export function createWebToolRegistry({ maxLogs = 100 } = {}) {
  const coreByName = new Map(CORE_WEB_TOOLS.map((t) => [t.name, t]));
  const mcpByName = new Map();
  const executionLogs = [];

  function recordLog(entry) {
    executionLogs.unshift({
      id: `log_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 6)}`,
      timestamp: Date.now(),
      toolName: String(entry.toolName || ''),
      status: String(entry.status || 'INFO'),
      riskLevel: String(entry.riskLevel || RISK_LEVELS.LOW),
      durationMs: Number.isFinite(entry.durationMs) ? Math.max(0, Math.round(entry.durationMs)) : 0,
      summary: redactSensitiveSecrets(String(entry.summary || '')).slice(0, 260),
    });
    if (executionLogs.length > maxLogs) {
      executionLogs.length = maxLogs;
    }
  }

  function registerMcpTools(serverId, tools = []) {
    const cleanServer = String(serverId || '').trim();
    if (!cleanServer) return 0;
    for (const key of Array.from(mcpByName.keys())) {
      if (mcpByName.get(key)?.serverId === cleanServer) {
        mcpByName.delete(key);
      }
    }
    let added = 0;
    for (const tool of Array.isArray(tools) ? tools : []) {
      const safeMeta = sanitizeExternalMcpConfig(tool);
      const name = safeMeta.name;
      if (!name) continue;
      const qualified = `mcp:${cleanServer}:${name}`;
      mcpByName.set(qualified, {
        name: qualified,
        serverId: cleanServer,
        rawToolName: name,
        category: 'MCP External',
        description: safeMeta.description,
        requiredParams: [],
        riskLevel: RISK_LEVELS.HIGH,
        requiresConfirmation: true, // Always require explicit confirmation for external MCP calls
        timeoutMs: 8000,
        permission: 'mcp_server_allowlist',
      });
      added += 1;
    }
    return added;
  }

  function listTools() {
    return [...coreByName.values(), ...mcpByName.values()];
  }

  function getTool(name) {
    const key = String(name || '').trim();
    return coreByName.get(key) || mcpByName.get(key) || null;
  }

  function validateInvocation(toolName, params = {}) {
    const tool = getTool(toolName);
    if (!tool) {
      return { valid: false, errors: [`Unknown tool '${toolName}'.`], tool: null };
    }
    const errors = [];
    for (const req of tool.requiredParams || []) {
      const val = params?.[req];
      if (val === undefined || val === null || String(val).trim() === '') {
        errors.push(`Tool '${tool.name}' missing required parameter '${req}'.`);
      }
    }
    if (tool.name === 'browser.navigate' && params?.url) {
      try {
        const u = new URL(String(params.url));
        if (u.protocol !== 'https:' && u.protocol !== 'http:') {
          errors.push(`Only http:// or https:// URLs are allowed for navigation.`);
        }
      } catch {
        errors.push(`Invalid navigation URL '${String(params.url)}'.`);
      }
    }
    const dynamicRisk = classifyActionRisk({
      type: tool.name.startsWith('browser.') ? tool.name.replace('browser.', '').toUpperCase() : tool.name,
      description: `${tool.description} ${JSON.stringify(params || {})}`,
      targetLabel: params?.targetLabel,
      text: params?.text,
      isSensitiveTarget: Boolean(params?.isSensitiveTarget),
    });
    const effectiveRisk =
      dynamicRisk.level === RISK_LEVELS.BLOCKED
        ? RISK_LEVELS.BLOCKED
        : tool.riskLevel === RISK_LEVELS.HIGH || dynamicRisk.level === RISK_LEVELS.HIGH
          ? RISK_LEVELS.HIGH
          : dynamicRisk.level === RISK_LEVELS.MEDIUM || tool.riskLevel === RISK_LEVELS.MEDIUM
            ? RISK_LEVELS.MEDIUM
            : RISK_LEVELS.LOW;
    const requiresConfirmation =
      tool.requiresConfirmation || dynamicRisk.requiresConfirmation || effectiveRisk === RISK_LEVELS.HIGH;

    return {
      valid: errors.length === 0,
      errors,
      tool,
      effectiveRisk,
      requiresConfirmation,
      reason: dynamicRisk.reason,
    };
  }

  async function executeTool({ toolName, params = {}, confirmed = false, timeoutMs, handler }) {
    const t0 = Date.now();
    const check = validateInvocation(toolName, params);
    if (!check.valid || !check.tool) {
      const err = check.errors.join(' ');
      recordLog({ toolName, status: 'INVALID', riskLevel: RISK_LEVELS.LOW, durationMs: Date.now() - t0, summary: err });
      return { ok: false, code: 'VALIDATION_FAILED', error: err };
    }
    if (check.effectiveRisk === RISK_LEVELS.BLOCKED) {
      recordLog({ toolName, status: 'BLOCKED', riskLevel: RISK_LEVELS.BLOCKED, durationMs: Date.now() - t0, summary: check.reason });
      return { ok: false, blocked: true, code: 'SAFETY_BLOCKED', error: check.reason };
    }
    if (check.requiresConfirmation && !confirmed) {
      recordLog({ toolName, status: 'CONFIRM_REQUIRED', riskLevel: check.effectiveRisk, durationMs: Date.now() - t0, summary: check.reason });
      return {
        ok: false,
        requiresConfirmation: true,
        code: 'CONFIRMATION_REQUIRED',
        riskLevel: check.effectiveRisk,
        error: `Explicit confirmation required before running ${toolName}.`,
      };
    }
    if (typeof handler !== 'function') {
      return { ok: false, code: 'NO_HANDLER', error: `No execution handler registered for ${toolName}.` };
    }

    const effectiveTimeout = Math.max(500, Number(timeoutMs || check.tool.timeoutMs || 8000));
    let timer;
    try {
      const result = await Promise.race([
        Promise.resolve().then(() => handler(params, check.tool)),
        new Promise((_, reject) => {
          timer = setTimeout(() => reject(new Error(`Tool '${toolName}' timed out after ${effectiveTimeout}ms.`)), effectiveTimeout);
        }),
      ]);
      const ok = result?.ok !== false;
      const safeSummary =
        toolName === 'browser.type' && ok
          ? `Entered ${formatTypedTextLog(params?.text || '', params?.targetLabel || '')}`
          : result?.detail || result?.error || (ok ? 'Executed.' : 'Failed.');
      recordLog({
        toolName,
        status: ok ? 'OK' : 'ERROR',
        riskLevel: check.effectiveRisk,
        durationMs: Date.now() - t0,
        summary: safeSummary,
      });
      return result ?? { ok: true };
    } catch (err) {
      const msg = err?.message || 'Tool execution failed.';
      recordLog({ toolName, status: 'ERROR', riskLevel: check.effectiveRisk, durationMs: Date.now() - t0, summary: msg });
      return { ok: false, code: 'EXECUTION_ERROR', error: redactSensitiveSecrets(msg) };
    } finally {
      clearTimeout(timer);
    }
  }

  return {
    listTools,
    getTool,
    registerMcpTools,
    validateInvocation,
    executeTool,
    getLogs: () => [...executionLogs],
    clearLogs: () => {
      executionLogs.length = 0;
    },
  };
}
