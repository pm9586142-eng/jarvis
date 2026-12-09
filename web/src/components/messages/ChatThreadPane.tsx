import React, { useEffect, useMemo, useRef, useState } from 'react';
import { AnimatePresence, motion, useReducedMotion } from 'framer-motion';
import {
  ArrowLeft,
  Ban,
  Camera,
  Download,
  Edit3,
  FileText,
  Flag,
  Forward,
  Mic,
  MoreVertical,
  Paperclip,
  Pause,
  Phone,
  Play,
  Reply,
  Send,
  Smile,
  Square,
  Trash2,
  Users,
  Video,
  X,
} from 'lucide-react';
import {
  blockAmAiUser,
  deleteChatMessage,
  editChatMessage,
  reportAbuse,
  sendChatMessage,
  setTypingStatus,
  toggleMessageReaction,
  unblockAmAiUser,
  uploadAndSendMediaMessage,
} from '../../services/messagingService';
import {
  formatLastSeenLabel,
  isProfileEffectivelyOnline,
} from '../../services/phoneUtils.js';
import {
  CallType,
  MessagingChatMessage,
  MessagingConversation,
  MessagingMessageType,
  MessagingPublicProfile,
  TypingState,
} from '../../types/messages';

const QUICK_EMOJIS = ['😊', '👍', '❤️', '😂', '😮', '🔥', '🙏', '🎉', '👏', '✨'];

interface ChatThreadPaneProps {
  conversation: MessagingConversation;
  conversations: MessagingConversation[];
  messages: MessagingChatMessage[];
  myUid: string;
  myDisplayName: string;
  peerProfile: MessagingPublicProfile | null;
  typingStates: TypingState[];
  isBlockedPeer: boolean;
  onBackMobile: () => void;
  onOpenGroupManage: () => void;
  onStartCall: (callType: CallType, calleeUid: string, calleeName: string) => void;
}

type DeliveryStage = 'sent' | 'delivered' | 'read';

const MorphingStatusTicks: React.FC<{
  stage: DeliveryStage;
  reducedMotion: boolean;
}> = ({ stage, reducedMotion }) => {
  const label = stage === 'read' ? 'Read' : stage === 'delivered' ? 'Delivered' : 'Sent';
  const isDouble = stage === 'delivered' || stage === 'read';
  const strokeColor =
    stage === 'read' ? '#00E5FF' : stage === 'delivered' ? '#E2E8F0' : '#94A3B8';

  return (
    <motion.span
      className="inline-flex items-center justify-center shrink-0"
      aria-label={label}
      data-status={stage}
      animate={{ scale: stage === 'read' ? 1.06 : 1 }}
      transition={
        reducedMotion
          ? { duration: 0 }
          : { type: 'spring', stiffness: 460, damping: 24 }
      }
    >
      <svg
        viewBox="0 0 18 14"
        className="w-4 h-3.5 overflow-visible"
        style={{
          filter:
            stage === 'read' ? 'drop-shadow(0 0 6px rgba(0, 229, 255, 0.55))' : undefined,
        }}
      >
        <motion.path
          d="M2.2 7.5 L5.3 10.6 L11.4 3.5"
          fill="none"
          strokeWidth={1.85}
          strokeLinecap="round"
          strokeLinejoin="round"
          initial={false}
          animate={{
            x: isDouble ? -1.1 : 1.5,
            stroke: strokeColor,
          }}
          transition={
            reducedMotion
              ? { duration: 0 }
              : {
                  x: { type: 'spring', stiffness: 420, damping: 28 },
                  stroke: { duration: 0.22 },
                }
          }
        />
        <motion.path
          d="M7.2 8.1 L9.7 10.6 L15.8 3.5"
          fill="none"
          strokeWidth={1.85}
          strokeLinecap="round"
          strokeLinejoin="round"
          initial={false}
          animate={{
            pathLength: isDouble ? 1 : 0,
            opacity: isDouble ? 1 : 0,
            x: isDouble ? 0 : -2,
            stroke: strokeColor,
          }}
          transition={
            reducedMotion
              ? { duration: 0 }
              : {
                  pathLength: { type: 'spring', stiffness: 360, damping: 26 },
                  opacity: { duration: 0.16 },
                  x: { type: 'spring', stiffness: 380, damping: 26 },
                  stroke: { duration: 0.22 },
                }
          }
        />
      </svg>
    </motion.span>
  );
};

