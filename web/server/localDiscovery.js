import dgram from 'node:dgram';
import os from 'node:os';

export const MDNS_MULTICAST_ADDR = '224.0.0.251';
export const MDNS_PORT = 5353;
export const AM_AI_MDNS_SERVICE_TYPE = '_amai._tcp.local';

/**
 * Enumerates active non-internal IPv4 LAN addresses suitable for same-Wi-Fi phone pairing.
 */
export function getLocalNetworkInfo({
  port = 8080,
  protocol = 'http',
  hostname = os.hostname(),
  networkInterfaces = os.networkInterfaces(),
} = {}) {
  const addresses = [];
  const safePort = Number(port) || 8080;

  for (const [ifaceName, entries] of Object.entries(networkInterfaces || {})) {
    if (!Array.isArray(entries)) continue;
    for (const info of entries) {
      const family = typeof info.family === 'string' ? info.family : info.family === 4 ? 'IPv4' : '';
      if (family !== 'IPv4' || info.internal) continue;
      if (!info.address || info.address.startsWith('169.254.')) continue;
      addresses.push({
        interfaceName: ifaceName,
        address: info.address,
        url: `${protocol}://${info.address}:${safePort}`,
      });
    }
  }

  // Prioritize common private LAN ranges (192.168.*, 10.*, 172.16-31.*)
  addresses.sort((a, b) => {
    const score = (ip) =>
      ip.startsWith('192.168.') ? 3 : ip.startsWith('10.') ? 2 : /^172\.(1[6-9]|2\d|3[01])\./.test(ip) ? 1 : 0;
    return score(b.address) - score(a.address);
  });

  const cleanHost = String(hostname || 'am-ai-host').replace(/[^a-zA-Z0-9-]/g, '-').replace(/^-+|-+$/g, '') || 'am-ai-host';

  return {
    hostname: cleanHost,
    mdnsHost: `${cleanHost}.local`,
    serviceType: AM_AI_MDNS_SERVICE_TYPE,
    port: safePort,
    addresses,
    primaryUrl: addresses[0]?.url || null,
  };
}

function encodeDnsName(name) {
  const parts = String(name || '')
    .replace(/\.$/, '')
    .split('.')
    .filter(Boolean);
  const chunks = [];
  for (const label of parts) {
    const buf = Buffer.from(label, 'utf8');
    const len = Math.min(63, buf.length);
    chunks.push(Buffer.from([len]), buf.subarray(0, len));
  }
  chunks.push(Buffer.from([0]));
  return Buffer.concat(chunks);
}

function writeResourceRecord({ name, type, cacheFlush = false, ttl = 120, rdata }) {
  const nameBuf = encodeDnsName(name);
  const header = Buffer.alloc(10);
  header.writeUInt16BE(type, 0);
  header.writeUInt16BE(cacheFlush ? 0x8001 : 0x0001, 2);
  header.writeUInt32BE(ttl, 4);
  header.writeUInt16BE(rdata.length, 8);
  return Buffer.concat([nameBuf, header, rdata]);
}

function ipv4ToBuffer(ip) {
  const octets = String(ip || '127.0.0.1')
    .split('.')
    .map((n) => Math.max(0, Math.min(255, Number(n) || 0)));
  if (octets.length !== 4) return Buffer.from([127, 0, 0, 1]);
  return Buffer.from(octets);
}

/**
 * Encodes a standard mDNS unsolicited / query-response packet containing PTR, SRV, TXT, and A records.
 */
