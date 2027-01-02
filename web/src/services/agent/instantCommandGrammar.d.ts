export type InstantCommandKind =
  | 'SCROLL_UP'
  | 'SCROLL_DOWN'
  | 'BACK'
  | 'HOME'
  | 'OPEN_APP'
  | 'OPEN_URL'
  | 'POINT_HINT'
  | 'PAUSE'
  | 'STOP'
  | 'CLEAR_OVERLAY'
  | 'NEXT_TAB'
  | 'PREV_TAB';

export interface InstantCommandResult {
  kind: InstantCommandKind;
  argument: string;
  label: string;
  repeatedFromPrevious: boolean;
}

export const REPEAT_WINDOW_MS: number;

export function parseInstantCommand(
  rawInput: string,
  options?: {
    lastCommand?: InstantCommandResult | null;
    lastCommandAtMs?: number;
    nowMs?: number;
  }
): InstantCommandResult | null;