const VoiceNoteBubblePlayer: React.FC<{
  url: string;
  durationMs?: number;
}> = ({ url, durationMs }) => {
  const audioRef = useRef<HTMLAudioElement | null>(null);
  const [playing, setPlaying] = useState(false);
  const [progress, setProgress] = useState(0);
  const [durationSec, setDurationSec] = useState(
    durationMs ? Math.max(1, Math.round(durationMs / 1000)) : 0
  );

  const toggle = () => {
    const audio = audioRef.current;
    if (!audio) return;
    if (audio.paused) {
      void audio.play();
      setPlaying(true);
    } else {
      audio.pause();
      setPlaying(false);
    }
  };

  const bars = [35, 65, 90, 50, 80, 45, 95, 70, 40, 85, 60, 75, 50, 88, 62, 40];

  return (
    <div className="flex items-center gap-2.5 min-w-[200px] py-1">
      <audio
        ref={audioRef}
        src={url}
        preload="metadata"
        onLoadedMetadata={(e) => {
          const d = e.currentTarget.duration;
          if (Number.isFinite(d) && d > 0) setDurationSec(Math.round(d));
        }}
        onTimeUpdate={(e) => {
          const el = e.currentTarget;
          if (el.duration > 0) setProgress((el.currentTime / el.duration) * 100);
        }}
        onEnded={() => {
          setPlaying(false);
          setProgress(0);
        }}
        className="hidden"
      />
      <button
        type="button"
        onClick={toggle}
        aria-label={playing ? 'Pause voice message' : 'Play voice message'}
        className="w-9 h-9 rounded-full bg-gradient-to-br from-[#00E5FF] to-[#7C3AED] text-white flex items-center justify-center shrink-0 shadow-[0_0_12px_rgba(0,229,255,0.4)] cursor-pointer"
      >
        {playing ? <Pause className="w-4 h-4" /> : <Play className="w-4 h-4 ml-0.5" />}
      </button>
      <div className="flex-1 flex flex-col gap-1">
        <div className="flex items-center gap-0.5 h-6">
          {bars.map((h, i) => {
            const filled = (i / bars.length) * 100 <= progress;
            return (
              <span
                key={i}
                style={{ height: `${h}%` }}
                className={`w-1 rounded-full transition-colors ${
                  filled ? 'bg-[#00E5FF]' : 'bg-white/30'
                }`}
              />
            );
          })}
        </div>
        <span className="font-mono-hud text-[10px] text-cyan-100/80">
          {`0:${String(durationSec).padStart(2, '0')}`}
        </span>
      </div>
    </div>
  );
};

