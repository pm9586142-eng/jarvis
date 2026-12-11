import {
  addDoc,
  collection,
  doc,
  onSnapshot,
  serverTimestamp,
  setDoc,
  updateDoc,
} from 'firebase/firestore';
import { CallSignalingSession, CallType, MessagingConversation } from '../types/messages';
import { getWebFirebaseServices } from './firebaseClient';
import { sendChatMessage } from './messagingService';

const DEFAULT_ICE_SERVERS: RTCIceServer[] = [
  { urls: ['stun:stun.l.google.com:19302', 'stun:stun1.l.google.com:19302'] },
];

const RING_TIMEOUT_MS = 45_000;

function resolveApiUrl(path: string): string {
  const base =
    typeof import.meta !== 'undefined' && import.meta.env?.VITE_API_BASE_URL
      ? String(import.meta.env.VITE_API_BASE_URL).trim().replace(/\/+$/, '')
      : '';
  return `${base}${path}`;
}

async function fetchIceServers(idToken?: string): Promise<RTCIceServer[]> {
  if (!idToken) return DEFAULT_ICE_SERVERS;
  try {
    const res = await fetch(resolveApiUrl('/api/messages/ice-servers'), {
      headers: {
        Authorization: `Bearer ${idToken}`,
        'X-Firebase-Id-Token': idToken,
      },
    });
    if (!res.ok) return DEFAULT_ICE_SERVERS;
    const data = (await res.json()) as { ok?: boolean; iceServers?: RTCIceServer[] };
    if (data.ok && Array.isArray(data.iceServers) && data.iceServers.length > 0) {
      return data.iceServers;
    }
  } catch {
    // fallback safely to Google STUN
  }
  return DEFAULT_ICE_SERVERS;
}

export interface ActiveCallMediaStreams {
  localStream: MediaStream | null;
  remoteStream: MediaStream | null;
}

export type WebRtcConnectionHealth = 'connecting' | 'connected' | 'reconnecting' | 'failed';

export class WebRtcCallController {
  private pc: RTCPeerConnection | null = null;
  private localStream: MediaStream | null = null;
  private remoteStream: MediaStream | null = null;
  private unsubCall: (() => void) | null = null;
  private unsubCandidates: (() => void) | null = null;
  private ringTimeoutId: number | null = null;

