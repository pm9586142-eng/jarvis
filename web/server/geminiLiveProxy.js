import { WebSocketServer } from 'ws';

/**
 * AM AI Live Voice WebSocket Proxy.
 * Never returns mocked AI text or fake audio chunks: handles heartbeat and
 * barge-in interrupt signals, and reports honestly when no upstream real-time
 * duplex voice session is attached so clients use /api/ai/chat + /api/tts (Laila).
 */
export function setupGeminiLiveProxy(server) {
  const wss = new WebSocketServer({ noServer: true });

  server.on('upgrade', (request, socket, head) => {
    const pathname = new URL(request.url, `http://${request.headers.host}`).pathname;
    if (pathname === '/api/gemini/live/ws') {
      wss.handleUpgrade(request, socket, head, (ws) => {
        wss.emit('connection', ws, request);
      });
    }
  });

  wss.on('connection', (ws) => {
    ws.send(JSON.stringify({
      type: 'connection_established',
      mode: 'control_and_interrupt',
      upstreamLiveConfigured: false,
      recommendedPipeline: {
        chat: '/api/ai/chat',
        tts: '/api/tts',
      },
      message: 'Connected to AM AI Live Voice Control Proxy. Use /api/ai/chat and /api/tts for real responses and Laila voice playback.',
      timestamp: new Date().toISOString(),
    }));

    ws.on('message', (message) => {
      try {
        const data = JSON.parse(message.toString());
        const msgType = String(data?.type || '').toLowerCase();

        if (msgType === 'ping') {
          ws.send(JSON.stringify({ type: 'pong', timestamp: new Date().toISOString() }));
          return;
        }
        if (msgType === 'barge_in' || msgType === 'interrupt' || msgType === 'stop') {
          ws.send(JSON.stringify({
            type: 'interrupted',
            reason: 'user_barge_in',
            timestamp: new Date().toISOString(),
          }));
          return;
        }
        if (msgType === 'session_init') {
          ws.send(JSON.stringify({
            type: 'session_status',
            upstreamLiveConfigured: false,
            fallbackPipeline: 'speech_recognition_plus_http_ai_plus_elevenlabs_laila',
            timestamp: new Date().toISOString(),
          }));
          return;
        }
        if (msgType === 'audio_chunk' || msgType === 'text_input') {
          ws.send(JSON.stringify({
            type: 'proxy_unavailable',
            code: 'UPSTREAM_LIVE_NOT_CONFIGURED',
            error: 'Direct duplex Gemini Live streaming is not configured on this server. Route input through /api/ai/chat and /api/tts (Laila voice).',
            timestamp: new Date().toISOString(),
          }));
          return;
        }
        ws.send(JSON.stringify({
          type: 'error',
          code: 'UNSUPPORTED_MESSAGE_TYPE',
          error: `Unsupported live proxy message type '${msgType || 'unknown'}'.`,
          timestamp: new Date().toISOString(),
        }));
      } catch {
        ws.send(JSON.stringify({
          type: 'error',
          code: 'INVALID_JSON',
          error: 'Invalid JSON message.',
          timestamp: new Date().toISOString(),
        }));
      }
    });
  });

  return wss;
}