export function buildMdnsResponsePacket({
  instanceLabel = 'AM AI Desktop',
  serviceType = AM_AI_MDNS_SERVICE_TYPE,
  mdnsHost = 'am-ai-host.local',
  ipAddress,
  port = 8080,
  txtPairs = ['app=amai', 'path=/api/health'],
} = {}) {
  const fullServiceName = `${instanceLabel}.${serviceType}`;
  const header = Buffer.alloc(12);
  header.writeUInt16BE(0, 0); // ID = 0 per RFC 6762
  header.writeUInt16BE(0x8400, 2); // Standard query response, authoritative
  header.writeUInt16BE(0, 4); // QDCOUNT
  header.writeUInt16BE(ipAddress ? 4 : 3, 6); // ANCOUNT
  header.writeUInt16BE(0, 8); // NSCOUNT
  header.writeUInt16BE(0, 10); // ARCOUNT

  // 1. PTR record (_amai._tcp.local -> <instance>._amai._tcp.local)
  const ptrRecord = writeResourceRecord({
    name: serviceType,
    type: 12,
    cacheFlush: false,
    rdata: encodeDnsName(fullServiceName),
  });

  // 2. SRV record (<instance>._amai._tcp.local -> port + mdnsHost)
  const srvPrefix = Buffer.alloc(6);
  srvPrefix.writeUInt16BE(0, 0); // priority
  srvPrefix.writeUInt16BE(0, 2); // weight
  srvPrefix.writeUInt16BE(Number(port) || 8080, 4);
  const srvRecord = writeResourceRecord({
    name: fullServiceName,
    type: 33,
    cacheFlush: true,
    rdata: Buffer.concat([srvPrefix, encodeDnsName(mdnsHost)]),
  });

  // 3. TXT record
  const txtChunks = txtPairs.map((pair) => {
    const b = Buffer.from(String(pair), 'utf8');
    const len = Math.min(255, b.length);
    return Buffer.concat([Buffer.from([len]), b.subarray(0, len)]);
  });
  const txtRecord = writeResourceRecord({
    name: fullServiceName,
    type: 16,
    cacheFlush: true,
    rdata: txtChunks.length ? Buffer.concat(txtChunks) : Buffer.from([0]),
  });

  const records = [header, ptrRecord, srvRecord, txtRecord];

  // 4. A record (mdnsHost -> IPv4)
  if (ipAddress) {
    records.push(
      writeResourceRecord({
        name: mdnsHost,
        type: 1,
        cacheFlush: true,
        rdata: ipv4ToBuffer(ipAddress),
      })
    );
  }

  return Buffer.concat(records);
}

/**
 * Lightweight zero-dependency mDNS responder so Android NsdManager on the same Wi-Fi LAN
 * automatically discovers this AM AI Web server without manual IP typing.
 */
export function createLocalMdnsAdvertiser({ port = 8080, instanceName = '', enabled = true } = {}) {
  let socket = null;
  let active = false;
  let announceTimer = null;

  function start() {
    if (!enabled || process.env.VERCEL || active) return false;
    const netInfo = getLocalNetworkInfo({ port });
    const primaryIp = netInfo.addresses[0]?.address;
    if (!primaryIp) return false;

    const cleanInstance = (instanceName || `AM AI (${netInfo.hostname})`).replace(/\./g, ' ').slice(0, 48);
    const packet = buildMdnsResponsePacket({
      instanceLabel: cleanInstance,
      serviceType: AM_AI_MDNS_SERVICE_TYPE,
      mdnsHost: netInfo.mdnsHost,
      ipAddress: primaryIp,
      port: netInfo.port,
      txtPairs: ['app=amai', `port=${netInfo.port}`, 'ver=1'],
    });

    try {
      const sock = dgram.createSocket({ type: 'udp4', reuseAddr: true });
      sock.on('error', () => {
        active = false;
      });
      sock.on('message', (msg) => {
        if (!active || msg.length < 12) return;
        const flags = msg.readUInt16BE(2);
        const isQuery = (flags & 0x8000) === 0;
        if (!isQuery) return;
        // Respond if query contains _amai or _services._dns-sd
        const ascii = msg.toString('utf8');
        if (ascii.includes('_amai') || ascii.includes('_dns-sd')) {
          sock.send(packet, 0, packet.length, MDNS_PORT, MDNS_MULTICAST_ADDR, () => {});
        }
      });

      sock.bind(MDNS_PORT, () => {
        try {
          sock.setMulticastTTL(255);
          sock.addMembership(MDNS_MULTICAST_ADDR);
          active = true;
          sock.send(packet, 0, packet.length, MDNS_PORT, MDNS_MULTICAST_ADDR, () => {});
          announceTimer = setInterval(() => {
            if (active) {
              sock.send(packet, 0, packet.length, MDNS_PORT, MDNS_MULTICAST_ADDR, () => {});
            }
          }, 30_000);
          announceTimer.unref?.();
        } catch {
          active = false;
        }
      });

      socket = sock;
      return true;
    } catch {
      active = false;
      return false;
    }
  }

  function stop() {
    active = false;
    if (announceTimer) {
      clearInterval(announceTimer);
      announceTimer = null;
    }
    if (socket) {
      try {
        socket.close();
      } catch {}
      socket = null;
    }
  }

  return {
    start,
    stop,
    isActive: () => active,
  };
}
