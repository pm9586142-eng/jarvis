import type { LocalVoiceCommand } from './voiceCommands';

export function normalizeVoiceText(rawText?: string): string;
export function stripWakeWordPrefixes(normalized?: string): string;
export function parseLocalVoiceCommand(rawText?: string): LocalVoiceCommand | null;
