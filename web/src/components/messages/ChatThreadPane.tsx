import React, { useEffect, useMemo, useRef, useState } from 'react';
import { motion } from 'framer-motion';
import {
  ArrowLeft,
  Ban,
  Camera,
  CheckCheck,
  Download,
  Edit3,
  FileAudio,
  FileText,
  Flag,
  Forward,
  Image as ImageIcon,
  Lock,
  Mic,
  MoreVertical,
  Paperclip,
  Pause,
  Phone,
  Play,
  Reply,
  Search,
  Send,
  Smile,
  Square,
  Trash2,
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
  verifyAttachmentDownloadAccess,
} from '../../services/messagingService';
import {
  formatCallDuration,
  formatFileSize,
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

const QUICK_EMOJIS = ['😊', '👍', '❤️', '😂', '😮', '🔥', '🙏', '🎉', '👏', '✨', '🎥', '✅'];

interface ChatThreadPaneProps {
  themeMode: 'dark' | 'light';
  conversation: MessagingConversation;
  conversations: MessagingConversation[];
  messages: MessagingChatMessage[];
  hasMoreMessages?: boolean;
  loadingOlder?: boolean;
  myUid: string;
  myDisplayName: string;
  peerProfile: MessagingPublicProfile | null;
  typingStates: TypingState[];
  isBlockedPeer: boolean;
  onBackMobile: () => void;
  onLoadOlder?: () => void;
  onStartCall: (callType: CallType, calleeUid: string, calleeName: string) => void;
}

interface StagedAttachment {
  file: File;
  type: MessagingMessageType;
  previewUrl?: string;
}

const VoiceNoteBubblePlayer: React.FC<{
  url: string;
  durationMs?: number;
  isMine: boolean;
  isDark: boolean;
}> = ({ url, durationMs, isMine, isDark }) => {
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
    <div className="flex items-center gap-2.5 min-w-[205px] py-1">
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
        onClick={(e) => {
          e.stopPropagation();
          toggle();
        }}
        aria-label={playing ? 'Pause audio message' : 'Play audio message'}
        className="w-9 h-9 rounded-full bg-[#00A884] text-white flex items-center justify-center shrink-0 cursor-pointer"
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
                  filled
                    ? 'bg-[#00A884]'
                    : isMine || isDark
                      ? 'bg-white/30'
                      : 'bg-slate-400/50'
                }`}
              />
            );
          })}
        </div>
        <span className="text-[10px] opacity-80">
          {formatCallDuration(durationSec)}
        </span>
      </div>
    </div>
  );
};

export const ChatThreadPane: React.FC<ChatThreadPaneProps> = ({
  themeMode,
  conversation,
  conversations,
  messages,
  hasMoreMessages = false,
  loadingOlder = false,
  myUid,
  myDisplayName,
  peerProfile,
  typingStates,
  isBlockedPeer,
  onBackMobile,
  onLoadOlder,
  onStartCall,
}) => {
  const isDark = themeMode === 'dark';
  const [draft, setDraft] = useState('');
  const [replyingTo, setReplyingTo] = useState<MessagingChatMessage | null>(null);
  const [editingMsg, setEditingMsg] = useState<MessagingChatMessage | null>(null);
  const [forwardMsg, setForwardMsg] = useState<MessagingChatMessage | null>(null);
  const [stagedAttachment, setStagedAttachment] = useState<StagedAttachment | null>(null);
  const [showEmojiPicker, setShowEmojiPicker] = useState(false);
  const [showAttachMenu, setShowAttachMenu] = useState(false);
  const [showHeaderMenu, setShowHeaderMenu] = useState(false);
  const [showInChatSearch, setShowInChatSearch] = useState(false);
  const [inChatSearch, setInChatSearch] = useState('');
  const [activeMsgMenuId, setActiveMsgMenuId] = useState<string | null>(null);
  const [lightboxUrl, setLightboxUrl] = useState<string | null>(null);
  const [uploadProgress, setUploadProgress] = useState<number | null>(null);
  const [errorBanner, setErrorBanner] = useState<string | null>(null);

  const [isRecordingVoice, setIsRecordingVoice] = useState(false);
  const [recordSeconds, setRecordSeconds] = useState(0);
  const mediaRecorderRef = useRef<MediaRecorder | null>(null);
  const recordedChunksRef = useRef<BlobPart[]>([]);
  const recordStartTimeRef = useRef<number>(0);

  const galleryInputRef = useRef<HTMLInputElement | null>(null);
  const cameraInputRef = useRef<HTMLInputElement | null>(null);
  const docInputRef = useRef<HTMLInputElement | null>(null);
  const audioInputRef = useRef<HTMLInputElement | null>(null);
  const messagesEndRef = useRef<HTMLDivElement | null>(null);
  const typingTimeoutRef = useRef<number | null>(null);
  const seenMessageIdsRef = useRef<Set<string>>(new Set());
  const seenConversationIdRef = useRef<string>(conversation.id);
  if (seenConversationIdRef.current !== conversation.id) {
    seenConversationIdRef.current = conversation.id;
    seenMessageIdsRef.current.clear();
  }

  const peerUid = useMemo(
    () => conversation.participantUids.find((u) => u !== myUid) || '',
    [conversation, myUid]
  );

  const headerTitle =
    peerProfile?.displayName ||
    conversation.participantProfiles[peerUid]?.displayName ||
    'AM AI Contact';

  const headerAvatar =
    peerProfile?.avatarUrl || conversation.participantProfiles[peerUid]?.avatarUrl || '';

  const isOnline = isProfileEffectivelyOnline(peerProfile);
  const subtitleText = useMemo(() => {
    if (typingStates.length > 0) {
      return 'typing...';
    }
    return formatLastSeenLabel(peerProfile);
  }, [typingStates, peerProfile]);

  const visibleMessages = useMemo(() => {
    const base = messages.filter((m) => !m.deletedForUids.includes(myUid));
    const q = inChatSearch.trim().toLowerCase();
    if (!q) return base;
    return base.filter(
      (m) =>
        m.text.toLowerCase().includes(q) ||
        (m.mediaFileName || '').toLowerCase().includes(q)
    );
  }, [messages, myUid, inChatSearch]);

  useEffect(() => {
    if (!inChatSearch.trim()) {
      messagesEndRef.current?.scrollIntoView({ behavior: 'smooth' });
    }
  }, [visibleMessages.length, conversation.id, inChatSearch]);

  useEffect(() => {
    visibleMessages.forEach((m) => {
      seenMessageIdsRef.current.add(m.id);
    });
  }, [conversation.id, visibleMessages]);

  useEffect(() => {
    return () => {
      if (stagedAttachment?.previewUrl) {
        URL.revokeObjectURL(stagedAttachment.previewUrl);
      }
    };
  }, [stagedAttachment]);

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

  const handleStageFile = (e: React.ChangeEvent<HTMLInputElement>, forcedType?: MessagingMessageType) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    setShowAttachMenu(false);
    if (!file) return;
    setErrorBanner(null);

    if (file.size > 25 * 1024 * 1024) {
      setErrorBanner('Attachment exceeds maximum 25 MB limit.');
      return;
    }

    let msgType: MessagingMessageType = forcedType || 'DOCUMENT';
    if (!forcedType) {
      if (file.type.startsWith('image/')) msgType = 'IMAGE';
      else if (file.type.startsWith('video/')) msgType = 'VIDEO';
      else if (file.type.startsWith('audio/')) msgType = 'AUDIO';
    }

    const previewUrl =
      msgType === 'IMAGE' || msgType === 'VIDEO' ? URL.createObjectURL(file) : undefined;
    setStagedAttachment({ file, type: msgType, previewUrl });
  };

  const handleSendTextOrStaged = async (e?: React.FormEvent) => {
    e?.preventDefault();
    setErrorBanner(null);

    if (stagedAttachment) {
      const target = stagedAttachment;
      const caption = draft.trim();
      const replyTarget = replyingTo;
      setStagedAttachment(null);
      setDraft('');
      setReplyingTo(null);
      try {
        setUploadProgress(5);
        await uploadAndSendMediaMessage({
          conversation,
          senderName: myDisplayName,
          file: target.file,
          fileName: target.file.name,
          mimeType: target.file.type || 'application/octet-stream',
          type: target.type,
          caption,
          replyTo: replyTarget,
          onProgress: (pct) => setUploadProgress(pct),
        });
      } catch (err) {
        setErrorBanner(err instanceof Error ? err.message : 'Failed to upload attachment.');
      } finally {
        setUploadProgress(null);
      }
      return;
    }

    const clean = draft.trim();
    if (!clean) return;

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

  const handleVerifiedDownload = async (msg: MessagingChatMessage) => {
    if (!msg.mediaUrl) return;
    const allowed = await verifyAttachmentDownloadAccess(
      conversation.id,
      msg.mediaStoragePath
    );
    if (!allowed) {
      setErrorBanner('You are not authorized to download this attachment.');
      return;
    }
    window.open(msg.mediaUrl, '_blank', 'noopener,noreferrer');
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
      setErrorBanner('Microphone permission is required to record a voice note.');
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
    return (
      <CheckCheck
        aria-label={readByOther ? 'Read' : deliveredToOther ? 'Delivered' : 'Sent'}
        className={`w-3.5 h-3.5 shrink-0 ${
          readByOther
            ? isDark
              ? 'text-[#2DD4BF]'
              : 'text-[#00A884]'
            : 'text-slate-400'
        }`}
      />
    );
  };

  return (
    <div
      data-testid="chat-thread-pane"
      className={`h-full flex flex-col relative overflow-hidden ${
        isDark ? 'bg-[#041013] text-white' : 'bg-[#ECE5DD] text-slate-900'
      }`}
    >
      {/* Top Peer Header */}
      <div
        className={`px-3 sm:px-5 py-3 border-b flex items-center justify-between gap-3 z-10 ${
          isDark
            ? 'bg-[#071518]/95 border-emerald-500/20'
            : 'bg-white border-slate-200'
        }`}
      >
        <div className="flex items-center gap-3 min-w-0">
          <button
            type="button"
            onClick={onBackMobile}
            aria-label="Back to conversations"
            className={`md:hidden p-2 rounded-xl border cursor-pointer ${
              isDark
                ? 'bg-[#0D2126] border-emerald-500/30 text-white'
                : 'bg-slate-100 border-slate-200 text-slate-700'
            }`}
          >
            <ArrowLeft className="w-4 h-4" />
          </button>

          <div className="relative shrink-0">
            {headerAvatar ? (
              <img
                src={headerAvatar}
                alt={headerTitle}
                className="w-10 h-10 rounded-full object-cover border border-[#00A884]/50"
              />
            ) : (
              <div className="w-10 h-10 rounded-full bg-[#00A884]/25 border border-[#00A884]/50 flex items-center justify-center text-xs font-bold text-[#00A884]">
                {headerTitle.slice(0, 2).toUpperCase()}
              </div>
            )}
            {isOnline && (
              <span
                className={`absolute bottom-0 right-0 w-2.5 h-2.5 rounded-full bg-[#00E676] border-2 ${
                  isDark ? 'border-[#071518]' : 'border-white'
                }`}
              />
            )}
          </div>

          <div className="min-w-0">
            <h3 className="text-sm font-bold truncate">{headerTitle}</h3>
            <p
              className={`text-[11px] truncate flex items-center gap-1 ${
                typingStates.length > 0 || isOnline
                  ? 'text-[#00A884] font-semibold'
                  : 'text-slate-400'
              }`}
            >
              {isOnline && <span className="w-1.5 h-1.5 rounded-full bg-[#00E676]" />}
              <span>{subtitleText}</span>
            </p>
          </div>
        </div>

        {/* Video Call, Voice Call, Search, More */}
        <div className="flex items-center gap-2 relative">
          {peerUid && !isBlockedPeer && (
            <>
              <button
                type="button"
                data-testid="start-video-call-btn"
                onClick={() => onStartCall('VIDEO', peerUid, headerTitle)}
                title="Video Call"
                aria-label="Start video call"
                className={`w-9 h-9 rounded-full border flex items-center justify-center cursor-pointer ${
                  isDark
                    ? 'bg-[#00A884]/15 border-[#00A884] text-[#00A884] hover:bg-[#00A884] hover:text-white'
                    : 'bg-emerald-50 border-emerald-200 text-[#00896B] hover:bg-[#00896B] hover:text-white'
                }`}
              >
                <Video className="w-4 h-4" />
              </button>
              <button
                type="button"
                data-testid="start-voice-call-btn"
                onClick={() => onStartCall('AUDIO', peerUid, headerTitle)}
                title="Voice Call"
                aria-label="Start voice call"
                className={`w-9 h-9 rounded-full border flex items-center justify-center cursor-pointer ${
                  isDark
                    ? 'bg-[#0D2126] border-emerald-500/30 text-slate-200 hover:border-[#00A884]'
                    : 'bg-slate-100 border-slate-200 text-slate-700 hover:border-[#00896B]'
                }`}
              >
                <Phone className="w-4 h-4" />
              </button>
            </>
          )}

          <button
            type="button"
            onClick={() => setShowInChatSearch((v) => !v)}
            aria-label="Search messages in thread"
            className={`w-9 h-9 rounded-full border flex items-center justify-center cursor-pointer ${
              isDark
                ? 'bg-[#0D2126] border-emerald-500/25 text-slate-300'
                : 'bg-slate-100 border-slate-200 text-slate-600'
            }`}
          >
            <Search className="w-4 h-4" />
          </button>

          <button
            type="button"
            onClick={() => setShowHeaderMenu((v) => !v)}
            aria-label="Conversation options"
            className={`w-9 h-9 rounded-full border flex items-center justify-center cursor-pointer ${
              isDark
                ? 'bg-[#0D2126] border-emerald-500/25 text-slate-300'
                : 'bg-slate-100 border-slate-200 text-slate-600'
            }`}
          >
            <MoreVertical className="w-4 h-4" />
          </button>

          {showHeaderMenu && (
            <div
              className={`absolute right-0 top-11 w-48 rounded-xl border shadow-2xl p-1.5 z-40 space-y-1 ${
                isDark
                  ? 'bg-[#08171A] border-emerald-500/30 text-white'
                  : 'bg-white border-slate-200 text-slate-900'
              }`}
            >
              {peerUid && (
                <button
                  type="button"
                  onClick={async () => {
                    setShowHeaderMenu(false);
                    if (isBlockedPeer) await unblockAmAiUser(peerUid);
                    else await blockAmAiUser(peerUid, headerTitle);
                  }}
                  className="w-full px-3 py-2 rounded-lg text-left text-xs hover:bg-emerald-500/10 flex items-center gap-2 cursor-pointer"
                >
                  <Ban className="w-3.5 h-3.5 text-amber-400" />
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
                className="w-full px-3 py-2 rounded-lg text-left text-xs text-rose-400 hover:bg-rose-500/10 flex items-center gap-2 cursor-pointer"
              >
                <Flag className="w-3.5 h-3.5" />
                <span>Report User</span>
              </button>
            </div>
          )}
        </div>
      </div>

      {/* Collapsible In-Chat Search */}
      {showInChatSearch && (
        <div
          className={`px-4 py-2 border-b flex items-center gap-2 ${
            isDark ? 'bg-[#071518] border-emerald-500/20' : 'bg-white border-slate-200'
          }`}
        >
          <Search className="w-3.5 h-3.5 text-[#00A884]" />
          <input
            type="text"
            value={inChatSearch}
            onChange={(e) => setInChatSearch(e.target.value)}
            placeholder="Search messages or files in this chat..."
            className="flex-1 bg-transparent text-xs focus:outline-none"
          />
          <button
            type="button"
            onClick={() => {
              setInChatSearch('');
              setShowInChatSearch(false);
            }}
            className="text-slate-400 cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>
      )}

      {errorBanner && (
        <div className="px-4 py-2 bg-amber-500/15 border-b border-amber-400/40 text-xs text-amber-300 flex items-center justify-between">
          <span>{errorBanner}</span>
          <button
            type="button"
            onClick={() => setErrorBanner(null)}
            className="cursor-pointer"
          >
            <X className="w-3.5 h-3.5" />
          </button>
        </div>
      )}

      {/* Patterned Chat Canvas */}
      <div
        className="flex-1 overflow-y-auto px-3 sm:px-5 py-4 space-y-3"
        style={{
          backgroundImage: isDark
            ? 'radial-gradient(rgba(0,168,132,0.08) 1px, transparent 1px)'
            : 'radial-gradient(rgba(0,137,107,0.09) 1px, transparent 1px)',
          backgroundSize: '20px 20px',
        }}
      >
        {/* Privacy Banner */}
        <div className="flex justify-center">
          <div
            className={`px-3.5 py-2 rounded-xl border text-[11px] flex items-center gap-2 max-w-md text-center ${
              isDark
                ? 'bg-[#081C1E]/90 border-emerald-500/25 text-emerald-100/85'
                : 'bg-[#E7F8EE] border-emerald-300 text-emerald-950'
            }`}
          >
            <Lock className="w-3.5 h-3.5 text-[#00A884] shrink-0" />
            <span>
              This chat is between registered AM AI users and can only be accessed by participants.
            </span>
          </div>
        </div>

        {/* Pagination Load Older */}
        {hasMoreMessages && onLoadOlder && (
          <div className="flex justify-center">
            <button
              type="button"
              disabled={loadingOlder}
              onClick={onLoadOlder}
              className={`px-3 py-1.5 rounded-full text-[11px] font-semibold border cursor-pointer ${
                isDark
                  ? 'bg-[#0B1E22] border-emerald-500/30 text-[#00A884]'
                  : 'bg-white border-slate-300 text-[#00896B]'
              }`}
            >
              {loadingOlder ? 'Loading older messages...' : 'Load older messages'}
            </button>
          </div>
        )}

        {visibleMessages.length === 0 ? (
          <div className="text-center py-10 text-xs text-slate-400">
            No messages yet. Say hello to start your 1-to-1 conversation.
          </div>
        ) : (
          visibleMessages.map((msg, idx) => {
            const msgDate = new Date(msg.clientCreatedAtMillis).toDateString();
            const prevDate =
              idx > 0
                ? new Date(visibleMessages[idx - 1].clientCreatedAtMillis).toDateString()
                : null;
            const showDatePill = idx === 0 || msgDate !== prevDate;
            const dateLabel =
              msgDate === new Date().toDateString()
                ? 'Today'
                : new Date(msg.clientCreatedAtMillis).toLocaleDateString([], {
                    month: 'short',
                    day: 'numeric',
                  });

            const dateSeparator = showDatePill ? (
              <div className="flex justify-center my-1">
                <span
                  className={`px-3 py-0.5 rounded-full text-[10px] font-semibold ${
                    isDark
                      ? 'bg-[#0D2126] text-slate-300'
                      : 'bg-white/90 text-slate-600 shadow-sm'
                  }`}
                >
                  {dateLabel}
                </span>
              </div>
            ) : null;

            if (msg.type === 'CALL_LOG') {
              return (
                <React.Fragment key={msg.id}>
                  {dateSeparator}
                  <div className="flex justify-center">
                    <div
                      className={`w-full max-w-xs rounded-2xl border p-3 flex items-center justify-between gap-3 ${
                        isDark
                          ? 'bg-[#102026]/95 border-emerald-500/25 text-white'
                          : 'bg-white border-slate-200 text-slate-900 shadow-sm'
                      }`}
                    >
                      <div className="flex items-center gap-2.5 min-w-0">
                        <div className="w-9 h-9 rounded-full bg-[#00A884]/20 flex items-center justify-center text-[#00A884] shrink-0">
                          {msg.callType === 'AUDIO' ? (
                            <Phone className="w-4 h-4" />
                          ) : (
                            <Video className="w-4 h-4" />
                          )}
                        </div>
                        <div className="min-w-0">
                          <p className="text-xs font-bold truncate">
                            {msg.text || 'Video Call'}
                          </p>
                          <p className="text-[10px] text-slate-400">
                            {msg.callDurationSec
                              ? `Duration: ${formatCallDuration(msg.callDurationSec)}`
                              : new Date(msg.clientCreatedAtMillis).toLocaleTimeString([], {
                                  hour: '2-digit',
                                  minute: '2-digit',
                                })}
                          </p>
                        </div>
                      </div>
                      {peerUid && !isBlockedPeer && (
                        <button
                          type="button"
                          onClick={() =>
                            onStartCall(msg.callType || 'VIDEO', peerUid, headerTitle)
                          }
                          className="px-3 py-1.5 rounded-xl bg-[#00A884] hover:bg-[#029877] text-white text-[11px] font-bold shrink-0 cursor-pointer"
                        >
                          Call Back
                        </button>
                      )}
                    </div>
                  </div>
                </React.Fragment>
              );
            }

            if (msg.type === 'SYSTEM') {
              return (
                <React.Fragment key={msg.id}>
                  {dateSeparator}
                  <div className="flex justify-center">
                    <span
                      className={`px-3 py-1 rounded-full text-[10px] ${
                        isDark ? 'bg-[#0D2126] text-slate-300' : 'bg-white text-slate-600'
                      }`}
                    >
                      {msg.text}
                    </span>
                  </div>
                </React.Fragment>
              );
            }

            const isMine = msg.senderUid === myUid;
            const shouldAnimate = !seenMessageIdsRef.current.has(msg.id);
            const isInitialBatch = seenMessageIdsRef.current.size === 0;
            const tailDistance = isInitialBatch
              ? Math.min(5, Math.max(0, visibleMessages.length - 1 - idx))
              : 0;
            const entryDelaySec = tailDistance * 0.014;
            const timeLabel = new Date(msg.clientCreatedAtMillis).toLocaleTimeString([], {
              hour: '2-digit',
              minute: '2-digit',
            });
            const reactionEntries = Object.entries(msg.reactions || {});

            return (
              <React.Fragment key={msg.id}>
                {dateSeparator}
                <div
                  data-testid={`message-bubble-${msg.id}`}
                  data-bubble-direction={isMine ? 'outgoing' : 'incoming'}
                  className={`flex flex-col ${isMine ? 'items-end' : 'items-start'}`}
                >
                  <motion.div
                    initial={
                      shouldAnimate
                        ? {
                            opacity: 0,
                            x: isMine ? 12 : -12,
                            y: isMine ? 10 : 8,
                            scale: isMine ? 0.94 : 0.95,
                          }
                        : false
                    }
                    animate={{ opacity: 1, x: 0, y: 0, scale: 1 }}
                    transition={
                      isMine
                        ? {
                            type: 'spring',
                            stiffness: 480,
                            damping: 28,
                            mass: 0.78,
                            delay: entryDelaySec,
                            opacity: { duration: 0.15, delay: entryDelaySec },
                          }
                        : {
                            type: 'spring',
                            stiffness: 400,
                            damping: 30,
                            mass: 0.84,
                            delay: entryDelaySec,
                            opacity: { duration: 0.18, delay: entryDelaySec },
                          }
                    }
                    style={{ transformOrigin: isMine ? 'bottom right' : 'bottom left' }}
                    className="max-w-[82%] sm:max-w-[68%]"
                  >
                    <div
                      onClick={() =>
                        setActiveMsgMenuId((prev) => (prev === msg.id ? null : msg.id))
                      }
                      className={`rounded-2xl px-3.5 py-2 shadow-sm cursor-pointer ${
                        isMine
                          ? isDark
                            ? 'bg-[#05614C] text-white rounded-br-sm border border-[#00A884]/35'
                            : 'bg-[#D9FDD3] text-slate-900 rounded-br-sm border border-emerald-200'
                          : isDark
                            ? 'bg-[#17252A] text-slate-100 rounded-bl-sm border border-white/10'
                            : 'bg-white text-slate-900 rounded-bl-sm border border-slate-200'
                      }`}
                    >
                      {msg.forwardedFromUid && (
                        <p className="text-[10px] italic opacity-75 mb-1 flex items-center gap-1">
                          <Forward className="w-2.5 h-2.5" /> Forwarded
                        </p>
                      )}

                      {msg.replyToPreview && (
                        <div className="mb-1.5 rounded-lg bg-black/15 border-l-2 border-[#00A884] px-2.5 py-1 text-[11px]">
                          <p className="font-bold text-[#00A884] truncate">
                            {msg.replyToSenderName || 'Reply'}
                          </p>
                          <p className="opacity-85 truncate">{msg.replyToPreview}</p>
                        </div>
                      )}

                      {/* IMAGE */}
                      {!msg.deletedForEveryone && msg.type === 'IMAGE' && msg.mediaUrl && (
                        <div className="mb-1.5 space-y-1.5">
                          <button
                            type="button"
                            onClick={(ev) => {
                              ev.stopPropagation();
                              setLightboxUrl(msg.mediaUrl!);
                            }}
                            className="block rounded-xl overflow-hidden border border-white/10 cursor-pointer"
                          >
                            <img
                              src={msg.mediaUrl}
                              alt={msg.mediaFileName || 'Shared image'}
                              className="max-h-60 w-auto object-cover"
                            />
                          </button>
                          <div className="flex items-center justify-between gap-2 text-[11px]">
                            <span className="truncate opacity-85">
                              {msg.mediaFileName || 'Image'}
                              {msg.mediaSizeBytes ? ` • ${formatFileSize(msg.mediaSizeBytes)}` : ''}
                            </span>
                            <button
                              type="button"
                              onClick={(ev) => {
                                ev.stopPropagation();
                                void handleVerifiedDownload(msg);
                              }}
                              aria-label="Download image"
                              className="w-7 h-7 rounded-full bg-black/25 flex items-center justify-center shrink-0 cursor-pointer"
                            >
                              <Download className="w-3.5 h-3.5" />
                            </button>
                          </div>
                        </div>
                      )}

                      {/* VIDEO */}
                      {!msg.deletedForEveryone && msg.type === 'VIDEO' && msg.mediaUrl && (
                        <video
                          src={msg.mediaUrl}
                          controls
                          className="mb-1.5 rounded-xl max-h-60 w-full bg-black"
                        />
                      )}

                      {/* VOICE / AUDIO */}
                      {!msg.deletedForEveryone &&
                        (msg.type === 'VOICE' || msg.type === 'AUDIO') &&
                        msg.mediaUrl && (
                          <VoiceNoteBubblePlayer
                            url={msg.mediaUrl}
                            durationMs={msg.mediaDurationMs}
                            isMine={isMine}
                            isDark={isDark}
                          />
                        )}

                      {/* PDF / DOCUMENT */}
                      {!msg.deletedForEveryone && msg.type === 'DOCUMENT' && msg.mediaUrl && (
                        <div
                          onClick={(ev) => {
                            ev.stopPropagation();
                            void handleVerifiedDownload(msg);
                          }}
                          className={`mb-1.5 flex items-center gap-2.5 p-2.5 rounded-xl border cursor-pointer ${
                            isDark
                              ? 'bg-black/25 border-white/10 hover:border-[#00A884]'
                              : 'bg-slate-50 border-slate-200 hover:border-[#00896B]'
                          }`}
                        >
                          <div className="w-9 h-9 rounded-lg bg-rose-500/90 text-white flex items-center justify-center shrink-0">
                            <FileText className="w-4 h-4" />
                          </div>
                          <div className="min-w-0 flex-1">
                            <p className="text-xs font-semibold truncate">
                              {msg.mediaFileName || 'Document'}
                            </p>
                            <p className="text-[10px] opacity-75">
                              {formatFileSize(msg.mediaSizeBytes)}
                            </p>
                          </div>
                          <div className="w-8 h-8 rounded-full bg-[#00A884]/20 text-[#00A884] flex items-center justify-center shrink-0">
                            <Download className="w-4 h-4" />
                          </div>
                        </div>
                      )}

                      {msg.text && (
                        <p
                          className={`text-sm whitespace-pre-wrap break-words ${
                            msg.deletedForEveryone ? 'italic opacity-70' : ''
                          }`}
                        >
                          {msg.text}
                        </p>
                      )}

                      <div className="flex items-center justify-end gap-1.5 mt-1">
                        {msg.editedAtMillis && !msg.deletedForEveryone && (
                          <span className="text-[9px] opacity-70">edited</span>
                        )}
                        <span className="text-[10px] opacity-75">{timeLabel}</span>
                        {renderTicks(msg)}
                      </div>
                    </div>

                    {/* Reactions */}
                    {reactionEntries.length > 0 && (
                      <div className="flex flex-wrap gap-1 mt-1">
                        {reactionEntries.map(([emoji, users]) => (
                          <button
                            key={emoji}
                            type="button"
                            onClick={() => void toggleMessageReaction(conversation.id, msg, emoji)}
                            className={`px-1.5 py-0.5 rounded-full text-[11px] border flex items-center gap-1 cursor-pointer ${
                              users.includes(myUid)
                                ? 'bg-[#00A884]/25 border-[#00A884]'
                                : isDark
                                  ? 'bg-[#0B1E22] border-white/15'
                                  : 'bg-white border-slate-200'
                            }`}
                          >
                            <span>{emoji}</span>
                            <span className="text-[9px]">{users.length}</span>
                          </button>
                        ))}
                      </div>
                    )}

                    {/* Message Action Popover */}
                    {activeMsgMenuId === msg.id && !msg.deletedForEveryone && (
                      <div
                        className={`mt-1.5 p-2 rounded-xl border shadow-2xl space-y-2 z-30 ${
                          isDark
                            ? 'bg-[#08171A] border-emerald-500/35 text-white'
                            : 'bg-white border-slate-200 text-slate-900'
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
                              className="w-7 h-7 rounded-lg hover:bg-emerald-500/15 text-sm cursor-pointer"
                            >
                              {emoji}
                            </button>
                          ))}
                        </div>
                        <div className="flex flex-wrap items-center gap-1.5 border-t border-emerald-500/15 pt-1.5 text-[11px]">
                          <button
                            type="button"
                            onClick={() => {
                              setReplyingTo(msg);
                              setActiveMsgMenuId(null);
                            }}
                            className="px-2 py-1 rounded-lg bg-[#00A884]/15 text-[#00A884] flex items-center gap-1 cursor-pointer"
                          >
                            <Reply className="w-3 h-3" /> Reply
                          </button>
                          <button
                            type="button"
                            onClick={() => {
                              setForwardMsg(msg);
                              setActiveMsgMenuId(null);
                            }}
                            className="px-2 py-1 rounded-lg bg-slate-500/15 flex items-center gap-1 cursor-pointer"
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
                              className="px-2 py-1 rounded-lg bg-amber-500/15 text-amber-400 flex items-center gap-1 cursor-pointer"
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
                            className="px-2 py-1 rounded-lg bg-slate-500/15 flex items-center gap-1 cursor-pointer"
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
                              className="px-2 py-1 rounded-lg bg-rose-500/15 text-rose-400 flex items-center gap-1 cursor-pointer"
                            >
                              <Trash2 className="w-3 h-3" /> Unsend
                            </button>
                          )}
                        </div>
                      </div>
                    )}
                  </motion.div>
                </div>
              </React.Fragment>
            );
          })
        )}
        <div ref={messagesEndRef} />
      </div>

      {/* Upload Progress */}
      {uploadProgress !== null && (
        <div
          className={`px-4 py-1.5 border-t flex items-center gap-3 ${
            isDark ? 'bg-[#071518] border-emerald-500/25' : 'bg-white border-slate-200'
          }`}
        >
          <span className="text-[10px] font-bold text-[#00A884]">
            Uploading ({uploadProgress}%)
          </span>
          <div className="flex-1 h-1.5 rounded-full bg-slate-700/40 overflow-hidden">
            <div
              className="h-full bg-[#00A884] transition-all"
              style={{ width: `${uploadProgress}%` }}
            />
          </div>
        </div>
      )}

      {/* Staged Attachment Preview */}
      {stagedAttachment && (
        <div
          className={`px-4 py-2 border-t flex items-center justify-between gap-3 ${
            isDark ? 'bg-[#08171A] border-emerald-500/25' : 'bg-white border-slate-200'
          }`}
        >
          <div className="flex items-center gap-2.5 min-w-0">
            {stagedAttachment.previewUrl && stagedAttachment.type === 'IMAGE' ? (
              <img
                src={stagedAttachment.previewUrl}
                alt="Attachment preview"
                className="w-11 h-11 rounded-lg object-cover border border-[#00A884]/40 shrink-0"
              />
            ) : (
              <div className="w-10 h-10 rounded-lg bg-[#00A884]/20 text-[#00A884] flex items-center justify-center shrink-0">
                <FileText className="w-5 h-5" />
              </div>
            )}
            <div className="min-w-0">
              <p className="text-xs font-bold truncate">{stagedAttachment.file.name}</p>
              <p className="text-[10px] text-slate-400">
                Ready to send • {formatFileSize(stagedAttachment.file.size)}
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={() => setStagedAttachment(null)}
            aria-label="Remove staged attachment"
            className="text-slate-400 hover:text-rose-400 cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>
      )}

      {/* Reply / Edit Strip */}
      {(replyingTo || editingMsg) && (
        <div
          className={`px-4 py-2 border-t flex items-center justify-between gap-2 ${
            isDark ? 'bg-[#08171A] border-emerald-500/25' : 'bg-white border-slate-200'
          }`}
        >
          <div className="min-w-0 border-l-2 border-[#00A884] pl-2.5">
            <p className="text-[10px] font-bold text-[#00A884]">
              {editingMsg ? 'Editing message' : `Replying to ${replyingTo?.senderName}`}
            </p>
            <p className="text-xs opacity-80 truncate">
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
            className="text-slate-400 cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>
      )}

      {/* Bottom Composer */}
      {isBlockedPeer ? (
        <div
          className={`p-3 border-t flex items-center justify-between gap-3 ${
            isDark ? 'bg-[#071518] border-rose-500/35' : 'bg-white border-rose-200'
          }`}
        >
          <p className="text-xs text-rose-400">
            You blocked this contact. Unblock to resume messaging.
          </p>
          <button
            type="button"
            onClick={() => peerUid && void unblockAmAiUser(peerUid)}
            className="px-3 py-1.5 rounded-xl bg-[#00A884] text-white text-xs font-semibold cursor-pointer"
          >
            Unblock
          </button>
        </div>
      ) : (
        <form
          onSubmit={handleSendTextOrStaged}
          className={`relative p-2.5 sm:p-3 border-t flex items-center gap-2 ${
            isDark
              ? 'bg-[#071518]/95 border-emerald-500/20'
              : 'bg-white border-slate-200'
          }`}
        >
          {showEmojiPicker && (
            <div
              className={`absolute bottom-16 left-3 rounded-2xl border shadow-2xl p-2 flex flex-wrap gap-1.5 max-w-[260px] z-40 ${
                isDark ? 'bg-[#08171A] border-emerald-500/35' : 'bg-white border-slate-200'
              }`}
            >
              {QUICK_EMOJIS.map((emoji) => (
                <button
                  key={emoji}
                  type="button"
                  onClick={() => setDraft((prev) => `${prev}${emoji}`)}
                  className="w-8 h-8 rounded-lg hover:bg-emerald-500/15 text-base cursor-pointer"
                >
                  {emoji}
                </button>
              ))}
            </div>
          )}

          {showAttachMenu && (
            <div
              className={`absolute bottom-16 left-12 rounded-2xl border shadow-2xl p-3 grid grid-cols-2 gap-2.5 z-40 ${
                isDark
                  ? 'bg-[#08171A] border-emerald-500/35 text-white'
                  : 'bg-white border-slate-200 text-slate-900'
              }`}
            >
              <button
                type="button"
                onClick={() => galleryInputRef.current?.click()}
                className="flex flex-col items-center gap-1 p-2.5 rounded-xl hover:bg-emerald-500/10 cursor-pointer"
              >
                <span className="w-9 h-9 rounded-xl bg-violet-500 text-white flex items-center justify-center">
                  <ImageIcon className="w-4 h-4" />
                </span>
                <span className="text-[11px] font-semibold">Gallery</span>
              </button>
              <button
                type="button"
                onClick={() => cameraInputRef.current?.click()}
                className="flex flex-col items-center gap-1 p-2.5 rounded-xl hover:bg-emerald-500/10 cursor-pointer"
              >
                <span className="w-9 h-9 rounded-xl bg-pink-500 text-white flex items-center justify-center">
                  <Camera className="w-4 h-4" />
                </span>
                <span className="text-[11px] font-semibold">Camera</span>
              </button>
              <button
                type="button"
                onClick={() => docInputRef.current?.click()}
                className="flex flex-col items-center gap-1 p-2.5 rounded-xl hover:bg-emerald-500/10 cursor-pointer"
              >
                <span className="w-9 h-9 rounded-xl bg-blue-500 text-white flex items-center justify-center">
                  <FileText className="w-4 h-4" />
                </span>
                <span className="text-[11px] font-semibold">Document</span>
              </button>
              <button
                type="button"
                onClick={() => audioInputRef.current?.click()}
                className="flex flex-col items-center gap-1 p-2.5 rounded-xl hover:bg-emerald-500/10 cursor-pointer"
              >
                <span className="w-9 h-9 rounded-xl bg-amber-500 text-white flex items-center justify-center">
                  <FileAudio className="w-4 h-4" />
                </span>
                <span className="text-[11px] font-semibold">Audio</span>
              </button>
            </div>
          )}

          <input
            ref={galleryInputRef}
            type="file"
            accept="image/*,video/*"
            onChange={(e) => handleStageFile(e)}
            className="hidden"
          />
          <input
            ref={cameraInputRef}
            type="file"
            accept="image/*"
            capture="environment"
            onChange={(e) => handleStageFile(e, 'IMAGE')}
            className="hidden"
          />
          <input
            ref={docInputRef}
            type="file"
            accept=".pdf,.doc,.docx,.xls,.xlsx,.ppt,.pptx,.txt,.zip"
            onChange={(e) => handleStageFile(e, 'DOCUMENT')}
            className="hidden"
          />
          <input
            ref={audioInputRef}
            type="file"
            accept="audio/*"
            onChange={(e) => handleStageFile(e, 'AUDIO')}
            className="hidden"
          />

          <button
            type="button"
            onClick={() => {
              setShowAttachMenu(false);
              setShowEmojiPicker((v) => !v);
            }}
            aria-label="Emoji picker"
            className={`w-10 h-10 rounded-full flex items-center justify-center shrink-0 cursor-pointer ${
              isDark ? 'text-slate-300 hover:bg-[#0D2126]' : 'text-slate-600 hover:bg-slate-100'
            }`}
          >
            <Smile className="w-5 h-5" />
          </button>

          <button
            type="button"
            data-testid="attach-file-btn"
            onClick={() => {
              setShowEmojiPicker(false);
              setShowAttachMenu((v) => !v);
            }}
            aria-label="Open attachment options"
            className={`w-10 h-10 rounded-full flex items-center justify-center shrink-0 cursor-pointer ${
              isDark ? 'text-slate-300 hover:bg-[#0D2126]' : 'text-slate-600 hover:bg-slate-100'
            }`}
          >
            <Paperclip className="w-5 h-5" />
          </button>

          <button
            type="button"
            onClick={() => cameraInputRef.current?.click()}
            aria-label="Capture photo"
            className={`hidden sm:flex w-10 h-10 rounded-full items-center justify-center shrink-0 cursor-pointer ${
              isDark ? 'text-slate-300 hover:bg-[#0D2126]' : 'text-slate-600 hover:bg-slate-100'
            }`}
          >
            <Camera className="w-5 h-5" />
          </button>

          {isRecordingVoice ? (
            <div className="flex-1 flex items-center justify-between rounded-2xl bg-rose-500/15 border border-rose-400/50 px-3 py-2">
              <div className="flex items-center gap-2">
                <span className="w-2.5 h-2.5 rounded-full bg-rose-500 animate-pulse" />
                <span className="text-xs font-bold text-rose-400">
                  Recording {formatCallDuration(recordSeconds)}
                </span>
              </div>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => stopVoiceRecording(true)}
                  className="text-xs text-slate-400 cursor-pointer"
                >
                  Cancel
                </button>
                <button
                  type="button"
                  onClick={() => stopVoiceRecording(false)}
                  className="px-3 py-1 rounded-xl bg-[#00A884] text-white text-xs font-bold flex items-center gap-1 cursor-pointer"
                >
                  <Square className="w-3 h-3" /> Send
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
              placeholder={stagedAttachment ? 'Add a caption...' : 'Type a message...'}
              className={`flex-1 min-w-0 rounded-full border px-4 py-2.5 text-sm focus:outline-none ${
                isDark
                  ? 'bg-[#0D2126] border-emerald-500/25 focus:border-[#00A884] text-white placeholder:text-slate-400'
                  : 'bg-slate-100 border-slate-200 focus:border-[#00896B] text-slate-900 placeholder:text-slate-500'
              }`}
            />
          )}

          {!isRecordingVoice && !draft.trim() && !stagedAttachment ? (
            <button
              type="button"
              data-testid="record-voice-note-btn"
              onClick={() => void startVoiceRecording()}
              aria-label="Record voice message"
              className="w-11 h-11 rounded-full bg-[#00A884] hover:bg-[#029877] text-white flex items-center justify-center shrink-0 shadow-md cursor-pointer"
            >
              <Mic className="w-5 h-5" />
            </button>
          ) : !isRecordingVoice ? (
            <button
              type="submit"
              data-testid="send-message-btn"
              aria-label="Send message"
              className="w-11 h-11 rounded-full bg-[#00A884] hover:bg-[#029877] text-white flex items-center justify-center shrink-0 shadow-md cursor-pointer"
            >
              <Send className="w-4 h-4" />
            </button>
          ) : null}
        </form>
      )}

      {/* Forward Message Modal */}
      {forwardMsg && (
        <div className="fixed inset-0 z-50 bg-black/75 flex items-center justify-center p-4">
          <div
            className={`w-full max-w-sm rounded-2xl border p-4 space-y-3 ${
              isDark
                ? 'bg-[#08171A] border-emerald-500/35 text-white'
                : 'bg-white border-slate-200 text-slate-900'
            }`}
          >
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-bold">Forward Message</h3>
              <button
                type="button"
                onClick={() => setForwardMsg(null)}
                className="text-slate-400 cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            <div className="space-y-1.5 max-h-60 overflow-y-auto">
              {conversations.map((target) => {
                const targetPeerUid =
                  target.participantUids.find((u) => u !== myUid) || '';
                const label =
                  target.participantProfiles[targetPeerUid]?.displayName || 'AM AI Contact';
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
                    className={`w-full p-2.5 rounded-xl border text-left text-xs cursor-pointer ${
                      isDark
                        ? 'bg-[#041013] border-emerald-500/20 hover:border-[#00A884]'
                        : 'bg-slate-50 border-slate-200 hover:border-[#00896B]'
                    }`}
                  >
                    {label}
                  </button>
                );
              })}
            </div>
          </div>
        </div>
      )}

      {/* Lightbox */}
      {lightboxUrl && (
        <div
          onClick={() => setLightboxUrl(null)}
          className="fixed inset-0 z-50 bg-black/90 flex items-center justify-center p-4"
        >
          <img
            src={lightboxUrl}
            alt="Full screen preview"
            className="max-h-[88vh] max-w-[92vw] rounded-xl object-contain"
          />
        </div>
      )}
    </div>
  );
};