  async startOutgoingCall(params: {
    conversation: MessagingConversation;
    callerName: string;
    calleeUid: string;
    calleeName: string;
    callType: CallType;
    onSessionChange: (session: CallSignalingSession | null) => void;
    onStreamsChange: (streams: ActiveCallMediaStreams) => void;
    onConnectionHealth?: (health: WebRtcConnectionHealth) => void;
    onError: (msg: string) => void;
  }): Promise<CallSignalingSession | null> {
    const svc = getWebFirebaseServices();
    const me = svc?.auth.currentUser;
    if (!svc || !me) {
      params.onError('Authentication required for calls.');
      return null;
    }

    this.cleanupMediaAndWatchers();

    const callId = `call_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`;
    const callRef = doc(svc.db, 'conversations', params.conversation.id, 'calls', callId);

    try {
      const idToken = await me.getIdToken().catch(() => '');
      const iceServers = await fetchIceServers(idToken);

      this.localStream = await navigator.mediaDevices.getUserMedia({
        audio: true,
        video: params.callType === 'VIDEO',
      });
      this.remoteStream = new MediaStream();
      params.onStreamsChange({
        localStream: this.localStream,
        remoteStream: this.remoteStream,
      });
      params.onConnectionHealth?.('connecting');

      const pc = new RTCPeerConnection({ iceServers });
      this.pc = pc;

      this.localStream.getTracks().forEach((track) => {
        if (this.localStream) pc.addTrack(track, this.localStream);
      });

      pc.ontrack = (event) => {
        event.streams[0]?.getTracks().forEach((track) => {
          this.remoteStream?.addTrack(track);
        });
        params.onStreamsChange({
          localStream: this.localStream,
          remoteStream: this.remoteStream,
        });
      };

      pc.oniceconnectionstatechange = () => {
        const s = pc.iceConnectionState;
        if (s === 'connected' || s === 'completed') params.onConnectionHealth?.('connected');
        else if (s === 'disconnected') params.onConnectionHealth?.('reconnecting');
        else if (s === 'failed') params.onConnectionHealth?.('failed');
      };

      const offerCandidatesCol = collection(callRef, 'offerCandidates');
      pc.onicecandidate = (event) => {
        if (event.candidate) {
          void addDoc(offerCandidatesCol, {
            senderUid: me.uid,
            sdpMid: event.candidate.sdpMid || '0',
            sdpMLineIndex: event.candidate.sdpMLineIndex ?? 0,
            candidate: event.candidate.candidate,
            createdAt: serverTimestamp(),
          }).catch(() => {});
        }
      };

      const offer = await pc.createOffer();
      await pc.setLocalDescription(offer);

      const startedAtMillis = Date.now();
      const session: CallSignalingSession = {
        id: callId,
        conversationId: params.conversation.id,
        callerUid: me.uid,
        callerName: params.callerName,
        calleeUid: params.calleeUid,
        calleeName: params.calleeName,
        callType: params.callType,
        status: 'RINGING',
        offerSdp: offer.sdp || '',
        startedAtMillis,
      };

      await setDoc(callRef, {
        ...session,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
      params.onSessionChange(session);

      // Dispatch incoming call push notification
      if (idToken) {
        void fetch(resolveApiUrl('/api/messages/notify'), {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            Authorization: `Bearer ${idToken}`,
            'X-Firebase-Id-Token': idToken,
          },
          body: JSON.stringify({
            conversationId: params.conversation.id,
            recipientUids: [params.calleeUid],
            senderName: params.callerName,
            messageType: 'CALL_LOG',
            callType: params.callType,
            callId,
          }),
        }).catch(() => {});
      }

      // 45-second no-answer -> MISSED call auto-timeout
      this.ringTimeoutId = window.setTimeout(() => {
        void this.endCall(params.conversation, session, 'MISSED', params.callerName).then(() => {
          params.onStreamsChange({ localStream: null, remoteStream: null });
          params.onSessionChange(null);
        });
      }, RING_TIMEOUT_MS);

      this.unsubCall = onSnapshot(callRef, async (snap) => {
        const data = snap.data();
        if (!data) return;
        const updated: CallSignalingSession = {
          id: snap.id,
          conversationId: String(data.conversationId || params.conversation.id),
          callerUid: String(data.callerUid || me.uid),
          callerName: String(data.callerName || params.callerName),
          calleeUid: String(data.calleeUid || params.calleeUid),
          calleeName: String(data.calleeName || params.calleeName),
          callType: (data.callType || params.callType) as CallType,
          status: data.status,
          offerSdp: data.offerSdp,
          answerSdp: data.answerSdp,
          startedAtMillis: Number(data.startedAtMillis || startedAtMillis),
          endedAtMillis: data.endedAtMillis ? Number(data.endedAtMillis) : undefined,
        };
        if (updated.status !== 'RINGING' && this.ringTimeoutId !== null) {
          window.clearTimeout(this.ringTimeoutId);
          this.ringTimeoutId = null;
        }
        params.onSessionChange(updated);

        if (data.answerSdp && pc.currentRemoteDescription == null) {
          await pc.setRemoteDescription(
            new RTCSessionDescription({ type: 'answer', sdp: String(data.answerSdp) })
          );
        }
        if (['DECLINED', 'ENDED', 'MISSED'].includes(data.status)) {
          this.cleanupMediaAndWatchers();
          params.onStreamsChange({ localStream: null, remoteStream: null });
          params.onSessionChange(null);
        }
      });

      this.unsubCandidates = onSnapshot(collection(callRef, 'answerCandidates'), (snap) => {
        snap.docChanges().forEach((change) => {
          if (change.type === 'added') {
            const c = change.doc.data();
            if (c.candidate) {
              void pc
                .addIceCandidate(
                  new RTCIceCandidate({
                    sdpMid: String(c.sdpMid || '0'),
                    sdpMLineIndex: Number(c.sdpMLineIndex ?? 0),
                    candidate: String(c.candidate),
                  })
                )
                .catch(() => {});
            }
          }
        });
      });

      return session;
    } catch (err) {
      this.cleanupMediaAndWatchers();
      params.onStreamsChange({ localStream: null, remoteStream: null });
      params.onError(err instanceof Error ? err.message : 'Unable to start call.');
      return null;
    }
  }

  async acceptIncomingCall(params: {
    call: CallSignalingSession;
    onSessionChange: (session: CallSignalingSession | null) => void;
    onStreamsChange: (streams: ActiveCallMediaStreams) => void;
    onConnectionHealth?: (health: WebRtcConnectionHealth) => void;
    onError: (msg: string) => void;
  }): Promise<void> {
    const svc = getWebFirebaseServices();
    const me = svc?.auth.currentUser;
    if (!svc || !me) return;

    this.cleanupMediaAndWatchers();
    const callRef = doc(svc.db, 'conversations', params.call.conversationId, 'calls', params.call.id);

    try {
      const idToken = await me.getIdToken().catch(() => '');
      const iceServers = await fetchIceServers(idToken);

      this.localStream = await navigator.mediaDevices.getUserMedia({
        audio: true,
        video: params.call.callType === 'VIDEO',
      });
      this.remoteStream = new MediaStream();
      params.onStreamsChange({
        localStream: this.localStream,
        remoteStream: this.remoteStream,
      });
      params.onConnectionHealth?.('connecting');

      const pc = new RTCPeerConnection({ iceServers });
      this.pc = pc;

      this.localStream.getTracks().forEach((track) => {
        if (this.localStream) pc.addTrack(track, this.localStream);
      });

      pc.ontrack = (event) => {
        event.streams[0]?.getTracks().forEach((track) => {
          this.remoteStream?.addTrack(track);
        });
        params.onStreamsChange({
          localStream: this.localStream,
          remoteStream: this.remoteStream,
        });
      };

      pc.oniceconnectionstatechange = () => {
        const s = pc.iceConnectionState;
        if (s === 'connected' || s === 'completed') params.onConnectionHealth?.('connected');
        else if (s === 'disconnected') params.onConnectionHealth?.('reconnecting');
        else if (s === 'failed') params.onConnectionHealth?.('failed');
      };

      const answerCandidatesCol = collection(callRef, 'answerCandidates');
      pc.onicecandidate = (event) => {
        if (event.candidate) {
          void addDoc(answerCandidatesCol, {
            senderUid: me.uid,
            sdpMid: event.candidate.sdpMid || '0',
            sdpMLineIndex: event.candidate.sdpMLineIndex ?? 0,
            candidate: event.candidate.candidate,
            createdAt: serverTimestamp(),
          }).catch(() => {});
        }
      };

      if (params.call.offerSdp) {
        await pc.setRemoteDescription(
          new RTCSessionDescription({ type: 'offer', sdp: params.call.offerSdp })
        );
      }
      const answer = await pc.createAnswer();
      await pc.setLocalDescription(answer);

      await updateDoc(callRef, {
        status: 'ACCEPTED',
        answerSdp: answer.sdp || '',
        updatedAt: serverTimestamp(),
      });

      this.unsubCandidates = onSnapshot(collection(callRef, 'offerCandidates'), (snap) => {
        snap.docChanges().forEach((change) => {
          if (change.type === 'added') {
            const c = change.doc.data();
            if (c.candidate) {
              void pc
                .addIceCandidate(
                  new RTCIceCandidate({
                    sdpMid: String(c.sdpMid || '0'),
                    sdpMLineIndex: Number(c.sdpMLineIndex ?? 0),
                    candidate: String(c.candidate),
                  })
                )
                .catch(() => {});
            }
          }
        });
      });

      this.unsubCall = onSnapshot(callRef, (snap) => {
        const data = snap.data();
        if (!data) return;
        if (['DECLINED', 'ENDED', 'MISSED'].includes(data.status)) {
          this.cleanupMediaAndWatchers();
          params.onStreamsChange({ localStream: null, remoteStream: null });
          params.onSessionChange(null);
        } else {
          params.onSessionChange({
            ...params.call,
            status: data.status,
            answerSdp: data.answerSdp,
          });
        }
      });
    } catch (err) {
      this.cleanupMediaAndWatchers();
      params.onStreamsChange({ localStream: null, remoteStream: null });
      params.onError(err instanceof Error ? err.message : 'Unable to answer call.');
    }
  }

  async endCall(
    conversation: MessagingConversation,
    call: CallSignalingSession,
    status: 'ENDED' | 'DECLINED' | 'MISSED',
    actorName: string
  ): Promise<void> {
    const svc = getWebFirebaseServices();
    this.cleanupMediaAndWatchers();
    if (!svc?.auth.currentUser) return;
    await updateDoc(doc(svc.db, 'conversations', conversation.id, 'calls', call.id), {
      status,
      endedAtMillis: Date.now(),
      updatedAt: serverTimestamp(),
    }).catch(() => {});

    const durationSec =
      status === 'ENDED'
        ? Math.max(0, Math.round((Date.now() - call.startedAtMillis) / 1000))
        : 0;
    const label =
      status === 'DECLINED'
        ? `${call.callType === 'VIDEO' ? 'Video' : 'Voice'} call declined`
        : status === 'MISSED'
          ? `Missed ${call.callType === 'VIDEO' ? 'video' : 'voice'} call`
          : `${call.callType === 'VIDEO' ? 'Video' : 'Voice'} call`;

    await sendChatMessage({
      conversation,
      senderName: actorName,
      type: 'CALL_LOG',
      text: label,
      callMeta: {
        callId: call.id,
        callType: call.callType,
        callStatus: status,
        callDurationSec: durationSec,
      },
    }).catch(() => {});
  }

  toggleMuteAudio(muted: boolean): void {
    this.localStream?.getAudioTracks().forEach((t) => {
      t.enabled = !muted;
    });
  }

  toggleVideo(enabled: boolean): void {
    this.localStream?.getVideoTracks().forEach((t) => {
      t.enabled = enabled;
    });
  }

  cleanupMediaAndWatchers(): void {
    if (this.ringTimeoutId !== null) {
      window.clearTimeout(this.ringTimeoutId);
      this.ringTimeoutId = null;
    }
    this.unsubCall?.();
    this.unsubCall = null;
    this.unsubCandidates?.();
    this.unsubCandidates = null;
    this.localStream?.getTracks().forEach((t) => t.stop());
    this.localStream = null;
    this.remoteStream = null;
    try {
      this.pc?.close();
    } catch {
      // ignore close errors
    }
    this.pc = null;
  }
}

export function subscribeIncomingCallsForConversations(
  conversations: MessagingConversation[],
  myUid: string,
  onIncoming: (call: CallSignalingSession | null) => void
): () => void {
  const svc = getWebFirebaseServices();
  if (!svc || !myUid || conversations.length === 0) {
    onIncoming(null);
    return () => {};
  }
  const activeByConv = new Map<string, CallSignalingSession>();
  const unsubs = conversations.slice(0, 15).map((conv) =>
    onSnapshot(collection(svc.db, 'conversations', conv.id, 'calls'), (snap) => {
      let found: CallSignalingSession | null = null;
      for (const d of snap.docs) {
        const data = d.data();
        if (
          data.calleeUid === myUid &&
          data.status === 'RINGING' &&
          Date.now() - Number(data.startedAtMillis || 0) < 90_000
        ) {
          found = {
            id: d.id,
            conversationId: conv.id,
            callerUid: String(data.callerUid || ''),
            callerName: String(data.callerName || 'AM AI User'),
            calleeUid: myUid,
            calleeName: String(data.calleeName || ''),
            callType: (data.callType || 'AUDIO') as CallType,
            status: 'RINGING',
            offerSdp: data.offerSdp,
            startedAtMillis: Number(data.startedAtMillis || Date.now()),
          };
          break;
        }
      }
      if (found) activeByConv.set(conv.id, found);
      else activeByConv.delete(conv.id);
      const first = Array.from(activeByConv.values())[0] || null;
      onIncoming(first);
    })
  );
  return () => {
    unsubs.forEach((u) => u());
  };
}
