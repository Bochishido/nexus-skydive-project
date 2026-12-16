import {
  createCipheriv,
  createDecipheriv,
  createPrivateKey,
  createPublicKey,
  generateKeyPairSync,
  randomBytes,
  scrypt as scryptCallback,
} from 'node:crypto';
import { constants as fsConstants } from 'node:fs';
import { lstat, mkdir, open, link, unlink } from 'node:fs/promises';
import { dirname, basename, join } from 'node:path';
import { promisify } from 'node:util';

const scrypt = promisify(scryptCallback);
const FORMAT = 'nexus-device-identity';
const VERSION = 1;
const AAD = Buffer.from(`${FORMAT}:v${VERSION}`, 'utf8');
const KEY_BYTES = 32;
const SALT_BYTES = 16;
const IV_BYTES = 12;
const MAX_FILE_BYTES = 16 * 1024;
const SCRYPT = Object.freeze({ N: 32_768, r: 8, p: 1, maxmem: 64 * 1024 * 1024 });
const DEVICE_ID = /^[A-Za-z0-9._:-]{8,128}$/;

function fail(code, message) {
  const error = new Error(message);
  error.name = 'DeviceIdentityVaultError';
  error.code = code;
  throw error;
}

function validatePassphrase(passphrase) {
  if (typeof passphrase !== 'string' && !Buffer.isBuffer(passphrase)) {
    fail('VAULT_PASSPHRASE_REQUIRED', 'A passphrase string or Buffer is required.');
  }
  const value = Buffer.from(passphrase);
  if (value.length < 16 || value.length > 4_096) {
    value.fill(0);
    fail('VAULT_PASSPHRASE_INVALID', 'Passphrase must contain 16–4096 UTF-8 bytes.');
  }
  return value;
}

function validateIdentity({ deviceId, deviceName }) {
  if (typeof deviceId !== 'string' || !DEVICE_ID.test(deviceId)) fail('VAULT_DEVICE_ID_INVALID', 'deviceId must contain 8–128 safe characters.');
  if (typeof deviceName !== 'string' || deviceName.trim().length < 1 || deviceName.length > 120) fail('VAULT_DEVICE_NAME_INVALID', 'deviceName must contain 1–120 characters.');
}

async function deriveKey(passphrase, salt) {
  return scrypt(passphrase, salt, KEY_BYTES, SCRYPT);
}

async function assertPrivateDirectory(directory) {
  const info = await lstat(directory);
  if (!info.isDirectory() || info.isSymbolicLink()) fail('VAULT_DIRECTORY_UNSAFE', 'Vault parent must be a real directory, not a symlink.');
  if (typeof process.getuid === 'function' && info.uid !== process.getuid()) fail('VAULT_DIRECTORY_OWNER_INVALID', 'Vault parent directory must be owned by the current user.');
  if ((info.mode & 0o077) !== 0) fail('VAULT_DIRECTORY_PERMISSIONS_INVALID', 'Vault parent directory must not grant group or other access (use mode 0700).');
}

async function ensurePrivateDirectory(directory) {
  await mkdir(directory, { recursive: true, mode: 0o700 });
  await assertPrivateDirectory(directory);
}

async function readSecureFile(path) {
  let before;
  try { before = await lstat(path); } catch (error) {
    if (error?.code === 'ENOENT') fail('VAULT_NOT_FOUND', 'Device identity vault does not exist.');
    throw error;
  }
  if (before.isSymbolicLink() || !before.isFile()) fail('VAULT_FILE_UNSAFE', 'Vault must be a regular file, not a symlink or special file.');
  if (before.nlink !== 1) fail('VAULT_FILE_LINKED', 'Vault file must not have additional hard links.');
  if (typeof process.getuid === 'function' && before.uid !== process.getuid()) fail('VAULT_FILE_OWNER_INVALID', 'Vault file must be owned by the current user.');
  if ((before.mode & 0o077) !== 0) fail('VAULT_FILE_PERMISSIONS_INVALID', 'Vault file must not grant group or other access (use mode 0600).');
  if (before.size < 1 || before.size > MAX_FILE_BYTES) fail('VAULT_FILE_SIZE_INVALID', 'Vault file size is invalid.');

  const noFollow = fsConstants.O_NOFOLLOW ?? 0;
  const handle = await open(path, fsConstants.O_RDONLY | noFollow);
  try {
    const after = await handle.stat();
    if (!after.isFile() || after.dev !== before.dev || after.ino !== before.ino || after.nlink !== 1) {
      fail('VAULT_FILE_CHANGED', 'Vault file changed while it was being opened.');
    }
    if (after.size < 1 || after.size > MAX_FILE_BYTES) fail('VAULT_FILE_SIZE_INVALID', 'Vault file size is invalid.');
    return await handle.readFile();
  } finally {
    await handle.close();
  }
}

