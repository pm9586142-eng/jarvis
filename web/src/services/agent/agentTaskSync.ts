import {
  collection,
  doc,
  limit,
  onSnapshot,
  orderBy,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  getDoc,
} from 'firebase/firestore';
import { getWebFirebaseServices } from '../firebaseClient';
import {
  normalizeLanguage,
  normalizeStatus,
  SharedAgentTaskRecord,
  toFirestoreAgentTaskDoc,
  WebAgentStep,
} from './sharedAgentContract.js';

const LOCAL_KEY = 'am_ai_web_agent_tasks_v1';
const CHECKPOINT_KEY = 'am_ai_web_agent_checkpoint_v1';

export interface AgentTaskCheckpoint {
  taskId: string;
  rawCommand: string;
  language: string;
  nextStepIndex: number;
  steps: WebAgentStep[];
  activeApp: string;
  reason: string;
  savedAt: number;
}

export function saveAgentCheckpoint(checkpoint: AgentTaskCheckpoint): void {
  if (typeof window === 'undefined') return;
  try {
    window.localStorage.setItem(CHECKPOINT_KEY, JSON.stringify(checkpoint));
  } catch {
    // ignore storage quota errors
  }
}

export function loadAgentCheckpoint(): AgentTaskCheckpoint | null {
  if (typeof window === 'undefined') return null;
  try {
    const raw = window.localStorage.getItem(CHECKPOINT_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as AgentTaskCheckpoint;
    return parsed?.taskId && Array.isArray(parsed.steps) ? parsed : null;
  } catch {
    return null;
  }
}

export function clearAgentCheckpoint(): void {
  if (typeof window === 'undefined') return;
  try {
    window.localStorage.removeItem(CHECKPOINT_KEY);
  } catch {
    // ignore storage errors
  }
}

export function loadLocalAgentTasks(): SharedAgentTaskRecord[] {
  if (typeof window === 'undefined') return [];
  try {
    const raw = window.localStorage.getItem(LOCAL_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed.slice(0, 50) : [];
  } catch {
    return [];
  }
}

export function saveLocalAgentTasks(tasks: SharedAgentTaskRecord[]): void {
  if (typeof window === 'undefined') return;
  try {
    window.localStorage.setItem(LOCAL_KEY, JSON.stringify(tasks.slice(0, 50)));
  } catch {
    // ignore storage quota errors
  }
}

export function mergeAgentTaskLists(
  local: SharedAgentTaskRecord[],
  remote: SharedAgentTaskRecord[]
): SharedAgentTaskRecord[] {
  const byId = new Map<string, SharedAgentTaskRecord>();
  for (const item of [...local, ...remote]) {
    if (!item?.id || item.deleted) continue;
    const prev = byId.get(item.id);
    if (!prev || (item.finishedAt || 0) >= (prev.finishedAt || 0)) {
      byId.set(item.id, item);
    }
  }
  return Array.from(byId.values())
    .sort((a, b) => (b.finishedAt || 0) - (a.finishedAt || 0))
    .slice(0, 50);
}

export function subscribeRemoteAgentTasks(
  onUpdate: (tasks: SharedAgentTaskRecord[], synced: boolean) => void
): () => void {
  const svc = getWebFirebaseServices();
  const uid = svc?.auth.currentUser?.uid;
  if (!svc || !uid) {
    onUpdate([], false);
    return () => {};
  }
  const q = query(
    collection(svc.db, 'users', uid, 'agentTasks'),
    orderBy('updatedAt', 'desc'),
    limit(50)
  );
  return onSnapshot(
    q,
    (snapshot) => {
      const items: SharedAgentTaskRecord[] = snapshot.docs
        .map((snap) => {
          const d = snap.data() as Record<string, unknown>;
          const createdMs = Number(d.clientCreatedAtMillis || Date.now());
          const updatedMs = Number(d.clientUpdatedAtMillis || createdMs);
          return {
            id: snap.id,
            platform: d.platform === 'ANDROID' ? 'ANDROID' : 'WEB',
            rawCommand: String(d.rawCommand || ''),
            language: normalizeLanguage(String(d.language || 'en')),
            status: normalizeStatus(String(d.status || 'IDLE')),
            activeApp: String(d.activeApp || ''),
            resultSummary: String(d.resultSummary || ''),
            stepsJson: String(d.stepsJson || '[]'),
            stepCount: Number(d.stepCount || 0),
            startedAt: createdMs,
            finishedAt: updatedMs,
            deleted: Boolean(d.deleted),
          } as SharedAgentTaskRecord;
        })
        .filter((it) => !it.deleted && Boolean(it.rawCommand));
      onUpdate(items, true);
    },
    () => {
      onUpdate([], false);
    }
  );
}

export async function pushAgentTaskToFirestore(params: {
  id: string;
  rawCommand: string;
  language: string;
  status: string;
  activeApp: string;
  resultSummary: string;
  steps: WebAgentStep[];
  startedAt: number;
  finishedAt: number;
}): Promise<{ synced: boolean; record: SharedAgentTaskRecord }> {
  const cleanId = params.id.replace(/[^a-zA-Z0-9_-]/g, '_').slice(0, 128) || `web_${Date.now()}`;
  const docPayload = toFirestoreAgentTaskDoc(
    {
      platform: 'WEB',
      rawCommand: params.rawCommand,
      language: params.language,
      status: params.status,
      activeApp: params.activeApp,
      resultSummary: params.resultSummary,
      steps: params.steps,
      startedAt: params.startedAt,
      finishedAt: params.finishedAt,
    },
    ''
  );
  const record: SharedAgentTaskRecord = {
    id: cleanId,
    platform: 'WEB',
    rawCommand: String(docPayload.rawCommand),
    language: normalizeLanguage(String(docPayload.language)),
    status: normalizeStatus(String(docPayload.status)),
    activeApp: String(docPayload.activeApp),
    resultSummary: String(docPayload.resultSummary),
    stepsJson: String(docPayload.stepsJson),
    stepCount: Number(docPayload.stepCount),
    startedAt: Number(docPayload.clientCreatedAtMillis),
    finishedAt: Number(docPayload.clientUpdatedAtMillis),
  };

  const localNext = mergeAgentTaskLists([record], loadLocalAgentTasks());
  saveLocalAgentTasks(localNext);

  const svc = getWebFirebaseServices();
  const uid = svc?.auth.currentUser?.uid;
  if (!svc || !uid) {
    return { synced: false, record };
  }

  try {
    const ref = doc(svc.db, 'users', uid, 'agentTasks', cleanId);
    const snap = await getDoc(ref);
    if (!snap.exists()) {
      await setDoc(ref, {
        ...docPayload,
        userId: uid,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    } else if (snap.data()?.deleted !== true) {
      await updateDoc(ref, {
        rawCommand: docPayload.rawCommand,
        language: docPayload.language,
        status: docPayload.status,
        activeApp: docPayload.activeApp,
        resultSummary: docPayload.resultSummary,
        stepsJson: docPayload.stepsJson,
        stepCount: docPayload.stepCount,
        clientUpdatedAtMillis: docPayload.clientUpdatedAtMillis,
        updatedAt: serverTimestamp(),
      });
    }
    return { synced: true, record };
  } catch {
    return { synced: false, record };
  }
}
