import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { createDataStore } from '../server/dataStore.js';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const webRoot = path.resolve(__dirname, '..');

test('dataStore persists, updates, sync-merges, and deletes voice macros with step sanitization', () => {
  const tmpDir = path.join('/tmp', `macro_store_test_${Date.now()}_${Math.random().toString(36).slice(2)}`);
  fs.mkdirSync(tmpDir, { recursive: true });
  try {
    const store = createDataStore({ baseDir: tmpDir });

    const upsertRes = store.upsertMacro(
      {
        id: 'macro_focus_1',
        name: 'Focus Protocol',
        triggerKeyword: 'focus mode',
        enabled: true,
        steps: [
          { id: 's1', type: 'OPEN_SCREEN', label: 'Open Smart Home', target: 'smart_home' },
          { id: 's2', type: 'SMART_HOME_SCENE', label: 'Set Lights to Focus', target: 'LAB_FOCUS' },
          { id: 'bad', type: 'INVALID_TYPE', label: '', target: '' },
        ],
        createdAt: 1000,
        updatedAt: 1000,
        runCount: 0,
      },
      'user_macro_test'
    );

    assert.equal(upsertRes.ok, true);
    assert.equal(upsertRes.macro.id, 'macro_focus_1');
    assert.equal(upsertRes.macro.steps.length, 2);
    assert.equal(upsertRes.macro.steps[0].type, 'OPEN_SCREEN');
    assert.equal(upsertRes.macro.steps[1].target, 'LAB_FOCUS');

    const loaded = store.getMacros('user_macro_test');
    assert.equal(loaded.length, 1);
    assert.equal(loaded[0].triggerKeyword, 'focus mode');

    // Merge newer update and another device macro via sync
    const merged = store.mergeSyncSnapshot(
      {
        macros: [
          {
            id: 'macro_focus_1',
            name: 'Focus Protocol Updated',
            triggerKeyword: 'focus mode',
            enabled: true,
            steps: [
              { id: 's1', type: 'OPEN_SCREEN', label: 'Open Smart Home', target: 'smart_home' },
              { id: 's2', type: 'SMART_HOME_SCENE', label: 'Set Lights to Focus', target: 'LAB_FOCUS' },
            ],
            createdAt: 1000,
            updatedAt: 2000,
            runCount: 3,
          },
          {
            id: 'macro_brief_2',
            name: 'Morning Run',
            triggerKeyword: 'morning run',
            enabled: true,
            steps: [
              { id: 's3', type: 'AI_PROMPT', label: 'Briefing', target: 'Give me my daily briefing' },
            ],
            createdAt: 1500,
            updatedAt: 1500,
            runCount: 1,
          },
        ],
      },
      'user_macro_test'
    );

    assert.equal(merged.persisted, true);
    assert.equal(merged.macros.length, 2);
    const updatedFocus = merged.macros.find((m) => m.id === 'macro_focus_1');
    assert.equal(updatedFocus?.name, 'Focus Protocol Updated');
    assert.equal(updatedFocus?.runCount, 3);

    // Tombstone deletion prevents older snapshot from resurrecting deleted macro
    const deleted = store.deleteMacro('macro_brief_2', 'user_macro_test');
    assert.equal(deleted.ok, true);

    const afterDelete = store.getMacros('user_macro_test');
    assert.equal(afterDelete.some((m) => m.id === 'macro_brief_2'), false);
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('Web Macro Builder exposes Focus preset, live recording, step editor, and voice/chat triggers', () => {
  const macrosTs = fs.readFileSync(path.join(webRoot, 'src/services/macros.ts'), 'utf8');
  const panelTsx = fs.readFileSync(path.join(webRoot, 'src/components/MacroBuilderPanel.tsx'), 'utf8');
  const automationTsx = fs.readFileSync(path.join(webRoot, 'src/views/AutomationView.tsx'), 'utf8');
  const appTsx = fs.readFileSync(path.join(webRoot, 'src/App.tsx'), 'utf8');

  assert.match(macrosTs, /FOCUS_ROUTINE_TEMPLATE/);
  assert.match(macrosTs, /Open Smart Home/);
  assert.match(macrosTs, /Set Lights to Focus/);
  assert.match(macrosTs, /matchMacroByVoiceOrText/);

  assert.match(panelTsx, /RECORD LIVE MACRO/);
  assert.match(panelTsx, /FOCUS PRESET/);
  assert.match(panelTsx, /ACTION SEQUENCE/);

  assert.match(automationTsx, /<MacroBuilderPanel/);
  assert.match(appTsx, /executeVoiceMacro/);
  assert.match(appTsx, /matchMacroByVoiceOrText/);
  assert.match(appTsx, /macro-recording-banner/);
});

test('Web Macro Builder uses @dnd-kit/react sortable drag handles alongside arrow fallbacks', () => {
  const pkgJson = JSON.parse(fs.readFileSync(path.join(webRoot, 'package.json'), 'utf8'));
  const macrosTs = fs.readFileSync(path.join(webRoot, 'src/services/macros.ts'), 'utf8');
  const panelTsx = fs.readFileSync(path.join(webRoot, 'src/components/MacroBuilderPanel.tsx'), 'utf8');

  assert.ok(pkgJson.dependencies['@dnd-kit/react']);
  assert.ok(pkgJson.dependencies['@dnd-kit/helpers']);
  assert.match(macrosTs, /export function reorderMacroSteps/);

  assert.match(panelTsx, /from '@dnd-kit\/react'/);
  assert.match(panelTsx, /from '@dnd-kit\/react\/sortable'/);
  assert.match(panelTsx, /from '@dnd-kit\/helpers'/);
  assert.match(panelTsx, /<DragDropProvider/);
  assert.match(panelTsx, /useSortable/);
  assert.match(panelTsx, /handleRef/);
  assert.match(panelTsx, /isDragging/);
  assert.match(panelTsx, /macro-step-drag-handle-/);
  assert.match(panelTsx, /Move step \$\{index \+ 1\} up/);
  assert.match(panelTsx, /Move step \$\{index \+ 1\} down/);
});

test('Web and Android Macro Builders provide categorized Step Template Libraries with Morning Routine and Security Lock', () => {
  const macrosTs = fs.readFileSync(path.join(webRoot, 'src/services/macros.ts'), 'utf8');
  const panelTsx = fs.readFileSync(path.join(webRoot, 'src/components/MacroBuilderPanel.tsx'), 'utf8');

  assert.match(macrosTs, /export const MACRO_TEMPLATES/);
  assert.match(macrosTs, /Morning Routine/);
  assert.match(macrosTs, /Security Lock/);
  assert.match(macrosTs, /export function instantiateTemplateSteps/);
  assert.match(macrosTs, /export function filterTemplatesByCategory/);

  assert.match(panelTsx, /macro-template-library-toggle/);
  assert.match(panelTsx, /macro-template-library-panel/);
  assert.match(panelTsx, /macro-template-cat-/);
  assert.match(panelTsx, /macro-template-use-/);
  assert.match(panelTsx, /macro-template-append-/);
});

test('Web and Android Macro Builders provide categorized Step Template Libraries with Morning Routine and Security Lock', () => {
  const macrosTs = fs.readFileSync(path.join(webRoot, 'src/services/macros.ts'), 'utf8');
  const panelTsx = fs.readFileSync(path.join(webRoot, 'src/components/MacroBuilderPanel.tsx'), 'utf8');

  assert.match(macrosTs, /export const MACRO_TEMPLATES/);
  assert.match(macrosTs, /Morning Routine/);
  assert.match(macrosTs, /Security Lock/);
  assert.match(macrosTs, /export function instantiateTemplateSteps/);
  assert.match(macrosTs, /export function filterTemplatesByCategory/);

  assert.match(panelTsx, /macro-template-library-toggle/);
  assert.match(panelTsx, /macro-template-library-panel/);
  assert.match(panelTsx, /macro-template-cat-/);
  assert.match(panelTsx, /macro-template-use-/);
  assert.match(panelTsx, /macro-template-append-/);
});
