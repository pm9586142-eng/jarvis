import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';

function readWebFile(relPath) {
  return fs.readFileSync(path.resolve(process.cwd(), relPath), 'utf8');
}

test('AM Player cleanup completely removes circular avatar image from Web MediaControlView', () => {
  const mediaViewSrc = readWebFile('src/views/MediaControlView.tsx');
  assert.equal(
    mediaViewSrc.includes('am-player-avatar'),
    false,
    'Expected am-player-avatar image reference to be completely removed from MediaControlView.tsx'
  );
  assert.match(mediaViewSrc, /AM PLAYER/);
  assert.match(mediaViewSrc, /youtube/i);
});

test('App launches directly onto Center Dashboard and supports edge-to-edge ChatView workspace', () => {
  const appSrc = readWebFile('src/App.tsx');
  assert.match(appSrc, /if \(!cleanRel\) \{\s*return \{ screen: 'dashboard', isKnownPath: true \};\s*\}/);
  assert.match(appSrc, /nextScreen === 'dashboard' \? basePath : `\$\{basePath\}\$\{nextScreen\}`/);
  assert.match(appSrc, /navigateTo\('dashboard'\)/);
  assert.match(appSrc, /toggleSaveChatSession/);
  assert.match(appSrc, /chatMediaStageRect/);
  assert.match(appSrc, /activeScreen === 'chat'/);
});

test('ChatSidebar provides New Chat, Search, Saved Conversations, Chat History, Agents, and Settings', () => {
  const sidebarSrc = readWebFile('src/components/ChatSidebar.tsx');
  assert.match(sidebarSrc, /New Chat/);
  assert.match(sidebarSrc, /Search Chats/i);
  assert.match(sidebarSrc, /Saved Conversations/);
  assert.match(sidebarSrc, /Recent Conversations/);
  assert.match(sidebarSrc, /Chat History/);
  assert.match(sidebarSrc, /JARVIS_PRIME/);
  assert.match(sidebarSrc, /\{ag\.codename\} Agent/);
  assert.match(sidebarSrc, /VERONICA_RESEARCH/);
  assert.match(sidebarSrc, /DUM_E_ENGINEER/);
  assert.match(sidebarSrc, /Settings/);
  assert.match(sidebarSrc, /overflow-y-auto/);
  assert.match(sidebarSrc, /isSaved/);
});

test('ChatView implements ChatGPT-style wide workspace, right user / left borderless AI, inline media deck, and full composer', () => {
  const chatViewSrc = readWebFile('src/views/ChatView.tsx');
  assert.match(chatViewSrc, /h-dvh/);
  assert.match(chatViewSrc, /max-w-4xl|max-w-5xl|max-w-6xl/);
  assert.match(chatViewSrc, /items-end/);
  assert.match(chatViewSrc, /border-l-2/);
  assert.match(chatViewSrc, /from-violet-950/);
  assert.match(chatViewSrc, /Copy/);
  assert.match(chatViewSrc, /Regenerate/);
  assert.match(chatViewSrc, /Speak/);
  assert.match(chatViewSrc, /Stop/);
  assert.match(chatViewSrc, /ChatMediaDeck/);
  assert.match(chatViewSrc, /FullscreenMediaModal/);
  assert.match(chatViewSrc, /composer-voice-conversation-btn/);
  assert.match(chatViewSrc, /Attach/);
  assert.match(chatViewSrc, /Image/);
  assert.match(chatViewSrc, /File/);
  assert.match(chatViewSrc, /Send/);
});

test('MarkdownMessage supports safe Markdown images, tables, fenced code blocks, and links', () => {
  const mdSrc = readWebFile('src/components/MarkdownMessage.tsx');
  assert.match(mdSrc, /!\\\[/);
  assert.match(mdSrc, /<img/);
  assert.match(mdSrc, /<table/);
  assert.match(mdSrc, /```/);
  assert.match(mdSrc, /text-\[15px\]/);
});

test('Voice command executor attaches mediaTrack and mediaQueue payloads for inline YouTube chat playback', () => {
  const execSrc = readWebFile('src/services/media/voiceCommandExecutor.ts');
  assert.match(execSrc, /mediaTrack:/);
  assert.match(execSrc, /mediaQueue:/);
});

test('MediaMiniPlayer exposes real-time horizontal volume slider wired to mediaControllerRef.setVolume', () => {
  const miniSrc = readWebFile('src/components/MediaMiniPlayer.tsx');
  const appSrc = readWebFile('src/App.tsx');
  const controllerSrc = readWebFile('src/services/media/mediaPlaybackController.ts');

  assert.match(miniSrc, /type="range"/);
  assert.match(miniSrc, /data-testid="mini-player-volume-slider"/);
  assert.match(miniSrc, /onInput=\{.*onVolumeChange/s);
  assert.match(miniSrc, /onChange=\{.*onVolumeChange/s);
  assert.match(miniSrc, /data-testid="mini-player-volume-value"/);
  assert.match(appSrc, /onVolumeChange=\{\(lvl\) => mediaControllerRef\.current\?\.setVolume\(lvl\)\}/);
  assert.match(controllerSrc, /setVolume\(level: number\)/);
  assert.match(controllerSrc, /this\.setState\(\{ volume: clamped, isMuted: clamped === 0 \}\)/);
});
