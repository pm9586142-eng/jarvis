import crypto from 'crypto';
import fs from 'fs';
import path from 'path';
import { Readable } from 'stream';

export const APK_MIME_TYPE = 'application/vnd.android.package-archive';
export const DEFAULT_PACKAGE_ID = 'com.aistudio.jarvis.hqyztx';
export const DEFAULT_APK_VERSION = '1.0';

const DEFAULT_TRUSTED_RELEASE_HOSTS = [
  'github.com',
  'objects.githubusercontent.com',
  'release-assets.githubusercontent.com',
  'vercel-storage.com',
];

export function isDebugApkName(target) {
  const clean = String(target || '').trim().toLowerCase();
  if (!clean) return false;
  const base = path.basename(clean.split('?')[0]);
  return /(?:^|[-_.])debug(?:[-_.]|$)/i.test(base);
}

function isPrivateOrLocalHostname(hostname) {
  const h = String(hostname || '').trim().toLowerCase().replace(/^\[|\]$/g, '');
  if (!h) return true;
  if (
    h === 'localhost' ||
    h === '127.0.0.1' ||
    h === '0.0.0.0' ||
    h === '::1' ||
    h === '::' ||
    h === 'metadata.google.internal' ||
    h.endsWith('.local') ||
    h.startsWith('169.254.') ||
    h.startsWith('fe80:')
  ) {
    return true;
  }
  const parts = h.split('.');
  if (parts.length === 4 && parts.every((p) => /^\d+$/.test(p) && Number(p) <= 255)) {
    const a = Number(parts[0]);
    const b = Number(parts[1]);
    if (a === 10 || a === 127 || a === 0) return true;
    if (a === 192 && b === 168) return true;
    if (a === 172 && b >= 16 && b <= 31) return true;
  }
  return false;
}

function matchesTrustedHost(hostname, allowedHosts) {
  const h = String(hostname || '').trim().toLowerCase();
  if (!h) return false;
  return allowedHosts.some((domain) => {
    const d = String(domain || '').trim().toLowerCase();
    if (!d) return false;
    return h === d || h.endsWith(`.${d}`);
  });
}

export function validateTrustedApkUrl(rawUrl, extraAllowedHosts = []) {
  const trimmed = String(rawUrl || '').trim();
  if (!trimmed) {
    return { ok: false, reason: 'No APK download URL configured.' };
  }
  let parsed;
  try {
    parsed = new URL(trimmed);
  } catch {
    return { ok: false, reason: 'Invalid APK download URL format.' };
  }
  if (parsed.protocol !== 'https:') {
    return { ok: false, reason: 'APK download URL must use HTTPS.' };
  }
  if (isPrivateOrLocalHostname(parsed.hostname)) {
    return { ok: false, reason: 'Blocked private or local hostname in APK URL.' };
  }
  if (isDebugApkName(parsed.pathname)) {
    return { ok: false, reason: 'Refusing to serve a debug APK on the release endpoint.' };
  }
  const allowedHosts = [
    ...DEFAULT_TRUSTED_RELEASE_HOSTS,
    ...extraAllowedHosts.filter(Boolean),
  ];
  if (!matchesTrustedHost(parsed.hostname, allowedHosts)) {
    return {
      ok: false,
      reason: `APK upstream host "${parsed.hostname}" is not in trusted release hosts.`,
    };
  }
  return { ok: true, url: parsed.toString(), hostname: parsed.hostname };
}

export function normalizeSha256(raw) {
  const clean = String(raw || '').trim().toLowerCase().replace(/^sha256:/, '');
  return /^[a-f0-9]{64}$/.test(clean) ? clean : null;
}

export function resolveReleaseFilename(version = DEFAULT_APK_VERSION) {
  const safeVer = String(version || DEFAULT_APK_VERSION)
    .trim()
    .replace(/[^A-Za-z0-9._-]/g, '') || DEFAULT_APK_VERSION;
  return `am-ai-v${safeVer}-release.apk`;
}