function parseEnvelope(bytes) {
  let value;
  try { value = JSON.parse(bytes.toString('utf8')); } catch { fail('VAULT_FORMAT_INVALID', 'Vault envelope is not valid JSON.'); }
  if (!value || typeof value !== 'object' || Array.isArray(value)
      || value.format !== FORMAT || value.version !== VERSION
      || value.kdf !== 'scrypt' || value.cipher !== 'aes-256-gcm'
      || value.N !== SCRYPT.N || value.r !== SCRYPT.r || value.p !== SCRYPT.p
      || typeof value.salt !== 'string' || typeof value.iv !== 'string'
      || typeof value.ciphertext !== 'string' || typeof value.tag !== 'string'
      || Object.keys(value).length !== 11) {
    fail('VAULT_FORMAT_INVALID', 'Vault envelope fields or version are unsupported.');
  }
  const decoded = {
    salt: Buffer.from(value.salt, 'base64url'),
    iv: Buffer.from(value.iv, 'base64url'),
    ciphertext: Buffer.from(value.ciphertext, 'base64url'),
    tag: Buffer.from(value.tag, 'base64url'),
  };
  const base64url = /^[A-Za-z0-9_-]+$/;
  if (![value.salt, value.iv, value.ciphertext, value.tag].every((part) => base64url.test(part))
      || decoded.salt.length !== SALT_BYTES || decoded.iv.length !== IV_BYTES || decoded.tag.length !== 16
      || decoded.ciphertext.length < 64 || decoded.ciphertext.length > 8_192) {
    fail('VAULT_FORMAT_INVALID', 'Vault cryptographic fields have invalid lengths.');
  }
  return decoded;
}

async function decryptIdentity(bytes, passphrase) {
  const envelope = parseEnvelope(bytes);
  const pass = validatePassphrase(passphrase);
  let key;
  try {
    key = await deriveKey(pass, envelope.salt);
    const decipher = createDecipheriv('aes-256-gcm', key, envelope.iv);
    decipher.setAAD(AAD);
    decipher.setAuthTag(envelope.tag);
    const plaintext = Buffer.concat([decipher.update(envelope.ciphertext), decipher.final()]);
    try {
      const payload = JSON.parse(plaintext.toString('utf8'));
      if (!payload || typeof payload !== 'object' || Array.isArray(payload)
          || Object.keys(payload).sort().join(',') !== 'createdAt,deviceId,deviceName,privateKeyDer,publicKeyDer'
          || !Number.isSafeInteger(payload.createdAt)
          || typeof payload.privateKeyDer !== 'string' || typeof payload.publicKeyDer !== 'string') {
        fail('VAULT_PAYLOAD_INVALID', 'Decrypted identity payload is invalid.');
      }
      validateIdentity(payload);
      const privateKey = createPrivateKey({ key: Buffer.from(payload.privateKeyDer, 'base64url'), format: 'der', type: 'pkcs8' });
      const publicKey = createPublicKey({ key: Buffer.from(payload.publicKeyDer, 'base64url'), format: 'der', type: 'spki' });
      if (privateKey.asymmetricKeyType !== 'ed25519' || publicKey.asymmetricKeyType !== 'ed25519') fail('VAULT_KEY_TYPE_INVALID', 'Vault identity keys must be Ed25519.');
      const derivedPublic = createPublicKey(privateKey).export({ format: 'der', type: 'spki' });
      const storedPublic = publicKey.export({ format: 'der', type: 'spki' });
      if (!derivedPublic.equals(storedPublic)) fail('VAULT_KEY_MISMATCH', 'Stored public and private keys do not match.');
      return Object.freeze({
        deviceId: payload.deviceId,
        deviceName: payload.deviceName,
        createdAt: payload.createdAt,
        keyPair: Object.freeze({ privateKey, publicKey }),
      });
    } finally {
      plaintext.fill(0);
    }
  } catch (error) {
    if (error?.code?.startsWith('VAULT_')) throw error;
    fail('VAULT_DECRYPT_FAILED', 'Vault authentication failed; the passphrase or stored data is incorrect.');
  } finally {
    pass.fill(0);
    key?.fill(0);
  }
}

