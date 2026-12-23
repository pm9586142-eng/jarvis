/* AM AI Browser Agent Bridge — MV3 Background Service Worker
 * Security boundaries:
 * - Only operates on hostnames explicitly authorized by the user.
 * - Never reads cookies, password fields, OTP fields, or browser history.
 * - Supports immediate Emergency Stop cancellation across active task IDs.
 */

const STORAGE_KEY_DOMAINS = 'am_ai_authorized_domains_v1';
const STORAGE_KEY_LAST_STATUS = 'am_ai_last_agent_status_v1';

const BLOCKED_SCHEMES = ['chrome:', 'chrome-extension:', 'edge:', 'about:', 'devtools:', 'view-source:', 'file:'];

const cancelledTaskIds = new Set();
let activeTaskState = {
  taskId: null,
  status: 'IDLE',
  activeDomain: '',
  updatedAt: Date.now(),
};

function normalizeHostname(raw) {
  if (!raw || typeof raw !== 'string') return '';
  const trimmed = raw.trim().toLowerCase();
  if (!trimmed) return '';
  try {
    const parsed = trimmed.includes('://') ? new URL(trimmed) : new URL(`https://${trimmed}`);
    if (parsed.protocol !== 'https:' && parsed.protocol !== 'http:') return '';
    return parsed.hostname.toLowerCase();
  } catch {
    return '';
  }
}

function isRestrictedTabUrl(urlStr) {
  if (!urlStr || typeof urlStr !== 'string') return true;
  const lower = urlStr.toLowerCase();
  return BLOCKED_SCHEMES.some((prefix) => lower.startsWith(prefix));
}

async function getAuthorizedDomains() {
  const res = await chrome.storage.local.get(STORAGE_KEY_DOMAINS);
  const list = Array.isArray(res[STORAGE_KEY_DOMAINS]) ? res[STORAGE_KEY_DOMAINS] : [];
  return Array.from(new Set(list.map(normalizeHostname).filter(Boolean))).sort();
}

async function setAuthorizedDomains(domains) {
  const clean = Array.from(new Set((domains || []).map(normalizeHostname).filter(Boolean))).sort();
  await chrome.storage.local.set({ [STORAGE_KEY_DOMAINS]: clean });
  return clean;
}

async function setAgentStatus(next) {
  activeTaskState = {
    ...activeTaskState,
    ...next,
    updatedAt: Date.now(),
  };
  await chrome.storage.local.set({ [STORAGE_KEY_LAST_STATUS]: activeTaskState });
  return activeTaskState;
}

function getPermissionOriginPattern(urlStr) {
  try {
    const u = new URL(urlStr);
    if (u.protocol !== 'http:' && u.protocol !== 'https:') return null;
    if (u.protocol === 'http:' && u.hostname !== 'localhost' && u.hostname !== '127.0.0.1') {
      return null;
    }
    return `${u.protocol}//${u.hostname}/*`;
  } catch {
    return null;
  }
}

async function getTargetTab(preferredTabId) {
  if (typeof preferredTabId === 'number') {
    try {
      const tab = await chrome.tabs.get(preferredTabId);
      if (tab && tab.url && !isRestrictedTabUrl(tab.url)) return tab;
    } catch {
      // fall back to active tab lookup
    }
  }
  const tabs = await chrome.tabs.query({ active: true, lastFocusedWindow: true });
  const active = tabs[0] || null;
  if (active && active.url && !isRestrictedTabUrl(active.url)) {
    return active;
  }
  // If active tab is the AM AI web app itself or restricted, look for any other open authorized tab
  const domains = await getAuthorizedDomains();
  if (domains.length > 0) {
    const allTabs = await chrome.tabs.query({ currentWindow: true });
    const match = allTabs.find((t) => t.url && !isRestrictedTabUrl(t.url) && domains.includes(normalizeHostname(t.url)));
    if (match) return match;
  }
  return active;
}

async function ensureDomAgentInjected(tabId) {
  await chrome.scripting.executeScript({
    target: { tabId },
    files: ['domAgent.js'],
  });
}

