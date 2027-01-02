import test from 'node:test';
import assert from 'node:assert/strict';

import {
  buildFreefallExportBundle,
  FREEFALL_MODES,
  loadFreefallMode,
  shouldAutoDispatchInMode,
} from '../src/services/agent/freefallModeState.js';

test('Freefall defaults to GUIDE mode and never auto-dispatches in GUIDE or DRY_RUN', () => {
  assert.deepEqual([...FREEFALL_MODES], ['GUIDE', 'CONFIRM', 'DRY_RUN']);
  assert.equal(loadFreefallMode(), 'GUIDE');
  assert.equal(shouldAutoDispatchInMode('GUIDE'), false);
  assert.equal(shouldAutoDispatchInMode('DRY_RUN'), false);
  assert.equal(shouldAutoDispatchInMode('CONFIRM'), true);
});

test('buildFreefallExportBundle redacts sensitive notes and timeline entries', () => {
  const bundle = buildFreefallExportBundle({
    mode: 'GUIDE',
    status: 'GUIDING',
    readiness: { overallReady: true, generatedAtMs: 1, checks: [] },
    scopedNotes: {
      'example.com': 'Use dark mode. OTP is 998877',
    },
    timeline: [
      {
        id: 't1',
        kind: 'TYPE',
        summary: 'Entered password=MyPassword123',
        mode: 'GUIDE',
        timestampMs: 1000,
      },
    ],
    traces: [{ actionId: 'a1', actionKind: 'GUIDE', totalMs: 42 }],
  });

  const serialized = JSON.stringify(bundle);
  assert.equal(bundle.schema, 'am_ai_freefall_local_export_v1');
  assert.equal(bundle.platform, 'WEB');
  assert.equal(bundle.operatingMode, 'GUIDE');
  assert.ok(!serialized.includes('998877'));
  assert.ok(!serialized.includes('MyPassword123'));
  assert.ok(serialized.includes('[REDACTED_OTP]'));
});