async function encryptIdentity(identity, passphrase) {
  const pass = validatePassphrase(passphrase);
  const salt = randomBytes(SALT_BYTES);
  const iv = randomBytes(IV_BYTES);
  let key;
  const privateDer = identity.keyPair.privateKey.export({ format: 'der', type: 'pkcs8' });
  const publicDer = identity.keyPair.publicKey.export({ format: 'der', type: 'spki' });
  const plaintext = Buffer.from(JSON.stringify({
    deviceId: identity.deviceId,
    deviceName: identity.deviceName,
    createdAt: identity.createdAt,
    privateKeyDer: privateDer.toString('base64url'),
    publicKeyDer: publicDer.toString('base64url'),
  }), 'utf8');
  try {
    key = await deriveKey(pass, salt);
    const cipher = createCipheriv('aes-256-gcm', key, iv);
    cipher.setAAD(AAD);
    const ciphertext = Buffer.concat([cipher.update(plaintext), cipher.final()]);
    return Buffer.from(JSON.stringify({
      format: FORMAT,
      version: VERSION,
      kdf: 'scrypt',
      N: SCRYPT.N,
      r: SCRYPT.r,
      p: SCRYPT.p,
      cipher: 'aes-256-gcm',
      salt: salt.toString('base64url'),
      iv: iv.toString('base64url'),
      ciphertext: ciphertext.toString('base64url'),
      tag: cipher.getAuthTag().toString('base64url'),
    }), 'utf8');
  } finally {
    pass.fill(0);
    key?.fill(0);
    plaintext.fill(0);
    privateDer.fill(0);
  }
}

export class DeviceIdentityVault {
  static async create({ path, deviceId, deviceName = 'NEXUS Skydive device', passphrase } = {}) {
    if (typeof path !== 'string' || path.trim().length === 0 || basename(path) === '.' || basename(path) === '..') fail('VAULT_PATH_INVALID', 'A valid vault file path is required.');
    validateIdentity({ deviceId, deviceName });
    const directory = dirname(path);
    await ensurePrivateDirectory(directory);
    const pair = generateKeyPairSync('ed25519');
    const identity = { deviceId, deviceName: deviceName.trim(), createdAt: Date.now(), keyPair: pair };
    const envelope = await encryptIdentity(identity, passphrase);
    const temporary = join(directory, `.${basename(path)}.${process.pid}.${randomBytes(8).toString('hex')}.tmp`);
    let handle;
    try {
      handle = await open(temporary, 'wx', 0o600);
      await handle.writeFile(envelope);
      await handle.sync();
      await handle.close();
      handle = undefined;
      await link(temporary, path);
      await unlink(temporary);
      const directoryHandle = await open(directory, fsConstants.O_RDONLY);
      try { await directoryHandle.sync(); } finally { await directoryHandle.close(); }
      return Object.freeze(identity);
    } catch (error) {
      if (handle) await handle.close().catch(() => {});
      await unlink(temporary).catch(() => {});
      if (error?.code === 'EEXIST') fail('VAULT_ALREADY_EXISTS', 'Refusing to overwrite an existing device identity vault.');
      throw error;
    } finally {
      envelope.fill(0);
    }
  }

  static async load({ path, passphrase } = {}) {
    if (typeof path !== 'string' || path.trim().length === 0) fail('VAULT_PATH_INVALID', 'A valid vault file path is required.');
    await assertPrivateDirectory(dirname(path));
    const bytes = await readSecureFile(path);
    try { return await decryptIdentity(bytes, passphrase); }
    finally { bytes.fill(0); }
  }
}