export const ChatThreadPane: React.FC<ChatThreadPaneProps> = ({
  conversation,
  conversations,
  messages,
  myUid,
  myDisplayName,
  peerProfile,
  typingStates,
  isBlockedPeer,
  onBackMobile,
  onOpenGroupManage,
  onStartCall,
}) => {
  const shouldReduceMotion = Boolean(useReducedMotion());
  const [draft, setDraft] = useState('');
  const [replyingTo, setReplyingTo] = useState<MessagingChatMessage | null>(null);
  const [editingMsg, setEditingMsg] = useState<MessagingChatMessage | null>(null);
  const [forwardMsg, setForwardMsg] = useState<MessagingChatMessage | null>(null);
  const [showEmojiPicker, setShowEmojiPicker] = useState(false);
  const [showHeaderMenu, setShowHeaderMenu] = useState(false);
  const [activeMsgMenuId, setActiveMsgMenuId] = useState<string | null>(null);
  const [lightboxUrl, setLightboxUrl] = useState<string | null>(null);
  const [uploadProgress, setUploadProgress] = useState<number | null>(null);
  const [errorBanner, setErrorBanner] = useState<string | null>(null);

  // Voice recording state
  const [isRecordingVoice, setIsRecordingVoice] = useState(false);
  const [recordSeconds, setRecordSeconds] = useState(0);
  const mediaRecorderRef = useRef<MediaRecorder | null>(null);
  const recordedChunksRef = useRef<BlobPart[]>([]);
  const recordStartTimeRef = useRef<number>(0);

  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const cameraInputRef = useRef<HTMLInputElement | null>(null);
  const messagesEndRef = useRef<HTMLDivElement | null>(null);
  const typingTimeoutRef = useRef<number | null>(null);

  const peerUid = useMemo(
    () =>
      conversation.type === 'DIRECT'
        ? conversation.participantUids.find((u) => u !== myUid) || ''
        : '',
    [conversation, myUid]
  );

  const headerTitle =
    conversation.type === 'GROUP'
      ? conversation.title || 'AM AI Group'
      : peerProfile?.displayName ||
        conversation.participantProfiles[peerUid]?.displayName ||
        'AM AI Contact';

  const headerAvatar =
    conversation.type === 'GROUP'
      ? conversation.photoUrl
      : peerProfile?.avatarUrl || conversation.participantProfiles[peerUid]?.avatarUrl || '';

  const isOnline =
    conversation.type === 'DIRECT' && isProfileEffectivelyOnline(peerProfile);

  const subtitleText = useMemo(() => {
    if (typingStates.length > 0) {
      return `${typingStates[0].displayName} is typing...`;
    }
    if (conversation.type === 'GROUP') {
      return `${conversation.participantUids.length} members`;
    }
    return formatLastSeenLabel(peerProfile);
  }, [typingStates, conversation, peerProfile]);

  const visibleMessages = useMemo(
    () => messages.filter((m) => !m.deletedForUids.includes(myUid)),
    [messages, myUid]
  );

  useEffect(() => {
    messagesEndRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [visibleMessages.length, conversation.id]);

  useEffect(() => {
    if (!isRecordingVoice) {
      setRecordSeconds(0);
      return;
    }
    const timer = window.setInterval(() => {
      setRecordSeconds((s) => s + 1);
    }, 1000);
    return () => window.clearInterval(timer);
  }, [isRecordingVoice]);

  const notifyTyping = (value: string) => {
    if (typingTimeoutRef.current !== null) {
      window.clearTimeout(typingTimeoutRef.current);
    }
    if (value.trim().length > 0) {
      void setTypingStatus(conversation.id, myDisplayName, true);
      typingTimeoutRef.current = window.setTimeout(() => {
        void setTypingStatus(conversation.id, myDisplayName, false);
      }, 3500);
    } else {
      void setTypingStatus(conversation.id, myDisplayName, false);
    }
  };

  const handleSendText = async (e?: React.FormEvent) => {
    e?.preventDefault();
    const clean = draft.trim();
    if (!clean) return;
    setErrorBanner(null);

    if (editingMsg) {
      const targetId = editingMsg.id;
      setEditingMsg(null);
      setDraft('');
      await editChatMessage(conversation.id, targetId, clean);
      return;
    }

    const replyTarget = replyingTo;
    setDraft('');
    setReplyingTo(null);
    setShowEmojiPicker(false);
    void setTypingStatus(conversation.id, myDisplayName, false);

    try {
      await sendChatMessage({
        conversation,
        senderName: myDisplayName,
        type: 'TEXT',
        text: clean,
        replyTo: replyTarget,
      });
    } catch (err) {
      setErrorBanner(err instanceof Error ? err.message : 'Failed to send message.');
    }
  };

  const handleFileChosen = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    setErrorBanner(null);

    let msgType: MessagingMessageType = 'DOCUMENT';
    if (file.type.startsWith('image/')) msgType = 'IMAGE';
    else if (file.type.startsWith('video/')) msgType = 'VIDEO';
    else if (file.type.startsWith('audio/')) msgType = 'AUDIO';

    try {
      setUploadProgress(5);
      await uploadAndSendMediaMessage({
        conversation,
        senderName: myDisplayName,
        file,
        fileName: file.name,
        mimeType: file.type || 'application/octet-stream',
        type: msgType,
        caption: draft.trim(),
        replyTo: replyingTo,
        onProgress: (pct) => setUploadProgress(pct),
      });
      setDraft('');
      setReplyingTo(null);
    } catch (err) {
      setErrorBanner(err instanceof Error ? err.message : 'Failed to upload attachment.');
    } finally {
      setUploadProgress(null);
    }
  };

  const startVoiceRecording = async () => {
    setErrorBanner(null);
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      const mimeType = MediaRecorder.isTypeSupported('audio/webm;codecs=opus')
        ? 'audio/webm;codecs=opus'
        : MediaRecorder.isTypeSupported('audio/mp4')
          ? 'audio/mp4'
          : 'audio/webm';
      const recorder = new MediaRecorder(stream, { mimeType });
      recordedChunksRef.current = [];
      recordStartTimeRef.current = Date.now();

      recorder.ondataavailable = (ev) => {
        if (ev.data.size > 0) recordedChunksRef.current.push(ev.data);
      };

      recorder.onstop = async () => {
        stream.getTracks().forEach((t) => t.stop());
        const chunks = recordedChunksRef.current;
        if (chunks.length === 0) return;
        const blob = new Blob(chunks, { type: mimeType });
        const durationMs = Math.max(500, Date.now() - recordStartTimeRef.current);
        try {
          setUploadProgress(10);
          await uploadAndSendMediaMessage({
            conversation,
            senderName: myDisplayName,
            file: blob,
            fileName: `voice_${Date.now()}.${mimeType.includes('mp4') ? 'm4a' : 'webm'}`,
            mimeType,
            type: 'VOICE',
            durationMs,
            replyTo: replyingTo,
            onProgress: (pct) => setUploadProgress(pct),
          });
          setReplyingTo(null);
        } catch (err) {
          setErrorBanner(err instanceof Error ? err.message : 'Failed to send voice note.');
        } finally {
          setUploadProgress(null);
        }
      };

      mediaRecorderRef.current = recorder;
      recorder.start();
      setIsRecordingVoice(true);
    } catch {
      setErrorBanner('Microphone permission is required to record a voice message.');
    }
  };

  const stopVoiceRecording = (cancel = false) => {
    const rec = mediaRecorderRef.current;
    if (!rec) return;
    if (cancel) {
      recordedChunksRef.current = [];
      rec.onstop = () => {};
      rec.stream.getTracks().forEach((t) => t.stop());
    }
    if (rec.state !== 'inactive') rec.stop();
    mediaRecorderRef.current = null;
    setIsRecordingVoice(false);
  };

  const renderTicks = (msg: MessagingChatMessage) => {
    if (msg.senderUid !== myUid || msg.deletedForEveryone) return null;
    const readByOther = msg.readByUids.some((u) => u !== myUid);
    const deliveredToOther = msg.deliveredToUids.some((u) => u !== myUid);
    const stage: DeliveryStage = readByOther
      ? 'read'
      : deliveredToOther || !msg.pendingLocal
        ? 'delivered'
        : 'sent';
    return <MorphingStatusTicks stage={stage} reducedMotion={shouldReduceMotion} />;
  };

  return (
    <div
      data-testid="chat-thread-pane"
      className="h-full flex flex-col bg-[#02050B]/90 relative overflow-hidden"
    >
      {/* Peer / Group Top Header */}
      <div className="px-3 sm:px-4 py-3 border-b border-cyan-500/20 bg-[#040B17]/95 flex items-center justify-between gap-3 z-10">
        <div className="flex items-center gap-2.5 min-w-0">
          <button
            type="button"
            onClick={onBackMobile}
            aria-label="Back to conversations"
            className="md:hidden p-2 rounded-xl bg-[#071326] border border-cyan-500/30 text-cyan-200 cursor-pointer"
          >
            <ArrowLeft className="w-4 h-4" />
          </button>

          <div className="relative shrink-0">
            {headerAvatar ? (
              <img
                src={headerAvatar}
                alt={headerTitle}
                className="w-10 h-10 rounded-full object-cover border border-cyan-400/50"
              />
            ) : (
              <div className="w-10 h-10 rounded-full bg-gradient-to-br from-[#00E5FF]/35 to-[#7C3AED]/45 border border-cyan-400/50 flex items-center justify-center font-display text-xs font-bold text-white">
                {conversation.type === 'GROUP' ? (
                  <Users className="w-4 h-4" />
                ) : (
                  headerTitle.slice(0, 2).toUpperCase()
                )}
              </div>
            )}
            {isOnline && (
              <span className="absolute bottom-0 right-0 w-2.5 h-2.5 rounded-full bg-emerald-400 border-2 border-[#040B17]" />
            )}
          </div>

          <div className="min-w-0">
            <h3 className="text-sm font-bold text-white truncate">{headerTitle}</h3>
            <p
              className={`font-mono-hud text-[10px] truncate ${
                typingStates.length > 0
                  ? 'text-[#00E5FF] font-bold'
                  : isOnline
                    ? 'text-emerald-300'
                    : 'text-slate-400'
              }`}
            >
              {subtitleText}
            </p>
          </div>
        </div>

        {/* Header Actions: Voice Call, Video Call, Group / Menu */}
        <div className="flex items-center gap-1.5 relative">
          {conversation.type === 'DIRECT' && peerUid && !isBlockedPeer && (
            <>
              <button
                type="button"
                data-testid="start-voice-call-btn"
                onClick={() => onStartCall('AUDIO', peerUid, headerTitle)}
                title="Voice Call"
                aria-label="Start voice call"
                className="w-9 h-9 rounded-xl bg-[#071326] border border-cyan-500/30 hover:border-[#00E5FF] text-[#00E5FF] flex items-center justify-center cursor-pointer"
              >
                <Phone className="w-4 h-4" />
              </button>
              <button
                type="button"
                data-testid="start-video-call-btn"
                onClick={() => onStartCall('VIDEO', peerUid, headerTitle)}
                title="Video Call"
                aria-label="Start video call"
                className="w-9 h-9 rounded-xl bg-[#071326] border border-cyan-500/30 hover:border-[#00E5FF] text-[#00E5FF] flex items-center justify-center cursor-pointer"
              >
                <Video className="w-4 h-4" />
              </button>
            </>
          )}

          {conversation.type === 'GROUP' && (
            <button
              type="button"
              data-testid="manage-group-btn"
              onClick={onOpenGroupManage}
              title="Group Info & Members"
              aria-label="Group Info and Members"
              className="w-9 h-9 rounded-xl bg-[#071326] border border-purple-500/35 hover:border-purple-400 text-purple-200 flex items-center justify-center cursor-pointer"
            >
              <Users className="w-4 h-4" />
            </button>
          )}

          <button
            type="button"
            onClick={() => setShowHeaderMenu((v) => !v)}
            aria-label="Conversation options"
            className="w-9 h-9 rounded-xl bg-[#071326] border border-slate-700 hover:border-cyan-400 text-slate-300 flex items-center justify-center cursor-pointer"
          >
            <MoreVertical className="w-4 h-4" />
          </button>

          {showHeaderMenu && (
            <div className="absolute right-0 top-11 w-52 rounded-xl bg-[#071022] border border-cyan-400/45 shadow-2xl p-1.5 z-40 space-y-1">
              {conversation.type === 'DIRECT' && peerUid && (
                <button
                  type="button"
                  onClick={async () => {
                    setShowHeaderMenu(false);
                    if (isBlockedPeer) {
                      await unblockAmAiUser(peerUid);
                    } else {
                      await blockAmAiUser(peerUid, headerTitle);
                    }
                  }}
                  className="w-full px-3 py-2 rounded-lg text-left text-xs text-slate-200 hover:bg-cyan-500/10 flex items-center gap-2 cursor-pointer"
                >
                  <Ban className="w-3.5 h-3.5 text-amber-300" />
                  <span>{isBlockedPeer ? 'Unblock Contact' : 'Block Contact'}</span>
                </button>
              )}
              <button
                type="button"
                onClick={async () => {
                  setShowHeaderMenu(false);
                  const reported = peerUid || conversation.createdByUid;
                  if (reported) {
                    await reportAbuse({
                      reportedUid: reported,
                      conversationId: conversation.id,
                      reason: 'Reported from conversation menu',
                    });
                    setErrorBanner('Report submitted for review.');
                  }
                }}
                className="w-full px-3 py-2 rounded-lg text-left text-xs text-rose-200 hover:bg-rose-500/10 flex items-center gap-2 cursor-pointer"
              >
                <Flag className="w-3.5 h-3.5" />
                <span>Report User / Spam</span>
              </button>
            </div>
          )}
        </div>
      </div>

      {errorBanner && (
        <div className="px-4 py-2 bg-amber-500/15 border-b border-amber-400/40 text-xs text-amber-200 flex items-center justify-between">
          <span>{errorBanner}</span>
          <button
            type="button"
            onClick={() => setErrorBanner(null)}
            className="text-amber-100 cursor-pointer"
          >
            <X className="w-3.5 h-3.5" />
          </button>
        </div>
      )}

      {/* Messages Feed */}
      <div className="flex-1 overflow-y-auto px-3 sm:px-5 py-4 space-y-3 bg-[radial-gradient(circle_at_top,_rgba(47,139,255,0.08),transparent_55%)]">
        {visibleMessages.length === 0 ? (
          <div className="text-center py-12 text-xs text-slate-400">
            No messages in this conversation yet. Send a message or voice note below.
          </div>
        ) : (
          <AnimatePresence initial={true}>
            {visibleMessages.map((msg) => {
              if (msg.type === 'SYSTEM' || msg.type === 'CALL_LOG') {
                return (
                  <motion.div
                    key={msg.id}
                    layout="position"
                    initial={shouldReduceMotion ? false : { opacity: 0, scale: 0.94, y: 8 }}
                    animate={{ opacity: 1, scale: 1, y: 0 }}
                    transition={
                      shouldReduceMotion
                        ? { duration: 0 }
                        : {
                            type: 'spring',
                            stiffness: 400,
                            damping: 30,
                            opacity: { duration: 0.16, ease: 'easeOut' },
                          }
                    }
                    className="flex justify-center"
                  >
                    <span className="px-3 py-1 rounded-full bg-[#071326] border border-cyan-500/25 font-mono-hud text-[10px] text-cyan-200">
                      {msg.text}
                    </span>
                  </motion.div>
                );
              }

              const isMine = msg.senderUid === myUid;
              const timeLabel = new Date(msg.clientCreatedAtMillis).toLocaleTimeString([], {
                hour: '2-digit',
                minute: '2-digit',
              });
              const reactionEntries = Object.entries(msg.reactions || {});

              return (
                <motion.div
                  key={msg.id}
                  layout="position"
                  data-testid={`message-bubble-${msg.id}`}
                  data-bubble-direction={isMine ? 'outgoing' : 'incoming'}
                  initial={
                    shouldReduceMotion
                      ? false
                      : isMine
                        ? { opacity: 0, x: 18, y: 20, scale: 0.9 }
                        : { opacity: 0, x: -20, y: 12, scale: 0.92 }
                  }
                  animate={{ opacity: 1, x: 0, y: 0, scale: 1 }}
                  transition={
                    shouldReduceMotion
                      ? { duration: 0 }
                      : isMine
                        ? {
                            type: 'spring',
                            stiffness: 480,
                            damping: 27,
                            mass: 0.72,
                            opacity: { duration: 0.16, ease: 'easeOut' },
                          }
                        : {
                            type: 'spring',
                            stiffness: 360,
                            damping: 25,
                            mass: 0.85,
                            opacity: { duration: 0.2, ease: 'easeOut' },
                          }
                  }
                  style={{ transformOrigin: isMine ? 'bottom right' : 'bottom left' }}
                  className={`flex flex-col ${isMine ? 'items-end' : 'items-start'}`}
                >
                <div className="group relative max-w-[82%] sm:max-w-[70%]">
                  <div
                    onClick={() =>
                      setActiveMsgMenuId((prev) => (prev === msg.id ? null : msg.id))
                    }
                    className={`rounded-2xl px-3.5 py-2.5 shadow-lg cursor-pointer transition-all ${
                      isMine
                        ? 'bg-gradient-to-br from-[#0284C7] via-[#2563EB] to-[#6D28D9] text-white rounded-br-sm border border-cyan-300/35 shadow-[0_4px_20px_rgba(37,99,235,0.28)]'
                        : 'bg-[#101C33]/95 text-slate-100 rounded-bl-sm border border-cyan-500/25 shadow-[0_4px_16px_rgba(0,0,0,0.4)]'
                    }`}
                  >
                    {conversation.type === 'GROUP' && !isMine && (
                      <p className="font-mono-hud text-[10px] font-bold text-[#00E5FF] mb-1">
                        {msg.senderName}
                      </p>
                    )}

                    {msg.forwardedFromUid && (
                      <p className="font-mono-hud text-[9px] italic text-cyan-200/80 mb-1 flex items-center gap-1">
                        <Forward className="w-2.5 h-2.5" /> Forwarded
                      </p>
                    )}

                    {msg.replyToPreview && (
                      <div className="mb-1.5 rounded-lg bg-black/25 border-l-2 border-[#00E5FF] px-2.5 py-1 text-[11px]">
                        <p className="font-bold text-[#00E5FF] truncate">
                          {msg.replyToSenderName || 'Reply'}
                        </p>
                        <p className="text-slate-200/85 truncate">{msg.replyToPreview}</p>
                      </div>
                    )}

                    {/* Media Attachments */}
                    {!msg.deletedForEveryone && msg.type === 'IMAGE' && msg.mediaUrl && (
                      <button
                        type="button"
                        onClick={(ev) => {
                          ev.stopPropagation();
                          setLightboxUrl(msg.mediaUrl!);
                        }}
                        className="block mb-1.5 rounded-xl overflow-hidden border border-white/15 cursor-pointer"
                      >
                        <img
                          src={msg.mediaUrl}
                          alt={msg.mediaFileName || 'Shared image'}
                          className="max-h-64 w-auto object-cover"
                        />
                      </button>
                    )}

                    {!msg.deletedForEveryone && msg.type === 'VIDEO' && msg.mediaUrl && (
                      <video
                        src={msg.mediaUrl}
                        controls
                        className="mb-1.5 rounded-xl max-h-64 w-full bg-black border border-white/15"
                      />
                    )}

                    {!msg.deletedForEveryone &&
                      (msg.type === 'VOICE' || msg.type === 'AUDIO') &&
                      msg.mediaUrl && (
                        <VoiceNoteBubblePlayer
                          url={msg.mediaUrl}
                          durationMs={msg.mediaDurationMs}
                        />
                      )}

                    {!msg.deletedForEveryone && msg.type === 'DOCUMENT' && msg.mediaUrl && (
                      <a
                        href={msg.mediaUrl}
                        target="_blank"
                        rel="noopener noreferrer"
                        onClick={(ev) => ev.stopPropagation()}
                        className="mb-1.5 flex items-center gap-2.5 p-2.5 rounded-xl bg-black/30 border border-cyan-400/35 hover:border-[#00E5FF]"
                      >
                        <FileText className="w-5 h-5 text-[#00E5FF] shrink-0" />
                        <div className="min-w-0 flex-1">
                          <p className="text-xs font-semibold truncate">
                            {msg.mediaFileName || 'Document'}
                          </p>
                          {msg.mediaSizeBytes && (
                            <p className="font-mono-hud text-[9px] text-slate-300">
                              {(msg.mediaSizeBytes / 1024).toFixed(1)} KB
                            </p>
                          )}
                        </div>
                        <Download className="w-4 h-4 text-cyan-200 shrink-0" />
                      </a>
                    )}

                    {msg.text && (
                      <p
                        className={`text-sm whitespace-pre-wrap break-words ${
                          msg.deletedForEveryone ? 'italic text-slate-300/75' : ''
                        }`}
                      >
                        {msg.text}
                      </p>
                    )}

                    <div className="flex items-center justify-end gap-1.5 mt-1">
                      {msg.editedAtMillis && !msg.deletedForEveryone && (
                        <span className="font-mono-hud text-[9px] text-white/65">edited</span>
                      )}
                      <span className="font-mono-hud text-[10px] text-white/75">
                        {timeLabel}
                      </span>
                      {renderTicks(msg)}
                    </div>
                  </div>

                  {/* Emoji Reactions Bar */}
                  {reactionEntries.length > 0 && (
                    <div className="flex flex-wrap gap-1 mt-1">
                      {reactionEntries.map(([emoji, users]) => (
                        <button
                          key={emoji}
                          type="button"
                          onClick={() =>
                            void toggleMessageReaction(conversation.id, msg, emoji)
                          }
                          className={`px-1.5 py-0.5 rounded-full text-[11px] border flex items-center gap-1 cursor-pointer ${
                            users.includes(myUid)
                              ? 'bg-[#00E5FF]/20 border-[#00E5FF]/60 text-white'
                              : 'bg-[#071326] border-slate-700 text-slate-200'
                          }`}
                        >
                          <span>{emoji}</span>
                          <span className="font-mono-hud text-[9px]">{users.length}</span>
                        </button>
                      ))}
                    </div>
                  )}

                  {/* Per-Message Action Popover */}
                  {activeMsgMenuId === msg.id && !msg.deletedForEveryone && (
                    <div
                      className={`mt-1.5 p-2 rounded-xl bg-[#071022] border border-cyan-400/45 shadow-2xl space-y-2 z-30 ${
                        isMine ? 'ml-auto' : ''
                      }`}
                    >
                      <div className="flex items-center gap-1.5">
                        {QUICK_EMOJIS.slice(0, 6).map((emoji) => (
                          <button
                            key={emoji}
                            type="button"
                            onClick={() => {
                              setActiveMsgMenuId(null);
                              void toggleMessageReaction(conversation.id, msg, emoji);
                            }}
                            className="w-7 h-7 rounded-lg hover:bg-cyan-500/15 text-sm cursor-pointer"
                          >
                            {emoji}
                          </button>
                        ))}
                      </div>
                      <div className="flex flex-wrap items-center gap-1.5 border-t border-slate-800 pt-1.5 text-[11px]">
                        <button
                          type="button"
                          onClick={() => {
                            setReplyingTo(msg);
                            setActiveMsgMenuId(null);
                          }}
                          className="px-2 py-1 rounded-lg bg-[#040B17] text-cyan-200 flex items-center gap-1 cursor-pointer"
                        >
                          <Reply className="w-3 h-3" /> Reply
                        </button>
                        <button
                          type="button"
                          onClick={() => {
                            setForwardMsg(msg);
                            setActiveMsgMenuId(null);
                          }}
                          className="px-2 py-1 rounded-lg bg-[#040B17] text-purple-200 flex items-center gap-1 cursor-pointer"
                        >
                          <Forward className="w-3 h-3" /> Forward
                        </button>
                        {isMine && msg.type === 'TEXT' && (
                          <button
                            type="button"
                            onClick={() => {
                              setEditingMsg(msg);
                              setDraft(msg.text);
                              setActiveMsgMenuId(null);
                            }}
                            className="px-2 py-1 rounded-lg bg-[#040B17] text-amber-200 flex items-center gap-1 cursor-pointer"
                          >
                            <Edit3 className="w-3 h-3" /> Edit
                          </button>
                        )}
                        <button
                          type="button"
                          onClick={() => {
                            setActiveMsgMenuId(null);
                            void deleteChatMessage(conversation.id, msg, 'me');
                          }}
                          className="px-2 py-1 rounded-lg bg-[#040B17] text-slate-300 flex items-center gap-1 cursor-pointer"
                        >
                          <Trash2 className="w-3 h-3" /> Delete for me
                        </button>
                        {isMine && (
                          <button
                            type="button"
                            onClick={() => {
                              setActiveMsgMenuId(null);
                              void deleteChatMessage(conversation.id, msg, 'everyone');
                            }}
                            className="px-2 py-1 rounded-lg bg-rose-500/15 text-rose-200 flex items-center gap-1 cursor-pointer"
                          >
                            <Trash2 className="w-3 h-3" /> Unsend
                          </button>
                        )}
                      </div>
                    </div>
                  )}
                </div>
              </motion.div>
            );
            })}
          </AnimatePresence>
        )}
        <div ref={messagesEndRef} />
      </div>

      {/* Upload Progress Strip */}
      {uploadProgress !== null && (
        <div className="px-4 py-1.5 bg-[#071326] border-t border-cyan-500/30 flex items-center gap-3">
          <span className="font-mono-hud text-[10px] text-[#00E5FF]">
            UPLOADING MEDIA ({uploadProgress}%)
          </span>
          <div className="flex-1 h-1.5 rounded-full bg-slate-800 overflow-hidden">
            <div
              className="h-full bg-gradient-to-r from-[#00E5FF] to-[#7C3AED] transition-all"
              style={{ width: `${uploadProgress}%` }}
            />
          </div>
        </div>
      )}

      {/* Reply / Edit Context Strip */}
      {(replyingTo || editingMsg) && (
        <div className="px-4 py-2 bg-[#071326] border-t border-cyan-500/30 flex items-center justify-between gap-2">
          <div className="min-w-0 border-l-2 border-[#00E5FF] pl-2.5">
            <p className="font-mono-hud text-[10px] font-bold text-[#00E5FF]">
              {editingMsg ? 'EDITING MESSAGE' : `REPLYING TO ${replyingTo?.senderName}`}
            </p>
            <p className="text-xs text-slate-300 truncate">
              {editingMsg ? editingMsg.text : replyingTo?.text || `[${replyingTo?.type}]`}
            </p>
          </div>
          <button
            type="button"
            onClick={() => {
              setReplyingTo(null);
              setEditingMsg(null);
              if (editingMsg) setDraft('');
            }}
            className="text-slate-400 hover:text-white cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>
      )}

      {/* Blocked Notice OR Message Composer */}
      {isBlockedPeer ? (
        <div className="p-3 bg-[#040B17] border-t border-rose-500/35 flex items-center justify-between gap-3">
          <p className="text-xs text-rose-200">
            You blocked this contact. Unblock to resume sending messages.
          </p>
          <button
            type="button"
            onClick={() => peerUid && void unblockAmAiUser(peerUid)}
            className="px-3 py-1.5 rounded-xl bg-cyan-500/20 border border-cyan-400/45 text-xs font-mono-hud text-cyan-200 cursor-pointer"
          >
            Unblock
          </button>
        </div>
      ) : (
        <form
          onSubmit={handleSendText}
          className="relative p-2.5 sm:p-3 bg-[#040B17]/95 border-t border-cyan-500/20 flex items-center gap-2"
        >
          {showEmojiPicker && (
            <div className="absolute bottom-16 left-3 rounded-2xl bg-[#071022] border border-cyan-400/45 shadow-2xl p-2 flex flex-wrap gap-1.5 max-w-[260px] z-40">
              {QUICK_EMOJIS.map((emoji) => (
                <button
                  key={emoji}
                  type="button"
                  onClick={() => setDraft((prev) => `${prev}${emoji}`)}
                  className="w-8 h-8 rounded-lg hover:bg-cyan-500/15 text-base cursor-pointer"
                >
                  {emoji}
                </button>
              ))}
            </div>
          )}

          <input
            ref={fileInputRef}
            type="file"
            accept="image/*,video/*,audio/*,.pdf,.doc,.docx,.txt,.zip"
            onChange={handleFileChosen}
            className="hidden"
          />
          <input
            ref={cameraInputRef}
            type="file"
            accept="image/*"
            capture="environment"
            onChange={handleFileChosen}
            className="hidden"
          />

          <button
            type="button"
            onClick={() => setShowEmojiPicker((v) => !v)}
            aria-label="Emoji picker"
            className="w-10 h-10 rounded-xl bg-[#071326] border border-slate-700 hover:border-cyan-400 text-cyan-300 flex items-center justify-center shrink-0 cursor-pointer"
          >
            <Smile className="w-4 h-4" />
          </button>

          <button
            type="button"
            data-testid="attach-file-btn"
            onClick={() => fileInputRef.current?.click()}
            aria-label="Attach photo, video, audio or document"
            className="w-10 h-10 rounded-xl bg-[#071326] border border-slate-700 hover:border-cyan-400 text-cyan-300 flex items-center justify-center shrink-0 cursor-pointer"
          >
            <Paperclip className="w-4 h-4" />
          </button>

          <button
            type="button"
            onClick={() => cameraInputRef.current?.click()}
            aria-label="Capture photo"
            className="hidden sm:flex w-10 h-10 rounded-xl bg-[#071326] border border-slate-700 hover:border-cyan-400 text-cyan-300 items-center justify-center shrink-0 cursor-pointer"
          >
            <Camera className="w-4 h-4" />
          </button>

          {isRecordingVoice ? (
            <div className="flex-1 flex items-center justify-between rounded-xl bg-rose-500/15 border border-rose-400/50 px-3 py-2">
              <div className="flex items-center gap-2">
                <span className="w-2.5 h-2.5 rounded-full bg-rose-500 animate-pulse" />
                <span className="font-mono-hud text-xs font-bold text-rose-200">
                  Recording {`0:${String(recordSeconds).padStart(2, '0')}`}
                </span>
              </div>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => stopVoiceRecording(true)}
                  className="text-xs font-mono-hud text-slate-300 hover:text-white cursor-pointer"
                >
                  Cancel
                </button>
                <button
                  type="button"
                  onClick={() => stopVoiceRecording(false)}
                  className="px-2.5 py-1 rounded-lg bg-gradient-to-r from-[#00E5FF] to-[#7C3AED] text-white text-xs font-bold flex items-center gap-1 cursor-pointer"
                >
                  <Square className="w-3 h-3" /> Send Voice
                </button>
              </div>
            </div>
          ) : (
            <input
              type="text"
              data-testid="message-composer-input"
              value={draft}
              onChange={(e) => {
                setDraft(e.target.value);
                notifyTyping(e.target.value);
              }}
              placeholder="Type a message..."
              className="flex-1 min-w-0 rounded-xl bg-[#02050B] border border-cyan-500/30 focus:border-[#00E5FF] px-3.5 py-2.5 text-sm text-white placeholder:text-slate-500 focus:outline-none"
            />
          )}

          {!isRecordingVoice && !draft.trim() ? (
            <button
              type="button"
              data-testid="record-voice-note-btn"
              onClick={() => void startVoiceRecording()}
              aria-label="Record voice message"
              className="w-11 h-11 rounded-full bg-gradient-to-br from-[#2F8BFF] to-[#7C3AED] text-white flex items-center justify-center shrink-0 shadow-[0_0_20px_rgba(124,58,237,0.4)] cursor-pointer"
            >
              <Mic className="w-5 h-5" />
            </button>
          ) : !isRecordingVoice ? (
            <button
              type="submit"
              data-testid="send-message-btn"
              aria-label="Send message"
              className="w-11 h-11 rounded-full bg-gradient-to-br from-[#00E5FF] to-[#7C3AED] text-white flex items-center justify-center shrink-0 shadow-[0_0_20px_rgba(0,229,255,0.4)] cursor-pointer"
            >
              <Send className="w-4 h-4" />
            </button>
          ) : null}
        </form>
      )}

      {/* Forward Message Modal */}
      {forwardMsg && (
        <div className="fixed inset-0 z-50 bg-black/80 flex items-center justify-center p-4">
          <div className="w-full max-w-sm rounded-2xl bg-[#071022] border border-cyan-400/45 p-4 space-y-3">
            <div className="flex items-center justify-between">
              <h3 className="font-display text-sm font-bold text-white">FORWARD MESSAGE TO</h3>
              <button
                type="button"
                onClick={() => setForwardMsg(null)}
                className="text-slate-400 hover:text-white cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            <div className="space-y-1.5 max-h-60 overflow-y-auto">
              {conversations.map((target) => {
                const targetPeerUid =
                  target.type === 'DIRECT'
                    ? target.participantUids.find((u) => u !== myUid) || ''
                    : '';
                const label =
                  target.type === 'GROUP'
                    ? target.title
                    : target.participantProfiles[targetPeerUid]?.displayName || 'AM AI Contact';
                return (
                  <button
                    key={target.id}
                    type="button"
                    onClick={async () => {
                      await sendChatMessage({
                        conversation: target,
                        senderName: myDisplayName,
                        type: forwardMsg.type === 'TEXT' ? 'TEXT' : forwardMsg.type,
                        text: forwardMsg.text,
                        forwardedFromUid: forwardMsg.senderUid,
                        media: forwardMsg.mediaUrl
                          ? {
                              url: forwardMsg.mediaUrl,
                              storagePath: forwardMsg.mediaStoragePath || '',
                              mimeType: forwardMsg.mediaMimeType || 'application/octet-stream',
                              fileName: forwardMsg.mediaFileName || 'attachment',
                              sizeBytes: forwardMsg.mediaSizeBytes || 0,
                              durationMs: forwardMsg.mediaDurationMs,
                            }
                          : undefined,
                      });
                      setForwardMsg(null);
                    }}
                    className="w-full p-2.5 rounded-xl bg-[#040B17] hover:bg-cyan-500/15 border border-slate-800 text-left text-xs text-white cursor-pointer"
                  >
                    {label}
                  </button>
                );
              })}
            </div>
          </div>
        </div>
      )}

      {/* Image Lightbox */}
      {lightboxUrl && (
        <div
          onClick={() => setLightboxUrl(null)}
          className="fixed inset-0 z-50 bg-black/90 flex items-center justify-center p-4"
        >
          <img
            src={lightboxUrl}
            alt="Full screen preview"
            className="max-h-[88vh] max-w-[92vw] rounded-2xl border border-cyan-400/40"
          />
        </div>
      )}
    </div>
  );
};
