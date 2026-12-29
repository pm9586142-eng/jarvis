import test from 'node:test';
import assert from 'node:assert/strict';
import zlib from 'node:zlib';
import { extractTextFromXlsxBuffer, parseDocumentPayload } from '../server/documentParser.js';

function crc32(buf) {
  let c = 0xffffffff;
  for (const byte of buf) {
    c ^= byte;
    for (let i = 0; i < 8; i += 1) {
      c = (c >>> 1) ^ (0xedb88320 & -(c & 1));
    }
  }
  return (c ^ 0xffffffff) >>> 0;
}

function buildMinimalZip(entries) {
  const localParts = [];
  const centralParts = [];
  let offset = 0;

  for (const { name, content } of entries) {
    const nameBuf = Buffer.from(name, 'utf8');
    const rawBuf = Buffer.from(content, 'utf8');
    const compressed = zlib.deflateRawSync(rawBuf);
    const crc = crc32(rawBuf);

    const local = Buffer.alloc(30);
    local.writeUInt32LE(0x04034b50, 0);
    local.writeUInt16LE(20, 4);
    local.writeUInt16LE(8, 8);
    local.writeUInt32LE(crc, 14);
    local.writeUInt32LE(compressed.length, 18);
    local.writeUInt32LE(rawBuf.length, 22);
    local.writeUInt16LE(nameBuf.length, 26);
    localParts.push(local, nameBuf, compressed);

    const central = Buffer.alloc(46);
    central.writeUInt32LE(0x02014b50, 0);
    central.writeUInt16LE(20, 4);
    central.writeUInt16LE(20, 6);
    central.writeUInt16LE(8, 10);
    central.writeUInt32LE(crc, 16);
    central.writeUInt32LE(compressed.length, 20);
    central.writeUInt32LE(rawBuf.length, 24);
    central.writeUInt16LE(nameBuf.length, 28);
    central.writeUInt32LE(offset, 42);
    centralParts.push(central, nameBuf);

    offset += local.length + nameBuf.length + compressed.length;
  }

  const centralBuf = Buffer.concat(centralParts);
  const eocd = Buffer.alloc(22);
  eocd.writeUInt32LE(0x06054b50, 0);
  eocd.writeUInt16LE(entries.length, 8);
  eocd.writeUInt16LE(entries.length, 10);
  eocd.writeUInt32LE(centralBuf.length, 12);
  eocd.writeUInt32LE(offset, 16);

  return Buffer.concat([...localParts, centralBuf, eocd]);
}

test('extractTextFromXlsxBuffer extracts shared strings, inline strings, and numbers', () => {
  const xlsx = buildMinimalZip([
    {
      name: 'xl/sharedStrings.xml',
      content:
        '<?xml version="1.0"?><sst><si><t>Item</t></si><si><t>Budget</t></si><si><t>Cloud</t></si></sst>',
    },
    {
      name: 'xl/worksheets/sheet1.xml',
      content:
        '<?xml version="1.0"?><worksheet><sheetData>' +
        '<row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c></row>' +
        '<row r="2"><c r="A2" t="s"><v>2</v></c><c r="B2"><v>0</v></c></row>' +
        '<row r="3"><c r="A3" t="inlineStr"><is><t>Local &amp; Free</t></is></c><c r="B3"><v>42</v></c></row>' +
        '</sheetData></worksheet>',
    },
  ]);

  const text = extractTextFromXlsxBuffer(xlsx);
  assert.match(text, /\[SHEET1\]/);
  assert.match(text, /Item \| Budget/);
  assert.match(text, /Cloud \| 0/);
  assert.match(text, /Local & Free \| 42/);

  const parsed = parseDocumentPayload({
    fileName: 'budget.xlsx',
    mimeType: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
    fileBase64: xlsx.toString('base64'),
  });
  assert.equal(parsed.kind, 'xlsx');
  assert.ok(parsed.charCount > 0);
  assert.ok(parsed.wordCount >= 6);
});

test('parseDocumentPayload rejects XLSX buffer with no worksheets', () => {
  const broken = buildMinimalZip([{ name: 'docProps/app.xml', content: '<Properties/>' }]);
  assert.throws(
    () => parseDocumentPayload({ fileName: 'empty.xlsx', fileBase64: broken.toString('base64') }),
    /does not contain any worksheet/i
  );
});
