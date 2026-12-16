/** Web Crypto integrity helpers shared by browser-local records and Worker adapters.
 * SHA-256 detects accidental/local record changes. HMAC-SHA-256 is reserved for
 * server-authenticated records and requires a private server-side secret.
 */
const integrityEncoder = new TextEncoder();

export function canonicalJson(value) {
  if (value === null || typeof value === 'string' || typeof value === 'boolean') return JSON.stringify(value);
  if (typeof value === 'number' && Number.isFinite(value)) return JSON.stringify(value);
  if (Array.isArray(value)) return `[${value.map(canonicalJson).join(',')}]`;
  if (value && typeof value === 'object' && (Object.getPrototypeOf(value) === Object.prototype || Object.getPrototypeOf(value) === null)) {
    const keys = Object.keys(value).sort();
    if (keys.some(key => ['__proto__', 'prototype', 'constructor'].includes(key))) throw new Error('NON_JSON_DATA');
    return `{${keys.map(key => `${JSON.stringify(key)}:${canonicalJson(value[key])}`).join(',')}}`;
  }
  throw new Error('NON_JSON_DATA');
}

function toHex(bytes) {
  return Array.from(new Uint8Array(bytes), byte => byte.toString(16).padStart(2, '0')).join('');
}

function fromHex(value) {
  if (typeof value !== 'string' || !/^(?:[a-f0-9]{2})+$/i.test(value)) throw new Error('INVALID_HEX_DIGEST');
  const bytes = new Uint8Array(value.length / 2);
  for (let i = 0; i < bytes.length; i += 1) bytes[i] = Number.parseInt(value.slice(i * 2, i * 2 + 2), 16);
  return bytes;
}

export async function sha256Hex(value, cryptoImpl = globalThis.crypto) {
  if (!cryptoImpl?.subtle?.digest) throw new Error('WEBCRYPTO_SHA256_UNAVAILABLE');
  const text = typeof value === 'string' ? value : canonicalJson(value);
  return toHex(await cryptoImpl.subtle.digest('SHA-256', integrityEncoder.encode(text)));
}

export async function sealSha256Record(kind, id, payload, cryptoImpl = globalThis.crypto) {
  if (typeof kind !== 'string' || !kind || typeof id !== 'string' || !id) throw new Error('INVALID_INTEGRITY_IDENTITY');
  const digest = await sha256Hex({ schema: 'nexus-local-integrity-0.30', kind, id, payload }, cryptoImpl);
  return { schema: 'nexus-local-integrity-0.30', algorithm: 'SHA-256', kind, id, digest };
}

export async function verifySha256Record(record, kind, id, payload, cryptoImpl = globalThis.crypto) {
  if (!record || record.schema !== 'nexus-local-integrity-0.30' || record.algorithm !== 'SHA-256' || record.kind !== kind || record.id !== id || typeof record.digest !== 'string') return false;
  try {
    const expected = await sha256Hex({ schema: record.schema, kind, id, payload }, cryptoImpl);
    const a = fromHex(record.digest);
    const b = fromHex(expected);
    if (a.length !== b.length) return false;
    let difference = 0;
    for (let index = 0; index < a.length; index += 1) difference |= a[index] ^ b[index];
    return difference === 0;
  } catch { return false; }
}

export async function hmacSha256Hex(value, secret, cryptoImpl = globalThis.crypto) {
  if (!cryptoImpl?.subtle?.importKey || !cryptoImpl?.subtle?.sign) throw new Error('WEBCRYPTO_HMAC_UNAVAILABLE');
  if (typeof secret !== 'string' || integrityEncoder.encode(secret).byteLength < 32) throw new Error('CHECKPOINT_HMAC_SECRET_MISSING_OR_WEAK');
  const key = await cryptoImpl.subtle.importKey('raw', integrityEncoder.encode(secret), { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']);
  return toHex(await cryptoImpl.subtle.sign('HMAC', key, integrityEncoder.encode(typeof value === 'string' ? value : canonicalJson(value))));
}

export async function verifyHmacSha256(value, signature, secret, cryptoImpl = globalThis.crypto) {
  if (typeof signature !== 'string') return false;
  try {
    const expected = await hmacSha256Hex(value, secret, cryptoImpl);
    const a = fromHex(signature);
    const b = fromHex(expected);
    if (a.length !== b.length) return false;
    let difference = 0;
    for (let index = 0; index < a.length; index += 1) difference |= a[index] ^ b[index];
    return difference === 0;
  } catch { return false; }
}
