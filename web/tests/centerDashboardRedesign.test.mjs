import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';

function readWebFile(relPath) {
  return fs.readFileSync(path.resolve(process.cwd(), relPath), 'utf8');
}

test('Center Dashboard Redesign renders minimal Home header, circular AMReactor default + 3D toggle, dynamic greeting, voice pill, chat input, 4 shortcuts, and honest 4-item status bar', () => {
  const dashboardSrc = readWebFile('src/views/DashboardView.tsx');
  const storageSrc = readWebFile('src/services/storage.ts');
  const reactorSrc = readWebFile('src/components/AMReactor.tsx');
  const appSrc = readWebFile('src/App.tsx');

  // Default core visual is circular AMReactor
  assert.match(storageSrc, /centerCoreVisualMode:\s*'arc_reactor'/);
  assert.match(reactorSrc, /am-reactor-core-text/);

  // Minimal top header on Home only
  assert.match(dashboardSrc, /data-testid="home-minimal-header"/);
  assert.match(dashboardSrc, /COSMIC INTELLIGENCE/);
  assert.match(dashboardSrc, /data-testid="home-connection-pill"/);
  assert.match(dashboardSrc, /data-testid="home-settings-shortcut"/);
  assert.match(dashboardSrc, /data-testid="home-profile-btn"/);
  assert.match(appSrc, /activeScreen === 'dashboard' && !effectiveClassicMode/);

  // Dynamic Sir greeting + subtitle
  assert.match(dashboardSrc, /getTimeGreeting/);
  assert.match(dashboardSrc, /I am AM AI\. How can I help you today\?/);

  // Voice activation + central Ask AM AI anything input
  assert.match(dashboardSrc, /data-testid="talk-to-am-btn"/);
  assert.match(dashboardSrc, /Activate Voice/);
  assert.match(dashboardSrc, /placeholder="Ask AM AI anything\.\.\."/);
  assert.match(dashboardSrc, /data-testid="dashboard-chat-input"/);
  assert.match(dashboardSrc, /data-testid="dashboard-attach-btn"/);
  assert.match(dashboardSrc, /data-testid="dashboard-input-mic-btn"/);
  assert.match(dashboardSrc, /data-testid="dashboard-chat-send-btn"/);

  // Exactly 4 Quick Shortcuts
  assert.match(dashboardSrc, /id:\s*'am_player',\s*label:\s*'AM Player'/);
  assert.match(dashboardSrc, /id:\s*'browser',\s*label:\s*'Browser'/);
  assert.match(dashboardSrc, /id:\s*'memory',\s*label:\s*'Memory'/);
  assert.match(dashboardSrc, /id:\s*'tasks_notes',\s*label:\s*'Tasks & Notes'/);

  // Compact 4-item real status footer without fabricated telemetry
  assert.match(dashboardSrc, /data-testid="home-system-status-bar"/);
  assert.match(dashboardSrc, /AI Connected/);
  assert.match(dashboardSrc, /Voice Ready/);
  assert.match(dashboardSrc, /Memory Active/);
  assert.match(dashboardSrc, /Media Ready/);
});

test('SidebarNav uses streamlined 8 primary navigation items plus collapsible Subsystems drawer without duplicate chat shortcuts', () => {
  const sidebarSrc = readWebFile('src/components/SidebarNav.tsx');

  for (const key of [
    'home',
    'ai_chat',
    'voice_assistant',
    'youtube',
    'browser',
    'memory_vault',
    'tasks',
    'settings',
  ]) {
    assert.ok(sidebarSrc.includes(`key: '${key}'`), `Expected primary nav item ${key}`);
  }

  assert.equal(sidebarSrc.includes("key: 'notes'"), false, 'Tasks & Notes should be combined cleanly');
  assert.equal(sidebarSrc.includes('NEURAL CHAT'), false, 'Duplicate footer chat button should be removed');
  assert.match(sidebarSrc, /nav-subsystems-toggle/);
  assert.match(sidebarSrc, /Powered by AM AI/);
});

test('Command Center includes customizable quick action bar synced with App settings', () => {
  const dashboardSrc = readWebFile('src/views/DashboardView.tsx');
  const appSrc = readWebFile('src/App.tsx');
  const barSrc = readWebFile('src/components/CommandCenterQuickActionBar.tsx');
  const storageSrc = readWebFile('src/services/storage.ts');

  assert.match(storageSrc, /export const DEFAULT_QUICK_ACTIONS/);
  assert.match(appSrc, /quickActions=\{settings\.quickActions \|\| \[\]\}/);
  assert.match(appSrc, /onUpdateQuickActions=/);
  assert.match(dashboardSrc, /CommandCenterQuickActionBar/);
  assert.match(dashboardSrc, /handleExecuteQuickAction/);

  assert.match(barSrc, /data-testid="command-center-quick-actions-bar"/);
  assert.match(barSrc, /data-testid="quick-actions-customize-btn"/);
  assert.match(barSrc, /data-testid="quick-actions-customizer-modal"/);
  assert.match(barSrc, /data-testid="quick-action-label-input"/);
  assert.match(barSrc, /data-testid="quick-action-type-select"/);
  assert.match(barSrc, /data-testid="quick-action-value-input"/);
  assert.match(barSrc, /data-testid="quick-action-save-btn"/);
  assert.match(barSrc, /data-testid="quick-action-reset-btn"/);
  assert.match(barSrc, /requiresUserConfirmation/);
  assert.match(barSrc, /validateSafeWebUrl/);
});

test('Command Center quick action bar supports instant JARVIS PROTOCOL execution', () => {
  const typesSrc = readWebFile('src/types/jarvis.ts');
  const storageSrc = readWebFile('src/services/storage.ts');
  const barSrc = readWebFile('src/components/CommandCenterQuickActionBar.tsx');
  const dashboardSrc = readWebFile('src/views/DashboardView.tsx');

  assert.match(typesSrc, /'PROTOCOL'/);
  assert.match(typesSrc, /export type SignatureProtocolId/);
  assert.match(storageSrc, /type: 'PROTOCOL'/);
  assert.match(storageSrc, /value: 'GOOD_MORNING'/);
  assert.match(storageSrc, /value: 'FOCUS'/);
  assert.match(storageSrc, /value: 'DIAGNOSTICS'/);
  assert.match(barSrc, /<option value="PROTOCOL">RUN PROTOCOL<\/option>/);
  assert.match(barSrc, /PROTOCOL_OPTIONS/);
  assert.match(dashboardSrc, /action\.type === 'PROTOCOL'/);
  assert.match(dashboardSrc, /triggerFocusTimer\(\)/);
  assert.match(dashboardSrc, /onRunProtocol\(protoId\)/);
});
