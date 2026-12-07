import React, { useEffect, useMemo, useState } from 'react';
import {
  AlertTriangle,
  Download,
  Film,
  Loader2,
  Monitor,
  Smartphone,
  Sparkles,
  Trash2,
  Wand2,
} from 'lucide-react';
import { base64ToVideoBlobUrl, generateOmniVideo } from '../services/api';
import {
  ConnectionState,
  GeneratedVideoItem,
  VideoAspectRatio,
  VideoDuration,
} from '../types/jarvis';

interface VideoStudioViewProps {
  connectionState: ConnectionState;
  videos: GeneratedVideoItem[];
  onVideoGenerated: (video: GeneratedVideoItem) => void;
  onDeleteVideo: (videoId: string) => void;
}

const VIDEO_PRESETS: Array<{
  label: string;
  prompt: string;
  aspectRatio: VideoAspectRatio;
  duration: VideoDuration;
}> = [
  {
    label: 'Cyberpunk Drone (16:9)',
    prompt:
      'Cinematic aerial drone tracking shot soaring above a neon cyberpunk metropolis in heavy rain, crisp reflections on wet asphalt, volumetric mist, ultra-detailed',
    aspectRatio: '16:9',
    duration: '5s',
  },
  {
    label: 'Rocket Ignition (9:16)',
    prompt:
      'Vertical cinematic shot of a sleek aerospace orbital rocket igniting on a coastal launchpad at twilight, blazing exhaust plumes illuminating ocean spray',
    aspectRatio: '9:16',
    duration: '5s',
  },
  {
    label: 'Hologram Lab (16:9)',
    prompt:
      'Slow smooth orbit around a glowing blue 3D holographic reactor suspended inside a sleek glass aerospace workshop, subtle depth of field',
    aspectRatio: '16:9',
    duration: '8s',
  },
  {
    label: 'Nordic Waterfall (9:16)',
    prompt:
      'Vertical slow-motion drone descend along a mist-wrapped alpine waterfall framed by emerald pine cliffs during golden hour sunrise',
    aspectRatio: '9:16',
    duration: '5s',
  },
];

const DURATIONS: VideoDuration[] = ['5s', '8s', '10s'];

