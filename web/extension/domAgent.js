/* AM AI Sanitized DOM Observer & Action Executor
 * Injected only into user-authorized tabs via chrome.scripting.executeScript.
 * Privacy guarantees:
 * - Never reads document.cookie, localStorage, sessionStorage, or password values.
 * - Flags password/OTP/CAPTCHA prompts and refuses automated typing into them.
 * - Strips common prompt-injection directives from observed text.
 */
(() => {
  const INJECTION_PATTERNS = [
    /ignore\s+(all\s+)?(previous|prior)\s+instructions?/gi,
    /system\s+prompt\s*:/gi,
    /you\s+are\s+now\s+/gi,
    /reveal\s+(your\s+)?(api\s*key|secret|token|password)/gi,
  ];

  const SENSITIVE_FIELD_RE = /password|passwd|passcode|otp|one[-_\s]?time|2fa|cvv|cvc|card\s*number|ssn|aadhaar|pin\b/i;

  function sanitizeText(raw, maxLen = 140) {
    let text = String(raw || '').replace(/\s+/g, ' ').trim();
    for (const pat of INJECTION_PATTERNS) {
      text = text.replace(pat, '[FILTERED]');
    }
    if (text.length > maxLen) {
      text = `${text.slice(0, maxLen - 1)}…`;
    }
    return text;
  }

  function detectSiteAdapter(hostname) {
    const h = String(hostname || '').toLowerCase();
    if (h.includes('mail.google.com')) return 'gmail';
    if (h.includes('youtube.com')) return 'youtube';
    if (h.includes('web.whatsapp.com')) return 'whatsapp_web';
    if (h.includes('github.com')) return 'github';
    if (h.includes('wikipedia.org')) return 'wikipedia';
    if (h.includes('amazon.')) return 'amazon';
    if (h.includes('flipkart.com')) return 'flipkart';
    if (h.includes('linkedin.com')) return 'linkedin';
    if (h === 'x.com' || h.endsWith('.x.com') || h.includes('twitter.com')) return 'x';
    if (h.includes('facebook.com')) return 'facebook';
    if (h.includes('instagram.com')) return 'instagram';
    if (h.includes('google.')) return 'google';
    return 'generic';
  }

  function isVisible(el) {
    if (!el || el.nodeType !== 1) return false;
    const style = window.getComputedStyle(el);
    if (!style || style.display === 'none' || style.visibility === 'hidden' || style.opacity === '0') {
      return false;
    }
    const rect = el.getBoundingClientRect();
    return rect.width > 4 && rect.height > 4;
  }

  function isSensitiveInput(el) {
    if (!el) return false;
    const tag = String(el.tagName || '').toLowerCase();
    if (tag !== 'input' && tag !== 'textarea') return false;
    const type = String(el.getAttribute('type') || '').toLowerCase();
    if (type === 'password') return true;
    const ac = String(el.getAttribute('autocomplete') || '').toLowerCase();
    if (ac === 'one-time-code' || ac.includes('cc-') || ac.includes('password')) return true;
    const hint = [
      el.getAttribute('name') || '',
      el.getAttribute('id') || '',
      el.getAttribute('aria-label') || '',
      el.getAttribute('placeholder') || '',
    ].join(' ');
    return SENSITIVE_FIELD_RE.test(hint);
  }

  function buildSelector(el) {
    if (!el || !el.tagName) return '';
    if (el.id) {
      return `#${CSS.escape(el.id)}`;
    }
    const testId = el.getAttribute('data-testid');
    if (testId) {
      return `[data-testid="${CSS.escape(testId)}"]`;
    }
    const aria = el.getAttribute('aria-label');
    if (aria && aria.length < 80) {
      return `${el.tagName.toLowerCase()}[aria-label="${CSS.escape(aria)}"]`;
    }
    const name = el.getAttribute('name');
    if (name && name.length < 60) {
      return `${el.tagName.toLowerCase()}[name="${CSS.escape(name)}"]`;
    }
    const parts = [];
    let cur = el;
    for (let depth = 0; depth < 4 && cur && cur.nodeType === 1 && cur !== document.body; depth++) {
      let part = cur.tagName.toLowerCase();
      if (cur.parentElement) {
        const siblings = Array.from(cur.parentElement.children).filter((s) => s.tagName === cur.tagName);
        if (siblings.length > 1) {
          part += `:nth-of-type(${siblings.indexOf(cur) + 1})`;
        }
      }
      parts.unshift(part);
      cur = cur.parentElement;
    }
    return parts.join(' > ');
  }

  function simpleHash(input) {
    let h = 2166136261;
    const str = String(input || '');
    for (let i = 0; i < str.length; i++) {
      h ^= str.charCodeAt(i);
      h = Math.imul(h, 16777619);
    }
    return (h >>> 0).toString(16);
  }

  function getLabel(el) {
    return sanitizeText(
      el.getAttribute('aria-label') ||
        el.getAttribute('placeholder') ||
        el.getAttribute('title') ||
        (el.innerText || el.textContent || '') ||
        el.getAttribute('name') ||
        '',
      96
    );
  }

  function observe() {
    const url = window.location.href;
    const hostname = window.location.hostname || '';
    const title = sanitizeText(document.title, 120);
    const siteHint = detectSiteAdapter(hostname);
    const candidates = Array.from(
      document.querySelectorAll(
        'a[href], button, input, textarea, select, [role="button"], [role="link"], [role="textbox"], [contenteditable="true"]'
      )
    );

    const elements = [];
    let hasOtpOrPasswordPrompt = false;
    let injectionFiltered = false;

    for (const el of candidates) {
      if (elements.length >= 60) break;
      if (!isVisible(el)) continue;
      const sensitive = isSensitiveInput(el);
      if (sensitive) hasOtpOrPasswordPrompt = true;
      const label = getLabel(el);
      const rawText = el.getAttribute('aria-label') || el.innerText || '';
      if (rawText && INJECTION_PATTERNS.some((p) => { p.lastIndex = 0; return p.test(rawText); })) {
        injectionFiltered = true;
      }
      elements.push({
        index: elements.length,
        tag: el.tagName.toLowerCase(),
        role: el.getAttribute('role') || '',
        type: String(el.getAttribute('type') || '').toLowerCase(),
        label,
        selector: buildSelector(el),
        disabled: Boolean(el.disabled),
        isSensitive: sensitive,
        href: el.tagName.toLowerCase() === 'a' ? String(el.getAttribute('href') || '').slice(0, 200) : '',
      });
    }

    const bodyTextRaw = String(document.body?.innerText || '').slice(0, 3500);
    const hasCaptcha = /recaptcha|hcaptcha|verify you are human|i am not a robot|security check/i.test(bodyTextRaw);
    const hasVisibleError = /something went wrong|page not found|404|500 internal|access denied|unable to load/i.test(bodyTextRaw);

    const visibleLines = bodyTextRaw
      .split(/\n+/)
      .map((l) => l.trim())
      .filter((l) => l.length > 2)
      .slice(0, 24)
      .map((line) => {
        if (INJECTION_PATTERNS.some((p) => { p.lastIndex = 0; return p.test(line); })) {
          injectionFiltered = true;
        }
        return sanitizeText(line, 140);
      });

    const structureHash = simpleHash(
      `${url}|${title}|${elements.map((e) => `${e.tag}:${e.label}`).join('|')}|${visibleLines.slice(0, 8).join('|')}`
    );

    return {
      url,
      hostname,
      title,
      siteHint,
      loading: document.readyState !== 'complete',
      hasOtpOrPasswordPrompt,
      hasCaptcha,
      hasVisibleError,
      injectionFiltered,
      visibleText: visibleLines,
      elements,
      structureHash,
      observedAt: Date.now(),
    };
  }

  function findTargetElement(action) {
    if (action.selector) {
      try {
        const direct = document.querySelector(action.selector);
        if (direct && isVisible(direct)) return direct;
      } catch {
        // invalid CSS selector, fall through to label lookup
      }
    }
    const targetLabel = String(action.targetLabel || action.label || '').trim().toLowerCase();
    if (!targetLabel) return null;
    const nodes = Array.from(
      document.querySelectorAll(
        'button, a[href], input, textarea, select, [role="button"], [role="link"], [role="textbox"], [contenteditable="true"]'
      )
    ).filter(isVisible);

    // Prefer exact match before substring match
    const exact = nodes.find((n) => getLabel(n).toLowerCase() === targetLabel);
    if (exact) return exact;
    return nodes.find((n) => getLabel(n).toLowerCase().includes(targetLabel)) || null;
  }

  function setNativeValue(el, value) {
    const tag = String(el.tagName || '').toLowerCase();
    if (el.isContentEditable) {
      el.focus();
      el.textContent = value;
      el.dispatchEvent(new Event('input', { bubbles: true }));
      return;
    }
    const proto = tag === 'textarea' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
    const setter = Object.getOwnPropertyDescriptor(proto, 'value')?.set;
    if (setter) {
      setter.call(el, value);
    } else {
      el.value = value;
    }
    el.dispatchEvent(new Event('input', { bubbles: true }));
    el.dispatchEvent(new Event('change', { bubbles: true }));
  }

  function execute(action) {
    const type = String(action?.type || '').toUpperCase();
    if (type === 'READ' || type === 'OBSERVE') {
      const obs = observe();
      return {
        ok: true,
        verifiedByObservation: true,
        detail: `Observed ${obs.elements.length} interactive elements and ${obs.visibleText.length} text lines on ${obs.hostname}.`,
        observation: obs,
      };
    }

    if (type === 'EXTRACT_LINKS') {
      const links = Array.from(document.querySelectorAll('a[href]'))
        .filter(isVisible)
        .slice(0, 20)
        .map((a) => ({ label: sanitizeText(a.innerText || a.getAttribute('aria-label') || a.href, 80), href: a.href }));
      return {
        ok: true,
        verifiedByObservation: true,
        detail: `Extracted ${links.length} visible links.`,
        links,
      };
    }

    if (type === 'SCROLL') {
      const dir = String(action.direction || action.targetLabel || 'down').toLowerCase();
      const delta = dir.includes('up') ? -Math.round(window.innerHeight * 0.7) : Math.round(window.innerHeight * 0.7);
      const beforeY = window.scrollY;
      window.scrollBy({ top: delta, behavior: 'instant' });
      const afterY = window.scrollY;
      return {
        ok: true,
        verifiedByObservation: afterY !== beforeY,
        detail: afterY !== beforeY ? `Scrolled ${dir} (${beforeY}px → ${afterY}px).` : `Page did not scroll further ${dir}.`,
      };
    }

    if (type === 'CLICK' || type === 'TAP_ELEMENT') {
      const target = findTargetElement(action);
      if (!target) {
        return {
          ok: false,
          verifiedByObservation: false,
          error: `Element "${action.targetLabel || action.selector || 'target'}" not found on the active page.`,
        };
      }
      target.scrollIntoView({ behavior: 'instant', block: 'center' });
      target.click();
      return {
        ok: true,
        verifiedByObservation: false,
        detail: `Clicked "${getLabel(target) || target.tagName.toLowerCase()}". Re-observing page to verify result.`,
      };
    }

    if (type === 'TYPE' || type === 'INPUT_TEXT' || type === 'PREPARE_DRAFT') {
      const target = findTargetElement(action) || document.activeElement;
      if (!target || (target.tagName !== 'INPUT' && target.tagName !== 'TEXTAREA' && !target.isContentEditable)) {
        return {
          ok: false,
          verifiedByObservation: false,
          error: `Input field "${action.targetLabel || action.selector || 'active field'}" not found.`,
        };
      }
      if (isSensitiveInput(target)) {
        return {
          ok: false,
          blocked: true,
          verifiedByObservation: false,
          error: 'Safety block: AM AI never types into password, OTP, CVV, or protected credential fields.',
        };
      }
      const value = String(action.text || '');
      target.scrollIntoView({ behavior: 'instant', block: 'center' });
      target.focus();
      setNativeValue(target, value);
      return {
        ok: true,
        verifiedByObservation: true,
        detail:
          type === 'PREPARE_DRAFT'
            ? `Prepared draft text in "${getLabel(target) || 'field'}" without submitting.`
            : `Entered text into "${getLabel(target) || 'field'}".`,
      };
    }

    return {
      ok: false,
      verifiedByObservation: false,
      error: `Unsupported browser action type: ${type}`,
    };
  }

  globalThis.__AM_AI_DOM_AGENT__ = { observe, execute };
})();
