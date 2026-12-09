import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const WEB_ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');

function readWebFile(relPath) {
  return fs.readFileSync(path.resolve(WEB_ROOT, relPath), 'utf8');
}

test('App.tsx animates SidebarNav and HeaderHud with Framer Motion and respects reducedMotion', () => {
  const pkg = JSON.parse(readWebFile('package.json'));
  assert.ok(pkg.dependencies['framer-motion'], 'framer-motion dependency must be present in web/package.json');

  const appSrc = readWebFile('src/App.tsx');

  // Imports Framer Motion primitives cleanly
  assert.match(
    appSrc,
    /import\s*\{[^}]*AnimatePresence[^}]*MotionConfig[^}]*motion[^}]*useAnimationControls[^}]*\}\s*from\s*'framer-motion'/
  );

  // Global MotionConfig respects effectiveReducedMotion (which tracks settings.reducedMotion)
  assert.match(
    appSrc,
    /<MotionConfig\s+reducedMotion=\{effectiveReducedMotion\s*\?\s*'always'\s*:\s*'user'\}>/
  );

  // SidebarNav & HeaderHud motion wrappers present with initial/animate/AnimatePresence & mobile transform guard
  assert.match(appSrc, /data-testid="sidebar-nav-motion"/);
  assert.match(appSrc, /max-lg:!transform-none/);
  assert.match(appSrc, /<AnimatePresence\s+mode="wait">/);
  assert.match(appSrc, /data-testid="header-hud-motion"/);
  assert.match(appSrc, /initial=\{effectiveReducedMotion\s*\?\s*false\s*:\s*\{\s*x:\s*-28,\s*opacity:\s*0\s*\}\}/);
  assert.match(appSrc, /initial=\{effectiveReducedMotion\s*\?\s*false\s*:\s*\{\s*y:\s*-20,\s*opacity:\s*0\s*\}\}/);
  assert.match(appSrc, /sidebarControls\.set\(\{\s*x:\s*-28,\s*opacity:\s*0\s*\}\)/);
  assert.match(appSrc, /headerControls\.set\(\{\s*y:\s*-20,\s*opacity:\s*0\s*\}\)/);
  assert.match(
    appSrc,
    /if\s*\(effectiveReducedMotion\)\s*\{\s*sidebarControls\.set\(\{\s*x:\s*0,\s*opacity:\s*1\s*\}\);\s*headerControls\.set\(\{\s*y:\s*0,\s*opacity:\s*1\s*\}\);/
  );
});