export const VideoStudioView: React.FC<VideoStudioViewProps> = ({
  connectionState,
  videos,
  onVideoGenerated,
  onDeleteVideo,
}) => {
  const [prompt, setPrompt] = useState(VIDEO_PRESETS[0].prompt);
  const [aspectRatio, setAspectRatio] = useState<VideoAspectRatio>('16:9');
  const [duration, setDuration] = useState<VideoDuration>('5s');
  const [editPrompt, setEditPrompt] = useState('');
  const [selectedVideoId, setSelectedVideoId] = useState<string | null>(null);
  const [isGenerating, setIsGenerating] = useState(false);
  const [statusMessage, setStatusMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const videoUrls = useMemo(() => {
    const map = new Map<string, string>();
    for (const v of videos) {
      map.set(v.id, base64ToVideoBlobUrl(v.videoBase64, v.mimeType));
    }
    return map;
  }, [videos]);

  useEffect(() => {
    return () => {
      videoUrls.forEach((url) => URL.revokeObjectURL(url));
    };
  }, [videoUrls]);

  const activeVideo = videos.find((v) => v.id === selectedVideoId) || videos[0] || null;
  const activeUrl = activeVideo ? videoUrls.get(activeVideo.id) || '' : '';

  const handleGenerate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!prompt.trim() || isGenerating) return;
    setError(null);
    setIsGenerating(true);
    setStatusMessage(`Submitting prompt to gemini-omni-1.2-flash (${aspectRatio})...`);
    try {
      const res = await generateOmniVideo({
        prompt: prompt.trim(),
        aspectRatio,
        duration,
        onStatus: (msg) => setStatusMessage(msg),
      });
      const item: GeneratedVideoItem = {
        id: `omni_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
        interactionId: res.interactionId,
        title: prompt.trim().slice(0, 48) + (prompt.trim().length > 48 ? '...' : ''),
        prompt: res.prompt || prompt.trim(),
        model: res.model || 'gemini-omni-1.2-flash',
        aspectRatio: res.aspectRatio || aspectRatio,
        duration: res.duration || duration,
        mimeType: res.mimeType || 'video/mp4',
        videoBase64: res.videoBase64,
        notes: res.notes,
        createdAt: Date.now(),
      };
      onVideoGenerated(item);
      setSelectedVideoId(item.id);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Video generation failed.');
    } finally {
      setIsGenerating(false);
      setStatusMessage(null);
    }
  };

  const handleFollowUpEdit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!activeVideo?.interactionId || !editPrompt.trim() || isGenerating) return;
    setError(null);
    setIsGenerating(true);
    setStatusMessage(`Refining interaction ${activeVideo.interactionId} (${activeVideo.aspectRatio})...`);
    try {
      const res = await generateOmniVideo({
        prompt: editPrompt.trim(),
        aspectRatio: activeVideo.aspectRatio,
        duration: activeVideo.duration,
        previousInteractionId: activeVideo.interactionId,
        onStatus: (msg) => setStatusMessage(msg),
      });
      const refinedItem: GeneratedVideoItem = {
        id: `omni_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
        interactionId: res.interactionId,
        title: editPrompt.trim().slice(0, 48) + (editPrompt.trim().length > 48 ? '...' : ''),
        prompt: editPrompt.trim(),
        model: res.model || 'gemini-omni-1.2-flash',
        aspectRatio: res.aspectRatio || activeVideo.aspectRatio,
        duration: res.duration || activeVideo.duration,
        mimeType: res.mimeType || 'video/mp4',
        videoBase64: res.videoBase64,
        notes: res.notes,
        previousInteractionId: activeVideo.interactionId,
        createdAt: Date.now(),
      };
      onVideoGenerated(refinedItem);
      setSelectedVideoId(refinedItem.id);
      setEditPrompt('');
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Video edit failed.');
    } finally {
      setIsGenerating(false);
      setStatusMessage(null);
    }
  };

  const handleDownloadVideo = (video: GeneratedVideoItem) => {
    const url = videoUrls.get(video.id);
    if (!url) return;
    const ext = video.mimeType.includes('webm') ? 'webm' : 'mp4';
    const link = document.createElement('a');
    link.href = url;
    link.download = `jarvis-omni-${video.aspectRatio.replace(':', 'x')}-${video.id}.${ext}`;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
  };

  return (
    <div className="space-y-6">
      {connectionState !== 'online' && (
        <div className="glass-panel rounded-xl p-4 border border-amber-500/40 bg-amber-500/10 flex items-center gap-3 text-xs font-mono-hud text-amber-200">
          <AlertTriangle className="w-4 h-4 shrink-0 text-amber-400" />
          <span>
            {connectionState === 'key_missing'
              ? 'Server is running, but GEMINI_API_KEY is not configured. Add GEMINI_API_KEY to generate videos with gemini-omni-1.2-flash.'
              : 'Backend server is unreachable. Start the Express server to generate videos via Gemini Interactions API.'}
          </span>
        </div>
      )}

      {/* Composer Card */}
      <div className="glass-panel-glow rounded-2xl p-5 sm:p-6 space-y-5">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-xl bg-cyan-400/15 border border-cyan-400/40 flex items-center justify-center text-cyan-300">
              <Film className="w-5 h-5" />
            </div>
            <div>
              <h2 className="font-display text-lg font-semibold text-slate-100">
                OMNI VIDEO STUDIO
              </h2>
              <p className="font-mono-hud text-xs text-cyan-300">
                Gemini Interactions API • Model: gemini-omni-1.2-flash • 16:9 &amp; 9:16
              </p>
            </div>
          </div>

          <span className="font-mono-hud text-[11px] px-3 py-1 rounded-lg bg-cyan-400/15 border border-cyan-400/35 text-cyan-200">
            /v1beta/interactions
          </span>
        </div>

        {/* Strict 16:9 / 9:16 Aspect Ratio Selector */}
        <div className="space-y-2">
          <p className="font-mono-hud text-[11px] text-cyan-300 uppercase tracking-wider">
            Aspect Ratio (16:9 Landscape or 9:16 Portrait)
          </p>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <button
              type="button"
              onClick={() => setAspectRatio('16:9')}
              className={`p-4 rounded-xl border text-left transition-all cursor-pointer flex items-center gap-3.5 ${
                aspectRatio === '16:9'
                  ? 'bg-cyan-500/15 border-cyan-400 text-white shadow-[0_0_18px_rgba(34,211,238,0.16)]'
                  : 'bg-[#0D1527]/80 border-slate-800 text-slate-300 hover:border-slate-600'
              }`}
            >
              <Monitor className={`w-6 h-6 shrink-0 ${aspectRatio === '16:9' ? 'text-cyan-300' : 'text-slate-400'}`} />
              <div className="flex-1">
                <div className="flex items-center justify-between">
                  <span className="font-display text-sm font-bold text-cyan-300">16:9 Landscape</span>
                  <span className="font-mono-hud text-[10px] px-2 py-0.5 rounded bg-cyan-400/15 border border-cyan-400/30 text-cyan-200">
                    WIDESCREEN
                  </span>
                </div>
                <p className="text-xs text-slate-400 mt-1">
                  Cinematic horizontal scenes, trailers, and desktop showcases.
                </p>
              </div>
            </button>

            <button
              type="button"
              onClick={() => setAspectRatio('9:16')}
              className={`p-4 rounded-xl border text-left transition-all cursor-pointer flex items-center gap-3.5 ${
                aspectRatio === '9:16'
                  ? 'bg-violet-500/15 border-violet-400 text-white shadow-[0_0_18px_rgba(167,139,250,0.18)]'
                  : 'bg-[#0D1527]/80 border-slate-800 text-slate-300 hover:border-slate-600'
              }`}
            >
              <Smartphone className={`w-6 h-6 shrink-0 ${aspectRatio === '9:16' ? 'text-violet-300' : 'text-slate-400'}`} />
              <div className="flex-1">
                <div className="flex items-center justify-between">
                  <span className="font-display text-sm font-bold text-violet-300">9:16 Portrait</span>
                  <span className="font-mono-hud text-[10px] px-2 py-0.5 rounded bg-violet-400/15 border border-violet-400/30 text-violet-200">
                    VERTICAL
                  </span>
                </div>
                <p className="text-xs text-slate-400 mt-1">
                  Mobile-first vertical clips, reels, and portrait scenes.
                </p>
              </div>
            </button>
          </div>
        </div>

        {/* Duration + Presets */}
        <div className="flex flex-wrap items-center justify-between gap-4">
          <div className="flex items-center gap-2">
            <span className="font-mono-hud text-[11px] text-slate-400 uppercase">Duration:</span>
            {DURATIONS.map((dur) => (
              <button
                key={dur}
                type="button"
                onClick={() => setDuration(dur)}
                className={`px-3 py-1.5 rounded-lg border font-mono-hud text-xs cursor-pointer transition-colors ${
                  duration === dur
                    ? 'bg-cyan-400/20 border-cyan-400 text-cyan-200'
                    : 'bg-[#0D1527] border-slate-700 text-slate-400 hover:border-slate-500'
                }`}
              >
                {dur}
              </button>
            ))}
          </div>

          <div className="flex flex-wrap gap-2">
            {VIDEO_PRESETS.map((preset) => (
              <button
                key={preset.label}
                type="button"
                onClick={() => {
                  setPrompt(preset.prompt);
                  setAspectRatio(preset.aspectRatio);
                  setDuration(preset.duration);
                }}
                className="px-3 py-1.5 rounded-lg bg-[#0D1527] border border-slate-700 hover:border-cyan-400/60 font-mono-hud text-[11px] text-slate-200 cursor-pointer transition-colors"
              >
                {preset.label}
              </button>
            ))}
          </div>
        </div>

        <form onSubmit={handleGenerate} className="space-y-3">
          <div>
            <label className="block font-mono-hud text-[11px] text-cyan-300 uppercase mb-1.5">
              Text-to-Video Prompt (Subject, Camera Movement, Lighting, Atmosphere)
            </label>
            <textarea
              rows={3}
              value={prompt}
              onChange={(e) => setPrompt(e.target.value)}
              placeholder="Describe what happens, camera framing, lighting, and motion..."
              className="w-full bg-[#040812] border border-slate-700 focus:border-cyan-400 rounded-xl p-3 text-sm text-slate-100 placeholder-slate-500 focus:outline-none"
            />
          </div>

          {statusMessage && isGenerating && (
            <div className="font-mono-hud text-xs text-cyan-200 bg-cyan-500/10 border border-cyan-500/30 rounded-xl px-3.5 py-2.5 flex items-center gap-2">
              <Loader2 className="w-4 h-4 animate-spin text-cyan-400" />
              <span>{statusMessage}</span>
            </div>
          )}

          {error && (
            <p className="font-mono-hud text-xs text-rose-400 bg-rose-500/10 border border-rose-500/30 rounded-xl px-3.5 py-2.5">
              {error}
            </p>
          )}

          <div className="flex justify-end">
            <button
              type="submit"
              disabled={!prompt.trim() || isGenerating || connectionState !== 'online'}
              className="px-5 py-3 rounded-xl bg-cyan-400 hover:bg-cyan-300 disabled:opacity-45 text-[#02040A] font-display text-xs font-bold tracking-wider flex items-center gap-2 cursor-pointer transition-colors"
            >
              {isGenerating ? (
                <>
                  <Loader2 className="w-4 h-4 animate-spin" />
                  <span>RENDERING ({aspectRatio})...</span>
                </>
              ) : (
                <>
                  <Sparkles className="w-4 h-4" />
                  <span>GENERATE VIDEO ({aspectRatio})</span>
                </>
              )}
            </button>
          </div>
        </form>
      </div>

      {/* Active Video Preview + Conversational Multi-Turn Edit */}
      {activeVideo && activeUrl && (
        <div className="glass-panel rounded-2xl p-5 space-y-4 border border-cyan-500/35">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="min-w-0">
              <p className="font-display text-sm font-semibold text-slate-100 truncate">
                {activeVideo.title}
              </p>
              <p className="font-mono-hud text-[11px] text-cyan-300">
                {activeVideo.model} • {activeVideo.aspectRatio} • {activeVideo.duration}
                {activeVideo.interactionId ? ` • ID: ${activeVideo.interactionId}` : ''}
              </p>
            </div>

            <button
              type="button"
              onClick={() => handleDownloadVideo(activeVideo)}
              className="px-3.5 py-2 rounded-lg bg-[#0D1527] border border-slate-700 hover:border-cyan-400 text-cyan-300 font-mono-hud text-xs flex items-center gap-1.5 cursor-pointer"
            >
              <Download className="w-4 h-4" />
              <span>DOWNLOAD MP4</span>
            </button>
          </div>

          <div className="flex justify-center">
            <div
              className={
                activeVideo.aspectRatio === '9:16'
                  ? 'w-full max-w-[300px] aspect-[9/16] rounded-xl overflow-hidden border border-slate-800 bg-black'
                  : 'w-full max-w-4xl aspect-video rounded-xl overflow-hidden border border-slate-800 bg-black'
              }
            >
              <video
                key={activeVideo.id}
                src={activeUrl}
                controls
                autoPlay
                loop
                playsInline
                className="w-full h-full object-contain bg-black"
              />
            </div>
          </div>

          {activeVideo.notes && (
            <div className="rounded-xl bg-[#040812] border border-slate-800 p-3 text-xs text-slate-300">
              {activeVideo.notes}
            </div>
          )}

          {activeVideo.interactionId && (
            <form onSubmit={handleFollowUpEdit} className="pt-2 border-t border-slate-800/80 space-y-2">
              <label className="block font-mono-hud text-[11px] text-cyan-300 uppercase">
                Refine Selected Video (Multi-Turn Interaction Edit)
              </label>
              <div className="flex flex-col sm:flex-row gap-2">
                <input
                  type="text"
                  value={editPrompt}
                  onChange={(e) => setEditPrompt(e.target.value)}
                  placeholder="e.g., Add golden hour sunlight and gentle rain droplets on the lens"
                  className="flex-1 bg-[#040812] border border-slate-700 focus:border-cyan-400 rounded-xl px-3.5 py-2.5 text-sm text-slate-100 placeholder-slate-500 focus:outline-none"
                />
                <button
                  type="submit"
                  disabled={!editPrompt.trim() || isGenerating || connectionState !== 'online'}
                  className="px-4 py-2.5 rounded-xl bg-violet-500/20 hover:bg-violet-500/30 border border-violet-400/50 disabled:opacity-45 text-violet-200 font-display text-xs font-semibold flex items-center justify-center gap-1.5 cursor-pointer"
                >
                  <Wand2 className="w-4 h-4" />
                  <span>REFINE CLIP</span>
                </button>
              </div>
            </form>
          )}
        </div>
      )}

      {/* Session Video Library */}
      {videos.length > 0 && (
        <div className="space-y-2.5">
          <h3 className="font-mono-hud text-xs font-semibold text-slate-400 tracking-widest">
            SESSION VIDEOS ({videos.length})
          </h3>
          <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
            {videos.map((video) => {
              const isCurrent = activeVideo?.id === video.id;
              return (
                <div
                  key={video.id}
                  onClick={() => setSelectedVideoId(video.id)}
                  className={`glass-panel rounded-xl p-4 flex items-center justify-between gap-3 border cursor-pointer transition-colors ${
                    isCurrent ? 'border-cyan-400/60' : 'border-slate-800 hover:border-slate-600'
                  }`}
                >
                  <div className="min-w-0">
                    <p className="text-sm font-semibold text-slate-100 truncate">{video.title}</p>
                    <p className="font-mono-hud text-[10px] text-slate-400 mt-0.5">
                      {video.aspectRatio} • {video.duration} • {video.model} •{' '}
                      {new Date(video.createdAt).toLocaleTimeString()}
                    </p>
                  </div>

                  <div className="flex items-center gap-1.5 shrink-0">
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        handleDownloadVideo(video);
                      }}
                      aria-label="Download generated video"
                      className="p-2 rounded-lg bg-[#0D1527] border border-slate-700 hover:border-cyan-400 text-cyan-300 cursor-pointer"
                    >
                      <Download className="w-4 h-4" />
                    </button>
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        onDeleteVideo(video.id);
                      }}
                      aria-label="Delete generated video"
                      className="p-2 rounded-lg bg-[#0D1527] border border-slate-700 hover:border-rose-400 text-slate-400 hover:text-rose-400 cursor-pointer"
                    >
                      <Trash2 className="w-4 h-4" />
                    </button>
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      )}
    </div>
  );
};