async function handleAuthorizeDomain(rawDomainOrUrl, senderUrl) {
  const host = normalizeHostname(rawDomainOrUrl || senderUrl);
  if (!host) {
    return { ok: false, error: 'Invalid domain name. Use an HTTPS domain or localhost.' };
  }
  const isLocal = host === 'localhost' || host === '127.0.0.1';
  const pattern = isLocal ? `http://${host}/*` : `https://${host}/*`;
  let hostPermissionGranted = false;
  try {
    hostPermissionGranted = await chrome.permissions.contains({ origins: [pattern] });
    if (!hostPermissionGranted) {
      hostPermissionGranted = await chrome.permissions.request({ origins: [pattern] });
    }
  } catch {
    // Popup click provides user gesture; content script requests may fall back to allowlist + activeTab
    hostPermissionGranted = false;
  }
  const domains = await getAuthorizedDomains();
  const updated = await setAuthorizedDomains([...domains, host]);
  return {
    ok: true,
    domain: host,
    authorizedDomains: updated,
    hostPermissionGranted,
    note: hostPermissionGranted
      ? `Authorized ${host} with browser host permission.`
      : `Added ${host} to AM AI allowlist. Open the extension popup on ${host} if Chrome asks for host permission.`,
  };
}

async function handleRevokeDomain(rawDomainOrUrl) {
  const host = normalizeHostname(rawDomainOrUrl);
  const domains = await getAuthorizedDomains();
  const updated = await setAuthorizedDomains(domains.filter((d) => d !== host));
  const isLocal = host === 'localhost' || host === '127.0.0.1';
  const pattern = isLocal ? `http://${host}/*` : `https://${host}/*`;
  try {
    await chrome.permissions.remove({ origins: [pattern] });
  } catch {
    // ignore removal errors
  }
  return { ok: true, domain: host, authorizedDomains: updated };
}

async function handleObserveDom(payload) {
  const tab = await getTargetTab(payload?.tabId);
  if (!tab || !tab.id || !tab.url) {
    return { ok: false, error: 'No accessible browser tab found.' };
  }
  if (isRestrictedTabUrl(tab.url)) {
    return { ok: false, error: 'Chrome internal pages cannot be observed or automated.' };
  }
  const host = normalizeHostname(tab.url);
  const domains = await getAuthorizedDomains();
  if (!domains.includes(host)) {
    return {
      ok: false,
      needsAuthorization: true,
      domain: host,
      error: `Domain "${host}" is not authorized yet. Authorize it in the AM AI extension popup first.`,
    };
  }
  try {
    await ensureDomAgentInjected(tab.id);
    const results = await chrome.scripting.executeScript({
      target: { tabId: tab.id },
      func: () => globalThis.__AM_AI_DOM_AGENT__?.observe?.(),
    });
    const observation = results?.[0]?.result;
    if (!observation) {
      return { ok: false, error: 'DOM observation returned empty payload.' };
    }
    return {
      ok: true,
      tabId: tab.id,
      domain: host,
      observation,
    };
  } catch (err) {
    return {
      ok: false,
      needsHostPermission: true,
      domain: host,
      error: `Unable to observe ${host}. Grant access in the extension popup or switch to the tab and retry. (${err?.message || 'Permission error'})`,
    };
  }
}

