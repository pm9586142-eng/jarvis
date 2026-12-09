/* AM AI Messages — Background Push Notification Service Worker */
self.addEventListener('install', () => {
  self.skipWaiting();
});

self.addEventListener('activate', (event) => {
  event.waitUntil(self.clients.claim());
});

self.addEventListener('push', (event) => {
  let payload = {};
  try {
    payload = event.data ? event.data.json() : {};
  } catch {
    payload = { notification: { title: 'AM AI Messages', body: event.data?.text() || 'New message' } };
  }

  const notif = payload.notification || {};
  const data = payload.data || {};
  const title = notif.title || data.senderName || 'AM AI Messages';
  const body = notif.body || 'New message received';
  const conversationId = data.conversationId || '';

  event.waitUntil(
    self.registration.showNotification(title, {
      body,
      icon: '/icons/am-icon.svg',
      badge: '/icons/am-icon.svg',
      tag: conversationId ? `am-msg-${conversationId}` : 'am-ai-messages',
      renotify: true,
      data: {
        url: '/messages',
        conversationId,
      },
    })
  );
});

self.addEventListener('notificationclick', (event) => {
  event.notification.close();
  const targetUrl = event.notification?.data?.url || '/messages';

  event.waitUntil(
    self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then((clientsArr) => {
      for (const client of clientsArr) {
        if ('focus' in client) {
          client.focus();
          client.postMessage({
            type: 'AM_AI_OPEN_CONVERSATION',
            conversationId: event.notification?.data?.conversationId || '',
          });
          return;
        }
      }
      if (self.clients.openWindow) {
        return self.clients.openWindow(targetUrl);
      }
      return undefined;
    })
  );
});