export function createApkDistributionService(options = {}) {
  const webRootDir = options.webRootDir || path.resolve(process.cwd());
  const fetchImpl = options.fetchImpl || globalThis.fetch;
  const cachedFileHashes = new Map();

  function getConfig() {
    const env = options.env || process.env;
    const version = String(options.apkVersion || env.AM_AI_APK_VERSION || DEFAULT_APK_VERSION).trim() || DEFAULT_APK_VERSION;
    const expectedSha256 = normalizeSha256(options.apkSha256 ?? env.AM_AI_APK_SHA256);
    const certSha256 = String(options.apkCertSha256 ?? env.AM_AI_APK_CERT_SHA256 ?? '')
      .trim()
      .toUpperCase() || null;
    const extraHostsRaw = String(options.apkAllowedHosts ?? env.AM_AI_APK_ALLOWED_HOSTS ?? '');
    const extraAllowedHosts = extraHostsRaw
      .split(',')
      .map((s) => s.trim().toLowerCase())
      .filter(Boolean);

    const explicitFilePath = String(options.apkFilePath ?? env.AM_AI_APK_FILE_PATH ?? '').trim();
    const defaultLocalPath = path.join(webRootDir, 'public', 'downloads', 'am-ai-release.apk');
    const candidateFilePath = explicitFilePath
      ? path.resolve(webRootDir, explicitFilePath)
      : defaultLocalPath;

    const rawApkUrl = String(options.apkUrl ?? env.AM_AI_APK_URL ?? '').trim();
    const deliveryMode = String(options.apkDeliveryMode ?? env.AM_AI_APK_DELIVERY_MODE ?? 'proxy')
      .trim()
      .toLowerCase();

    return {
      version,
      filename: resolveReleaseFilename(version),
      expectedSha256,
      certSha256,
      extraAllowedHosts,
      candidateFilePath,
      rawApkUrl,
      deliveryMode,
    };
  }

  function inspectLocalApk(filePath, expectedSha256) {
    if (!filePath || !fs.existsSync(filePath)) return null;
    if (isDebugApkName(filePath)) {
      return { ok: false, code: 'DEBUG_APK_BLOCKED', error: 'Refusing to serve a debug APK.' };
    }
    let stat;
    try {
      stat = fs.statSync(filePath);
    } catch {
      return null;
    }
    if (!stat.isFile() || stat.size < 1024) {
      return { ok: false, code: 'APK_CORRUPTED', error: 'Release APK binary is missing or incomplete.' };
    }

    // Verify APK ZIP magic header PK\x03\x04
    const fd = fs.openSync(filePath, 'r');
    const header = Buffer.alloc(4);
    try {
      fs.readSync(fd, header, 0, 4, 0);
    } finally {
      fs.closeSync(fd);
    }
    if (header[0] !== 0x50 || header[1] !== 0x4b || header[2] !== 0x03 || header[3] !== 0x04) {
      return { ok: false, code: 'APK_INVALID_ARCHIVE', error: 'Release APK failed ZIP signature check.' };
    }

    const cacheKey = `${filePath}:${stat.mtimeMs}:${stat.size}`;
    let sha256 = cachedFileHashes.get(cacheKey);
    if (!sha256) {
      const hash = crypto.createHash('sha256');
      hash.update(fs.readFileSync(filePath));
      sha256 = hash.digest('hex');
      cachedFileHashes.set(cacheKey, sha256);
    }

    if (expectedSha256 && sha256 !== expectedSha256) {
      return {
        ok: false,
        code: 'APK_INTEGRITY_MISMATCH',
        error: 'Release APK SHA-256 checksum does not match configured AM_AI_APK_SHA256.',
      };
    }

    return {
      ok: true,
      filePath,
      sizeBytes: stat.size,
      sha256,
    };
  }

  function getApkInfo() {
    const cfg = getConfig();
    const localInfo = inspectLocalApk(cfg.candidateFilePath, cfg.expectedSha256);
    if (localInfo?.ok) {
      return {
        ok: true,
        configured: true,
        available: true,
        mode: 'local_verified_file',
        packageId: DEFAULT_PACKAGE_ID,
        version: cfg.version,
        filename: cfg.filename,
        mimeType: APK_MIME_TYPE,
        sha256: localInfo.sha256,
        certSha256: cfg.certSha256,
        sizeBytes: localInfo.sizeBytes,
        debuggable: false,
        downloadPath: '/downloads/am-ai-release.apk',
        apiDownloadPath: '/api/apk/download',
      };
    }
    if (localInfo && !localInfo.ok) {
      return {
        ok: false,
        configured: true,
        available: false,
        mode: 'error',
        code: localInfo.code,
        error: localInfo.error,
        packageId: DEFAULT_PACKAGE_ID,
        version: cfg.version,
        filename: cfg.filename,
        mimeType: APK_MIME_TYPE,
        debuggable: false,
      };
    }

    if (cfg.rawApkUrl) {
      const urlCheck = validateTrustedApkUrl(cfg.rawApkUrl, cfg.extraAllowedHosts);
      if (!urlCheck.ok) {
        return {
          ok: false,
          configured: true,
          available: false,
          mode: 'invalid_url',
          code: 'INVALID_APK_URL',
          error: urlCheck.reason,
          packageId: DEFAULT_PACKAGE_ID,
          version: cfg.version,
          filename: cfg.filename,
          mimeType: APK_MIME_TYPE,
          debuggable: false,
        };
      }
      return {
        ok: true,
        configured: true,
        available: true,
        mode: 'https_release_upstream',
        packageId: DEFAULT_PACKAGE_ID,
        version: cfg.version,
        filename: cfg.filename,
        mimeType: APK_MIME_TYPE,
        sha256: cfg.expectedSha256,
        certSha256: cfg.certSha256,
        sizeBytes: null,
        debuggable: false,
        downloadPath: '/downloads/am-ai-release.apk',
        apiDownloadPath: '/api/apk/download',
        upstreamHost: urlCheck.hostname,
      };
    }

    return {
      ok: true,
      configured: false,
      available: false,
      mode: 'unconfigured',
      packageId: DEFAULT_PACKAGE_ID,
      version: cfg.version,
      filename: cfg.filename,
      mimeType: APK_MIME_TYPE,
      sha256: cfg.expectedSha256,
      certSha256: cfg.certSha256,
      sizeBytes: null,
      debuggable: false,
      downloadPath: '/downloads/am-ai-release.apk',
      apiDownloadPath: '/api/apk/download',
    };
  }

  async function fetchUpstreamFollowingSafeRedirects(initialUrl, extraAllowedHosts, maxHops = 3) {
    let currentUrl = initialUrl;
    for (let hop = 0; hop <= maxHops; hop++) {
      const check = validateTrustedApkUrl(currentUrl, extraAllowedHosts);
      if (!check.ok) {
        return { ok: false, status: 400, code: 'UNTRUSTED_REDIRECT', error: check.reason };
      }
      const resp = await fetchImpl(check.url, {
        method: 'GET',
        redirect: 'manual',
        headers: {
          Accept: `${APK_MIME_TYPE}, application/octet-stream`,
          'User-Agent': 'AM-AI-Release-Distribution/1.0',
        },
      });
      if (resp.status >= 300 && resp.status < 400) {
        const location = resp.headers.get('location');
        if (!location) {
          return { ok: false, status: 502, code: 'BAD_UPSTREAM_REDIRECT', error: 'Upstream returned redirect without Location header.' };
        }
        currentUrl = new URL(location, check.url).toString();
        continue;
      }
      if (!resp.ok || !resp.body) {
        return {
          ok: false,
          status: 502,
          code: 'UPSTREAM_APK_UNAVAILABLE',
          error: `Release asset server returned HTTP ${resp.status}.`,
        };
      }
      return { ok: true, resp };
    }
    return {
      ok: false,
      status: 502,
      code: 'TOO_MANY_REDIRECTS',
      error: 'Exceeded maximum safe redirect hops for release APK.',
    };
  }

  async function handleDownload(req, res) {
    const cfg = getConfig();
    const localInfo = inspectLocalApk(cfg.candidateFilePath, cfg.expectedSha256);

    if (localInfo && !localInfo.ok) {
      return res.status(500).json({ ok: false, code: localInfo.code, error: localInfo.error });
    }

    if (localInfo?.ok) {
      res.status(200);
      res.setHeader('Content-Type', APK_MIME_TYPE);
      res.setHeader('Content-Disposition', `attachment; filename="${cfg.filename}"`);
      res.setHeader('Content-Length', String(localInfo.sizeBytes));
      res.setHeader('X-Content-Type-Options', 'nosniff');
      res.setHeader('Cache-Control', 'public, max-age=300, no-transform');
      res.setHeader('ETag', `"${localInfo.sha256}"`);
      if (req.method === 'HEAD') {
        return res.end();
      }
      const stream = fs.createReadStream(localInfo.filePath);
      stream.on('error', (err) => {
        if (!res.headersSent) {
          res.status(500).json({ ok: false, code: 'APK_READ_ERROR', error: err.message });
        } else {
          res.destroy(err);
        }
      });
      return stream.pipe(res);
    }

    if (!cfg.rawApkUrl) {
      return res.status(404).json({
        ok: false,
        code: 'APK_NOT_CONFIGURED',
        error: 'Signed release APK is not configured on this server yet. Set AM_AI_APK_URL or deploy am-ai-release.apk.',
      });
    }

    const urlCheck = validateTrustedApkUrl(cfg.rawApkUrl, cfg.extraAllowedHosts);
    if (!urlCheck.ok) {
      return res.status(400).json({
        ok: false,
        code: 'INVALID_APK_URL',
        error: urlCheck.reason,
      });
    }

    try {
      const upstream = await fetchUpstreamFollowingSafeRedirects(urlCheck.url, cfg.extraAllowedHosts);
      if (!upstream.ok) {
        return res.status(upstream.status).json({
          ok: false,
          code: upstream.code,
          error: upstream.error,
        });
      }

      const upstreamRes = upstream.resp;
      const contentLen = upstreamRes.headers.get('content-length');
      res.status(200);
      res.setHeader('Content-Type', APK_MIME_TYPE);
      res.setHeader('Content-Disposition', `attachment; filename="${cfg.filename}"`);
      if (contentLen && /^\d+$/.test(contentLen)) {
        res.setHeader('Content-Length', contentLen);
      }
      res.setHeader('X-Content-Type-Options', 'nosniff');
      res.setHeader('Cache-Control', 'public, max-age=300, no-transform');

      if (req.method === 'HEAD') {
        try {
          await upstreamRes.body?.cancel?.();
        } catch {
          // ignore
        }
        return res.end();
      }

      const hash = crypto.createHash('sha256');
      let receivedBytes = 0;
      let checkedHeader = false;
      const nodeStream = Readable.fromWeb(upstreamRes.body);

      nodeStream.on('data', (chunk) => {
        const buf = Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk);
        if (!checkedHeader) {
          checkedHeader = true;
          if (buf.length < 4 || buf[0] !== 0x50 || buf[1] !== 0x4b || buf[2] !== 0x03 || buf[3] !== 0x04) {
            nodeStream.destroy(new Error('Upstream asset is not a valid APK/ZIP binary.'));
            return;
          }
        }
        receivedBytes += buf.length;
        hash.update(buf);
      });

      nodeStream.on('end', () => {
        const expectedLen = contentLen && /^\d+$/.test(contentLen) ? Number(contentLen) : null;
        if (expectedLen !== null && receivedBytes !== expectedLen) {
          res.destroy(new Error('Incomplete APK download stream detected.'));
          return;
        }
        if (cfg.expectedSha256 && hash.digest('hex') !== cfg.expectedSha256) {
          res.destroy(new Error('APK SHA-256 verification failed.'));
          return;
        }
        if (!res.writableEnded) res.end();
      });

      nodeStream.on('error', (err) => {
        if (!res.headersSent) {
          res.status(502).json({
            ok: false,
            code: 'APK_STREAM_FAILED',
            error: err?.message || 'Failed to stream release APK.',
          });
        } else {
          res.destroy(err);
        }
      });

      nodeStream.pipe(res, { end: false });
    } catch (err) {
      if (!res.headersSent) {
        return res.status(502).json({
          ok: false,
          code: 'APK_UPSTREAM_ERROR',
          error: err?.message || 'Failed to fetch release APK from upstream host.',
        });
      }
      res.destroy(err);
    }
  }

  return {
    getApkInfo,
    handleDownload,
  };
}
