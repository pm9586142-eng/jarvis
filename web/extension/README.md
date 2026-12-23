# AM AI Browser Agent Bridge (Chrome MV3 Extension)

This unpacked Manifest V3 Chrome extension lets the AM AI Web **Browser Agent Control Center** observe and interact with **explicitly user-authorized** browser tabs.

## Security Guarantees

- **Strict origin + session-nonce relay** (`bridge.js`) limited to AM AI web origins.
- **Explicit per-domain allowlist**: AM AI cannot read or click any website until you authorize that domain in the extension popup.
- **Zero credential/cookie access**: Never reads `document.cookie`, `localStorage`, browser history, or password/OTP/CVV input values.
- **Hard safety blocks**: Refuses automated input into password, OTP, 2FA, or card fields and strips prompt-injection text.
- **Emergency Stop**: Click the popup's red **Emergency Stop** button at any time to immediately cancel active agent actions.

## Install Locally (Chrome / Edge / Brave)

1. Open `chrome://extensions` in your browser.
2. Enable **Developer mode** (top-right toggle).
3. Click **Load unpacked**.
4. Select the `web/extension` folder from this repository.
5. Refresh the AM AI Web app — the **Browser Agent Control Center** inside the Automation view will switch from `DISCONNECTED` to `EXTENSION CONNECTED`.

## Authorize a Website

1. Open the tab you want AM AI to assist with (for example, `https://en.wikipedia.org`).
2. Click the **AM AI Browser Agent** extension icon in Chrome's toolbar.
3. Click **Authorize `<domain>`** and approve the Chrome host permission prompt if shown.
4. Switch back to AM AI Web and run a task or click **Observe Active Tab**.

## Update After Editing

After modifying any file in `web/extension/`, return to `chrome://extensions`, click the **Reload** icon on **AM AI Browser Agent Bridge**, and refresh your open AM AI tab.
