const statusBadge = document.getElementById('statusBadge');
const versionMeta = document.getElementById('versionMeta');
const domainBadge = document.getElementById('domainBadge');
const activeDomainEl = document.getElementById('activeDomain');
const toggleAuthBtn = document.getElementById('toggleAuthBtn');
const domainList = document.getElementById('domainList');
const emergencyStopBtn = document.getElementById('emergencyStopBtn');

let currentDomain = '';
let isAuthorized = false;

function sendBg(type, payload = {}) {
  return new Promise((resolve) => {
    chrome.runtime.sendMessage({ type, payload }, (res) => {
      resolve(res || { ok: false, error: 'No response' });
    });
  });
}

async function refresh() {
  const res = await sendBg('GET_STATUS');
  if (!res.ok) {
    statusBadge.textContent = 'OFFLINE';
    statusBadge.className = 'badge badge-stop';
    return;
  }
  versionMeta.textContent = `Bridge v${res.version} • Status: ${res.agentState?.status || 'IDLE'}`;
  const state = res.agentState?.status || 'IDLE';
  if (state === 'STOPPED' || state === 'CANCELLED') {
    statusBadge.textContent = state;
    statusBadge.className = 'badge badge-stop';
  } else if (state === 'EXECUTING') {
    statusBadge.textContent = 'RUNNING';
    statusBadge.className = 'badge';
  } else {
    statusBadge.textContent = 'READY';
    statusBadge.className = 'badge';
  }

  currentDomain = res.activeDomain || '';
  const domains = Array.isArray(res.authorizedDomains) ? res.authorizedDomains : [];
  isAuthorized = Boolean(currentDomain) && domains.includes(currentDomain);

  if (!currentDomain) {
    activeDomainEl.textContent = 'Internal or restricted browser page';
    domainBadge.textContent = 'N/A';
    domainBadge.className = 'badge badge-warn';
    toggleAuthBtn.disabled = true;
    toggleAuthBtn.textContent = 'Cannot Authorize This Page';
  } else {
    activeDomainEl.textContent = currentDomain;
    toggleAuthBtn.disabled = false;
    if (isAuthorized) {
      domainBadge.textContent = 'AUTHORIZED';
      domainBadge.className = 'badge';
      toggleAuthBtn.textContent = `Revoke ${currentDomain}`;
      toggleAuthBtn.className = 'btn-muted';
    } else {
      domainBadge.textContent = 'BLOCKED';
      domainBadge.className = 'badge badge-warn';
      toggleAuthBtn.textContent = `Authorize ${currentDomain}`;
      toggleAuthBtn.className = 'btn-primary';
    }
  }

  domainList.innerHTML = '';
  if (domains.length === 0) {
    const li = document.createElement('li');
    li.textContent = 'No domains authorized yet.';
    li.style.color = '#64748b';
    domainList.appendChild(li);
  } else {
    for (const d of domains) {
      const li = document.createElement('li');
      const span = document.createElement('span');
      span.textContent = d;
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'btn-muted';
      btn.textContent = 'Revoke';
      btn.addEventListener('click', async () => {
        await sendBg('REVOKE_DOMAIN', { domain: d });
        refresh();
      });
      li.appendChild(span);
      li.appendChild(btn);
      domainList.appendChild(li);
    }
  }
}

toggleAuthBtn.addEventListener('click', async () => {
  if (!currentDomain) return;
  if (isAuthorized) {
    await sendBg('REVOKE_DOMAIN', { domain: currentDomain });
  } else {
    await sendBg('AUTHORIZE_DOMAIN', { domain: currentDomain });
  }
  refresh();
});

emergencyStopBtn.addEventListener('click', async () => {
  await sendBg('EMERGENCY_STOP');
  refresh();
});

refresh();
