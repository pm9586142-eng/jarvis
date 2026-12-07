import test from 'node:test';
import assert from 'node:assert/strict';
import { parseLocalVoiceCommand } from '../src/services/localVoiceCommands.js';

test('parseLocalVoiceCommand preserves all existing local commands and handles wake prefixes', () => {
  assert.equal(parseLocalVoiceCommand('stop'), 'STOP');
  assert.equal(parseLocalVoiceCommand('Hey AM AI, stop listening'), 'STOP');
  assert.equal(parseLocalVoiceCommand('Hey Jarvis, open security'), 'OPEN_SECURITY');
  assert.equal(parseLocalVoiceCommand('toggle lockdown'), 'TOGGLE_LOCKDOWN');
  assert.equal(parseLocalVoiceCommand("what's my battery level?"), 'CHECK_BATTERY');
  assert.equal(parseLocalVoiceCommand('start a new chat'), 'NEW_CHAT');
  assert.equal(parseLocalVoiceCommand('open brain center'), 'OPEN_BRAIN_CENTER');
  assert.equal(parseLocalVoiceCommand('open media control'), 'OPEN_MEDIA_CONTROL');
  assert.equal(parseLocalVoiceCommand('check provider health'), 'CHECK_PROVIDER_HEALTH');
  assert.equal(parseLocalVoiceCommand('replay welcome'), 'REPLAY_WELCOME');
});

test('parseLocalVoiceCommand parses power saving toggle, enable, and disable phrases', () => {
  // Toggle
  assert.equal(parseLocalVoiceCommand('toggle power saving'), 'TOGGLE_POWER_SAVING');
  assert.equal(parseLocalVoiceCommand('power saving'), 'TOGGLE_POWER_SAVING');
  assert.equal(parseLocalVoiceCommand('power saving mode'), 'TOGGLE_POWER_SAVING');
  assert.equal(parseLocalVoiceCommand('Hey AM, battery saver mode'), 'TOGGLE_POWER_SAVING');
  assert.equal(parseLocalVoiceCommand('flip low power mode'), 'TOGGLE_POWER_SAVING');

  // Enable
  assert.equal(parseLocalVoiceCommand('enable power saving'), 'ENABLE_POWER_SAVING');
  assert.equal(parseLocalVoiceCommand('turn on power saving mode'), 'ENABLE_POWER_SAVING');
  assert.equal(parseLocalVoiceCommand('Hey Jarvis, activate battery saver'), 'ENABLE_POWER_SAVING');
  assert.equal(parseLocalVoiceCommand('power saving on'), 'ENABLE_POWER_SAVING');
  assert.equal(parseLocalVoiceCommand('switch on power save mode please'), 'ENABLE_POWER_SAVING');

  // Disable
  assert.equal(parseLocalVoiceCommand('disable power saving'), 'DISABLE_POWER_SAVING');
  assert.equal(parseLocalVoiceCommand('turn off power saving'), 'DISABLE_POWER_SAVING');
  assert.equal(parseLocalVoiceCommand('Hey AM AI, deactivate battery saver mode'), 'DISABLE_POWER_SAVING');
  assert.equal(parseLocalVoiceCommand('power saving off'), 'DISABLE_POWER_SAVING');
  assert.equal(parseLocalVoiceCommand('exit low power mode'), 'DISABLE_POWER_SAVING');
});

test('parseLocalVoiceCommand parses reduced motion toggle, enable, and disable phrases', () => {
  // Toggle
  assert.equal(parseLocalVoiceCommand('toggle reduced motion'), 'TOGGLE_REDUCED_MOTION');
  assert.equal(parseLocalVoiceCommand('reduced motion'), 'TOGGLE_REDUCED_MOTION');
  assert.equal(parseLocalVoiceCommand('reduced motion mode'), 'TOGGLE_REDUCED_MOTION');
  assert.equal(parseLocalVoiceCommand('Hey AM, flip motion reduction'), 'TOGGLE_REDUCED_MOTION');

  // Enable
  assert.equal(parseLocalVoiceCommand('enable reduced motion'), 'ENABLE_REDUCED_MOTION');
  assert.equal(parseLocalVoiceCommand('turn on reduced motion mode'), 'ENABLE_REDUCED_MOTION');
  assert.equal(parseLocalVoiceCommand('reduce motion'), 'ENABLE_REDUCED_MOTION');
  assert.equal(parseLocalVoiceCommand('reduced motion on'), 'ENABLE_REDUCED_MOTION');
  assert.equal(parseLocalVoiceCommand('Hey Jarvis, activate minimal animations'), 'ENABLE_REDUCED_MOTION');

  // Disable
  assert.equal(parseLocalVoiceCommand('disable reduced motion'), 'DISABLE_REDUCED_MOTION');
  assert.equal(parseLocalVoiceCommand('turn off reduced motion'), 'DISABLE_REDUCED_MOTION');
  assert.equal(parseLocalVoiceCommand('stop reduced motion mode'), 'DISABLE_REDUCED_MOTION');
  assert.equal(parseLocalVoiceCommand('reduced motion off'), 'DISABLE_REDUCED_MOTION');
  assert.equal(parseLocalVoiceCommand('disable reduce motion'), 'DISABLE_REDUCED_MOTION');
});

test('parseLocalVoiceCommand returns null for blank inputs and general conversational prompts', () => {
  assert.equal(parseLocalVoiceCommand(''), null);
  assert.equal(parseLocalVoiceCommand('   '), null);
  assert.equal(parseLocalVoiceCommand('How does power saving mode affect CPU clock speed?'), null);
  assert.equal(parseLocalVoiceCommand('Explain what reduced motion does for accessibility'), null);
  assert.equal(parseLocalVoiceCommand('Summarize quantum entanglement in three sentences'), null);
});
