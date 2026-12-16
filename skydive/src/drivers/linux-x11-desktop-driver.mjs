import { execFile } from 'node:child_process';
import { lstat, mkdtemp, readFile, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { getuid } from 'node:process';
import { promisify } from 'node:util';
import { fileURLToPath } from 'node:url';
import path from 'node:path';

const execFileAsync = promisify(execFile);
const DEFAULT_HELPER = fileURLToPath(new URL('./x11-helper.py', import.meta.url));
const SAFE_APP_ID = /^[A-Za-z0-9._:-]{2,128}$/;
const KEY_NAMES = new Set(['ENTER', 'TAB', 'ESC', 'ESCAPE', 'BACKSPACE', 'DELETE', 'SPACE', 'ARROWUP', 'ARROWDOWN', 'ARROWLEFT', 'ARROWRIGHT', 'HOME', 'END', 'PAGEUP', 'PAGEDOWN']);

function abortIfNeeded(signal) {
  if (signal?.aborted) throw new Error('X11_SESSION_ABORTED');
}

function cleanTitle(value) {
  return String(value ?? '').replace(/[\u0000-\u001f\u007f]/g, ' ').replace(/\s+/g, ' ').trim().slice(0, 240);
}

/**
 * Linux X11 desktop adapter. It deliberately refuses text injection: this
 * surface has no trusted password/OTP/payment-field semantics. The host must
 * provide a real displayAccessCheck bound to the owner's consent and to a
 * dedicated X server/session. A shared user display is not a process sandbox.
 */
export class LinuxX11DesktopDriver {
  #display;
  #python;
  #xAuthority;
  #helperPath;
  #displayAccessCheck;
  #captureCommand;
  #sessions = new Map();
  #now;
  #commandTimeoutMs;

  constructor({ display = process.env.DISPLAY, xAuthority = process.env.XAUTHORITY, pythonExecutable = 'python3', helperPath = DEFAULT_HELPER,
    displayAccessCheck, captureCommand = 'scrot', now = () => Date.now(), commandTimeoutMs = 3_000 } = {}) {
    if (typeof display !== 'string' || !/^:[0-9]{1,4}(?:\.[0-9]{1,2})?$/.test(display)) throw new TypeError('A local X11 DISPLAY such as :99 is required.');
    if (typeof displayAccessCheck !== 'function') throw new TypeError('A consent-bound displayAccessCheck is required.');
    if (typeof pythonExecutable !== 'string' || pythonExecutable.length > 256 || typeof helperPath !== 'string' || helperPath.length > 2_048) throw new TypeError('Invalid X11 helper configuration.');
    if (typeof captureCommand !== 'string' || captureCommand.length > 256) throw new TypeError('Invalid screenshot command.');
    if (typeof now !== 'function' || !Number.isSafeInteger(commandTimeoutMs) || commandTimeoutMs < 100 || commandTimeoutMs > 15_000) throw new TypeError('Invalid X11 driver timing configuration.');
    this.#display = display;
    this.#xAuthority = typeof xAuthority === 'string' && xAuthority.length <= 2_048 ? xAuthority : undefined;
    this.#python = pythonExecutable;
    this.#helperPath = path.resolve(helperPath);
    this.#displayAccessCheck = displayAccessCheck;
    this.#captureCommand = captureCommand;
    this.#now = now;
    this.#commandTimeoutMs = commandTimeoutMs;
  }

  async #call(session, request, signal) {
    abortIfNeeded(signal ?? session?.signal);
    const payload = JSON.stringify({ ...request, allowlist: session ? [...session.allowed] : request.allowlist ?? [] });
    try {
      const { stdout } = await execFileAsync(this.#python, [this.#helperPath], {
        encoding: 'utf8',
        timeout: this.#commandTimeoutMs,
        maxBuffer: 128 * 1024,
        env: { ...process.env, DISPLAY: this.#display, ...(this.#xAuthority ? { XAUTHORITY: this.#xAuthority } : {}), NEXUS_X11_REQUEST: payload },
        signal: signal ?? session?.signal,
        windowsHide: true,
      });
      abortIfNeeded(signal ?? session?.signal);
      const response = JSON.parse(stdout.trim());
      if (response.ok !== true) throw new Error(response.error || 'X11_HELPER_FAILED');
      return response.result;
    } catch (error) {
      if (error?.name === 'AbortError' || (signal ?? session?.signal)?.aborted) throw new Error('X11_SESSION_ABORTED');
      if (error?.code === 'ETIMEDOUT') throw new Error('X11_OPERATION_TIMEOUT');
      if (typeof error?.stdout === 'string') {
        try { const response = JSON.parse(error.stdout.trim()); if (response?.ok === false && typeof response.error === 'string') throw new Error(response.error); } catch (parsedError) { if (parsedError?.message?.startsWith('X11_')) throw parsedError; }
      }
      if (error?.message?.startsWith('X11_')) throw error;
      throw new Error(`X11_HELPER_UNAVAILABLE: ${String(error?.stderr || error?.stdout || error?.message || 'unknown').trim().slice(0, 320)}`);
    }
  }

  async openSession({ sessionId, allowlist, consentScope, ownerId, signal }) {
    abortIfNeeded(signal);
    if (this.#sessions.has(sessionId)) throw new Error('X11_SESSION_EXISTS');
    if (!Array.isArray(allowlist) || allowlist.length < 1 || allowlist.length > 20 || allowlist.some((appId) => typeof appId !== 'string' || !SAFE_APP_ID.test(appId))) throw new Error('X11_INVALID_ALLOWLIST');
    const allowed = new Set(allowlist);
    const session = { allowed, targets: new Map(), sequence: 0, signal, ownerId, consentScope };
    await this.#assertDisplayAccess(sessionId, session, signal);
    const state = await this.#call(session, { op: 'inspect' }, signal);
    if (!allowed.has(state.activeClass)) throw new Error(`X11_ACTIVE_WINDOW_OUT_OF_SCOPE:${state.activeClass || '(none)'}`);
    this.#sessions.set(sessionId, session);
  }

  async #assertDisplayAccess(sessionId, session, signal) {
    abortIfNeeded(signal ?? session.signal);
    if (!this.#xAuthority) throw new Error('X11_XAUTHORITY_REQUIRED');
    let authority;
    try { authority = await lstat(this.#xAuthority); } catch { throw new Error('X11_XAUTHORITY_UNAVAILABLE'); }
    if (!authority.isFile() || authority.isSymbolicLink() || (typeof getuid === 'function' && authority.uid !== getuid()) || (authority.mode & 0o077) !== 0) throw new Error('X11_XAUTHORITY_NOT_PRIVATE');
    const accessGrant = await this.#displayAccessCheck({
      sessionId, ownerId: session.ownerId, consentScope: session.consentScope,
      display: this.#display, xAuthority: this.#xAuthority,
      allowlist: [...session.allowed], signal: signal ?? session.signal,
    });
    abortIfNeeded(signal ?? session.signal);
    if (accessGrant?.granted !== true || accessGrant?.dedicatedDisplay !== true) throw new Error('X11_DISPLAY_ACCESS_DENIED');
  }

  #get(sessionId) {
    const session = this.#sessions.get(sessionId);
    if (!session) throw new Error('X11_SESSION_NOT_FOUND');
    return session;
  }

  async getContext({ sessionId, signal }) {
    const session = this.#get(sessionId);
    await this.#assertDisplayAccess(sessionId, session, signal);
    const state = await this.#call(session, { op: 'inspect' }, signal);
    if (!session.allowed.has(state.activeClass)) throw new Error('X11_ACTIVE_WINDOW_OUT_OF_SCOPE');
    return { appId: state.activeClass };
  }

  async observe({ sessionId, signal }) {
    const session = this.#get(sessionId);
    await this.#assertDisplayAccess(sessionId, session, signal);
    const state = await this.#call(session, { op: 'inspect' }, signal);
    if (!session.allowed.has(state.activeClass)) throw new Error('X11_ACTIVE_WINDOW_OUT_OF_SCOPE');
    const sequence = session.sequence + 1;
    const targets = [];
    const targetIndex = new Map();
    for (const window of state.windows) {
      if (!session.allowed.has(window.class) || !Number.isSafeInteger(window.xid) || !window.title) continue;
      const id = `x11-${window.xid}`;
      targets.push({ id, kind: 'element', role: 'window', name: cleanTitle(window.title) });
      targetIndex.set(id, Object.freeze({ xid: window.xid, appId: window.class }));
      if (targets.length >= 100) break;
    }
    session.sequence = sequence;
    session.targets = targetIndex;
    return {
      sequence, observedAt: this.#now(), appId: state.activeClass,
      width: state.width, height: state.height, targets, hasUntrustedContent: true,
    };
  }

  async execute({ sessionId, action, target, signal }) {
    const session = this.#get(sessionId);
    await this.#assertDisplayAccess(sessionId, session, signal);
    abortIfNeeded(signal ?? session.signal);
    if (action.type === 'type') throw new Error('X11_TEXT_ENTRY_DISABLED: use direct user input; arbitrary desktop text may contain credentials.');
    let result;
    if (action.type === 'click') {
      const saved = session.targets.get(action.targetId);
      if (!saved || !target || target.id !== action.targetId) throw new Error('X11_TARGET_NOT_OBSERVED');
      if (!session.allowed.has(saved.appId)) throw new Error('X11_TARGET_OUT_OF_SCOPE');
      result = await this.#call(session, { op: 'click', xid: saved.xid, class: saved.appId }, signal);
    } else if (action.type === 'keypress') {
      if (!KEY_NAMES.has(action.key) || (action.modifiers ?? []).some((modifier) => !['CTRL', 'ALT', 'SHIFT', 'META'].includes(modifier))) throw new Error('X11_KEY_NOT_ALLOWED');
      result = await this.#call(session, { op: 'keypress', key: action.key, modifiers: action.modifiers ?? [] }, signal);
    } else if (action.type === 'scroll') {
      result = await this.#call(session, { op: 'scroll', direction: action.direction, delta: action.delta }, signal);
    } else if (action.type === 'back') {
      result = await this.#call(session, { op: 'back' }, signal);
    } else {
      throw new Error('X11_ACTION_NOT_SUPPORTED');
    }
    abortIfNeeded(signal ?? session.signal);
    return { status: 'completed', evidence: { driver: 'linux-x11', verified: result.dispatched === true } };
  }

  async captureScreenshot({ sessionId, signal }) {
    const session = this.#get(sessionId);
    await this.getContext({ sessionId, signal });
    abortIfNeeded(signal ?? session.signal);
    let directory;
    try {
      directory = await mkdtemp(path.join(tmpdir(), 'nexus-x11-shot-'));
      const file = path.join(directory, 'capture.png');
      await execFileAsync(this.#captureCommand, ['--overwrite', '--silent', file], {
        encoding: 'utf8', timeout: this.#commandTimeoutMs, maxBuffer: 128 * 1024,
        env: { ...process.env, DISPLAY: this.#display, ...(this.#xAuthority ? { XAUTHORITY: this.#xAuthority } : {}) }, signal: signal ?? session.signal,
      });
      abortIfNeeded(signal ?? session.signal);
      const bytes = await readFile(file);
      await this.getContext({ sessionId, signal });
      if (bytes.length < 24 || bytes.subarray(0, 8).toString('hex') !== '89504e470d0a1a0a') throw new Error('X11_SCREENSHOT_INVALID');
      const width = bytes.readUInt32BE(16);
      const height = bytes.readUInt32BE(20);
      if (width < 1 || height < 1 || width > 8192 || height > 8192 || bytes.length > 32 * 1024 * 1024) throw new Error('X11_SCREENSHOT_INVALID');
      return Object.freeze({ mimeType: 'image/png', width, height, bytes });
    } catch (error) {
      if (error?.name === 'AbortError' || (signal ?? session.signal)?.aborted) throw new Error('X11_SESSION_ABORTED');
      if (error?.message?.startsWith('X11_')) throw error;
      throw new Error(`X11_SCREENSHOT_FAILED: ${String(error?.message ?? 'unknown').slice(0, 160)}`);
    } finally {
      if (directory) await rm(directory, { recursive: true, force: true });
    }
  }

  async closeSession({ sessionId }) {
    this.#sessions.delete(sessionId);
  }
}
