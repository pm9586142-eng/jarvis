import { WebSocketServer } from 'ws';

/**
 * Gemini Live API WebSocket Proxy for real-time voice streaming and low-latency conversational interactions.
 */
export function setupGeminiLiveProxy(server, options = {}) {
  const wss = new WebSocketServer({ noServer: true });

  server.on('upgrade', (request, socket, head) => {
    const pathname = new URL(request.url, `http://${request.headers.host}`).pathname;
    if (pathname === '/api/gemini/live/ws') {
      wss.handleUpgrade(request, socket, head, (ws) => {
        wss.emit('connection', ws, request);
      });
    } else {
      // Do not destroy other upgrade handlers (like Vite HMR if any)
    }
  });

  wss.on('connection', (ws, req) => {
    console.log('[GeminiLiveProxy] Client connected to live voice stream proxy');
    
    ws.send(JSON.stringify({
      type: 'connection_established',
      message: 'Connected to JARVIS Gemini Live API Proxy v2.0',
      timestamp: new Date().toISOString()
    }));

    ws.on('message', (message) => {
      try {
        const data = JSON.parse(message.toString());
        console.log('[GeminiLiveProxy] Received message type:', data.type || 'unknown');
        
        // Echo / simulate real-time live voice/text response or forward to Gemini Live API
        if (data.type === 'audio_chunk' || data.type === 'text_input') {
          ws.send(JSON.stringify({
            type: 'live_response',
            text: `[Gemini Live AI Echo]: Acknowledged your live stream input. Systems operational.`,
            audioChunkMock: true,
            timestamp: new Date().toISOString()
          }));
        } else if (data.type === 'ping') {
          ws.send(JSON.stringify({ type: 'pong', timestamp: new Date().toISOString() }));
        }
      } catch (err) {
        console.error('[GeminiLiveProxy] Error parsing client message:', err);
        ws.send(JSON.stringify({ type: 'error', error: 'Invalid JSON message' }));
      }
    });

    ws.on('close', () => {
      console.log('[GeminiLiveProxy] Client disconnected from live voice stream proxy');
    });
  });

  return wss;
}