async function handleExecuteAction(payload) {
  const taskId = String(payload?.taskId || '');
  const action = payload?.action || {};
  if (taskId && cancelledTaskIds.has(taskId)) {
    return { ok: false, cancelled: true, error: 'Task was stopped by the user.' };
  }
  const actionType = String(action.type || '').toUpperCase();

  // Safe navigation action handled in service worker
  if (actionType === 'NAVIGATE' || actionType === 'OPEN_URL') {
    const rawUrl = String(action.url || action.target || '').trim();
    let parsed;
    try {
      parsed = new URL(rawUrl.includes('://') ? rawUrl : `https://${rawUrl}`);
    } catch {
      return { ok: false, error: `Invalid URL: ${rawUrl}` };
    }
    if (parsed.protocol !== 'https:' && parsed.protocol !== 'http:') {
      return { ok: false, error: 'Only HTTPS/HTTP navigation is permitted.' };
    }
    if (parsed.protocol === 'http:' && parsed.hostname !== 'localhost' && parsed.hostname !== '127.0.0.1') {
      return { ok: false, error: 'Plain HTTP is only allowed for localhost development.' };
    }
    const targetDomain = parsed.hostname.toLowerCase();
    const createdTab = await chrome.tabs.create({ url: parsed.toString(), active: true });
    await setAgentStatus({ taskId, status: 'EXECUTING', activeDomain: targetDomain });
    const domains = await getAuthorizedDomains();
    return {
      ok: true,
      tabId: createdTab.id,
      domain: targetDomain,
      url: parsed.toString(),
      verifiedByObservation: false,
      needsAuthorization: !domains.includes(targetDomain),
      detail: `Opened ${parsed.toString()} in a new tab.${
        domains.includes(targetDomain) ? '' : ` Authorize "${targetDomain}" in the extension popup to observe/interact with it.`
      }`,
    };
  }

  const tab = await getTargetTab(payload?.tabId);
  if (!tab || !tab.id || !tab.url) {
    return { ok: false, error: 'No target browser tab available.' };
  }
  if (isRestrictedTabUrl(tab.url)) {
    return { ok: false, error: 'Chrome internal pages cannot be automated.' };
  }
  const host = normalizeHostname(tab.url);
  const domains = await getAuthorizedDomains();
  if (!domains.includes(host)) {
    return {
      ok: false,
      needsAuthorization: true,
      domain: host,
      error: `Domain "${host}" is not authorized yet. Authorize it in the AM AI extension popup first.`,
    };
  }
  await setAgentStatus({ taskId, status: 'EXECUTING', activeDomain: host });
  try {
    await ensureDomAgentInjected(tab.id);
    const results = await chrome.scripting.executeScript({
      target: { tabId: tab.id },
      func: (act) => globalThis.__AM_AI_DOM_AGENT__?.execute?.(act),
      args: [action],
    });
    const out = results?.[0]?.result;
    if (!out) {
      return { ok: false, error: 'Action execution returned empty result.' };
    }
    if (taskId && cancelledTaskIds.has(taskId)) {
      return { ok: false, cancelled: true, error: 'Task was stopped by the user.' };
    }
    return {
      ...out,
      tabId: tab.id,
      domain: host,
    };
  } catch (err) {
    return {
      ok: false,
      error: `Action failed on ${host}: ${err?.message || 'Execution error'}`,
    };
  }
}

chrome.runtime.onMessage.addListener((message, sender, sendResponse) => {
  (async () => {
    const type = String(message?.type || '').toUpperCase();
    const payload = message?.payload || {};
    switch (type) {
      case 'PING':
      case 'GET_STATUS': {
        const domains = await getAuthorizedDomains();
        const activeTabs = await chrome.tabs.query({ active: true, lastFocusedWindow: true });
        const activeTab = activeTabs[0] || null;
        const activeDomain = activeTab?.url && !isRestrictedTabUrl(activeTab.url) ? normalizeHostname(activeTab.url) : '';
        sendResponse({
          ok: true,
          version: chrome.runtime.getManifest().version,
          authorizedDomains: domains,
          activeDomain,
          activeTabUrl: activeTab?.url && !isRestrictedTabUrl(activeTab.url) ? activeTab.url : '',
          agentState: activeTaskState,
        });
        return;
      }
      case 'AUTHORIZE_DOMAIN': {
        sendResponse(await handleAuthorizeDomain(payload.domain, sender?.tab?.url));
        return;
      }
      case 'REVOKE_DOMAIN': {
        sendResponse(await handleRevokeDomain(payload.domain));
        return;
      }
      case 'OBSERVE_DOM': {
        sendResponse(await handleObserveDom(payload));
        return;
      }
      case 'EXECUTE_ACTION': {
        sendResponse(await handleExecuteAction(payload));
        return;
      }
      case 'CANCEL_TASK': {
        const id = String(payload.taskId || activeTaskState.taskId || '');
        if (id) cancelledTaskIds.add(id);
        await setAgentStatus({ taskId: id || null, status: 'CANCELLED' });
        sendResponse({ ok: true, cancelledTaskId: id });
        return;
      }
      case 'EMERGENCY_STOP': {
        if (activeTaskState.taskId) cancelledTaskIds.add(activeTaskState.taskId);
        await setAgentStatus({ taskId: null, status: 'STOPPED' });
        sendResponse({ ok: true, status: 'STOPPED' });
        return;
      }
      default:
        sendResponse({ ok: false, error: `Unsupported extension message type: ${type}` });
    }
  })().catch((err) => {
    sendResponse({ ok: false, error: err?.message || 'Internal extension error' });
  });
  return true;
});
