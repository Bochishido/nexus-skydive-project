import { OriginEgressProxy } from './origin-egress-proxy.mjs';

const DEFAULTS = Object.freeze({
  viewport: { width: 1280, height: 800 },
  timeoutMs: 5_000,
  maxCandidates: 800,
  maxTargets: 160,
});

const TARGET_SELECTOR = [
  'button', 'a[href]', 'input:not([type="hidden"])', 'textarea', 'select',
  '[role="button"]', '[role="link"]', '[role="checkbox"]', '[role="radio"]',
  '[role="switch"]', '[role="tab"]', '[role="menuitem"]', '[contenteditable="true"]',
  '[tabindex]:not([tabindex="-1"])',
].join(',');

const KEY_NAMES = Object.freeze({
  ENTER: 'Enter', TAB: 'Tab', ESC: 'Escape', ESCAPE: 'Escape',
  BACKSPACE: 'Backspace', DELETE: 'Delete', SPACE: 'Space',
  ARROWUP: 'ArrowUp', ARROWDOWN: 'ArrowDown', ARROWLEFT: 'ArrowLeft', ARROWRIGHT: 'ArrowRight',
  HOME: 'Home', END: 'End', PAGEUP: 'PageUp', PAGEDOWN: 'PageDown',
});

function abortIfNeeded(signal) {
  if (signal?.aborted) throw new Error('SESSION_ABORTED');
}

function exactHttpsOrigin(value) {
  try {
    const url = new URL(value);
    return url.protocol === 'https:' && !url.username && !url.password && url.origin === value && url.pathname === '/' && !url.search && !url.hash;
  } catch {
    return false;
  }
}

function labelIsSensitive({ type, autocomplete, name, label }) {
  const text = `${autocomplete ?? ''} ${name ?? ''} ${label ?? ''}`.toLowerCase();
  return type === 'password' || /current-password|new-password|one-time-code|cc-number|cc-csc|cc-exp/.test(text) ||
    /password|passcode|one.time|verification code|security code|card number|cvv|cvc/.test(text);
}

function roleFor({ tag, role, type }) {
  if (role) return role;
  if (tag === 'button') return 'button';
  if (tag === 'a') return 'link';
  if (tag === 'input' && ['button', 'submit', 'image', 'reset'].includes(type)) return 'button';
  if (tag === 'input') return 'textbox';
  if (tag === 'textarea') return 'textbox';
  if (tag === 'select') return 'combobox';
  return 'element';
}

function safeDescriptor(raw) {
  if (!raw || typeof raw !== 'object') throw new Error('PLAYWRIGHT_TARGET_PROTOCOL_ERROR');
  const tag = String(raw.tag ?? '').toLowerCase();
  if (!/^[a-z][a-z0-9-]{0,31}$/.test(tag)) throw new Error('PLAYWRIGHT_TARGET_PROTOCOL_ERROR');
  const type = typeof raw.type === 'string' ? raw.type.toLowerCase().slice(0, 40) : '';
  const autocomplete = typeof raw.autocomplete === 'string' ? raw.autocomplete.slice(0, 80) : '';
  const name = typeof raw.name === 'string' ? raw.name.trim().slice(0, 200) : '';
  const role = roleFor({ tag, type, role: typeof raw.role === 'string' ? raw.role.slice(0, 40) : '' });
  const href = typeof raw.href === 'string' ? raw.href.slice(0, 500) : '';
  const formAction = typeof raw.formAction === 'string' ? raw.formAction.slice(0, 500) : '';
  return Object.freeze({
    tag,
    role,
    name,
    type,
    href,
    formAction,
    autocomplete,
    sensitive: labelIsSensitive({ type, autocomplete, name, label: raw.label }),
    consequence: formAction || ['submit', 'image', 'reset'].includes(type) ? 'form_submission' : '',
  });
}

function descriptorMatches(a, b) {
  return a.tag === b.tag && a.role === b.role && a.name === b.name && a.type === b.type && a.href === b.href && a.formAction === b.formAction && a.autocomplete === b.autocomplete;
}

function targetFromDescriptor(id, descriptor) {
  return {
    id,
    kind: 'element',
    role: descriptor.role,
    name: descriptor.name,
    sensitive: descriptor.sensitive,
    consequence: descriptor.consequence,
  };
}

/**
 * Playwright-backed browser surface driver.
 *
 * The supplied Browser must be a dedicated automation browser instance. The
 * driver always creates a new, non-persistent BrowserContext and never accepts
 * storageState, a persistent profile, cookies, or an existing user context.
 *
 * The allowlist is both the top-level navigation allowlist and the outbound
 * HTTP(S) origin allowlist. Sites that depend on third-party CDNs/APIs must have
 * those exact origins explicitly added to the user's approved scope.
 */
export class PlaywrightBrowserDriver {
  #browser;
  #browserFactory;
  #startUrlForSession;
  #now;
  #viewport;
  #timeoutMs;
  #maxCandidates;
  #maxTargets;
  #sessions = new Map();
  #networkIsolationCheck;
  #proxyFactory;

  constructor({ browser = null, browserFactory = null, startUrlForSession, networkIsolationCheck = null, proxyFactory = ({ allowlist }) => new OriginEgressProxy({ allowlist }), now = () => Date.now(), viewport = DEFAULTS.viewport, timeoutMs = DEFAULTS.timeoutMs, maxCandidates = DEFAULTS.maxCandidates, maxTargets = DEFAULTS.maxTargets } = {}) {
    if ((!browser || typeof browser.newContext !== 'function') && typeof browserFactory !== 'function') throw new TypeError('A dedicated Playwright Browser instance or isolated browserFactory is required.');
    if (browserFactory !== null && typeof browserFactory !== 'function') throw new TypeError('browserFactory must be a function.');
    if (typeof startUrlForSession !== 'function') throw new TypeError('startUrlForSession must return a user-approved URL inside the session allowlist.');
    if (typeof networkIsolationCheck !== 'function' && typeof browserFactory !== 'function') throw new TypeError('A verified OS-level network isolation check is required.');
    if (typeof proxyFactory !== 'function') throw new TypeError('proxyFactory must be a function.');
    if (typeof now !== 'function') throw new TypeError('now must be a function.');
    if (!viewport || !Number.isSafeInteger(viewport.width) || !Number.isSafeInteger(viewport.height) || viewport.width < 320 || viewport.height < 240 || viewport.width > 4096 || viewport.height > 4096) throw new TypeError('viewport dimensions are invalid.');
    if (!Number.isSafeInteger(timeoutMs) || timeoutMs < 100 || timeoutMs > 30_000) throw new TypeError('timeoutMs must be 100–30000.');
    if (!Number.isSafeInteger(maxCandidates) || maxCandidates < 1 || maxCandidates > 5_000) throw new TypeError('maxCandidates must be 1–5000.');
    if (!Number.isSafeInteger(maxTargets) || maxTargets < 1 || maxTargets > 500 || maxTargets > maxCandidates) throw new TypeError('maxTargets must be 1–500 and no greater than maxCandidates.');
    this.#browser = browser;
    this.#browserFactory = browserFactory;
    this.#startUrlForSession = startUrlForSession;
    this.#networkIsolationCheck = networkIsolationCheck;
    this.#proxyFactory = proxyFactory;
    this.#now = now;
    this.#viewport = Object.freeze({ ...viewport });
    this.#timeoutMs = timeoutMs;
    this.#maxCandidates = maxCandidates;
    this.#maxTargets = maxTargets;
  }

  async openSession({ sessionId, allowlist, signal }) {
    abortIfNeeded(signal);
    if (this.#sessions.has(sessionId)) throw new Error('PLAYWRIGHT_SESSION_EXISTS');
    if (!Array.isArray(allowlist) || allowlist.length < 1 || allowlist.some((origin) => !exactHttpsOrigin(origin))) throw new Error('PLAYWRIGHT_INVALID_ALLOWLIST');
    const allowed = new Set(allowlist);
    const startUrl = await this.#startUrlForSession({ sessionId, allowlist: [...allowlist] });
    abortIfNeeded(signal);
    let parsed;
    try { parsed = new URL(startUrl); } catch { throw new Error('PLAYWRIGHT_INVALID_START_URL'); }
    if (parsed.protocol !== 'https:' || parsed.username || parsed.password || !allowed.has(parsed.origin)) throw new Error('PLAYWRIGHT_START_URL_OUT_OF_SCOPE');

    // Playwright route handlers are not invoked on every redirect hop. The
    // per-session host proxy is therefore required, in addition to routes.
    // In isolated mode, the Browser itself is launched inside a fresh network
    // namespace and only the loopback CONNECT bridge can reach the host proxy.
    let isolatedSession = null;
    let browser = this.#browser;
    let egressProxy = null;
    let proxyConfig;
    let context;
    try {
      if (this.#browserFactory) {
        isolatedSession = await this.#browserFactory({ sessionId, allowlist: [...allowlist], signal });
        abortIfNeeded(signal);
        if (!isolatedSession || !isolatedSession.browser || typeof isolatedSession.browser.newContext !== 'function' || isolatedSession.networkIsolationVerified !== true || typeof isolatedSession.close !== 'function') throw new Error('PLAYWRIGHT_NETWORK_ISOLATION_REQUIRED');
        browser = isolatedSession.browser;
        proxyConfig = isolatedSession.proxyConfig;
      } else {
        const isolationVerified = await this.#networkIsolationCheck({ sessionId, allowlist: [...allowlist], signal });
        abortIfNeeded(signal);
        if (isolationVerified !== true) throw new Error('PLAYWRIGHT_NETWORK_ISOLATION_REQUIRED');
        egressProxy = this.#proxyFactory({ allowlist: [...allowlist], sessionId });
        if (!egressProxy || typeof egressProxy.start !== 'function' || typeof egressProxy.close !== 'function') throw new Error('PLAYWRIGHT_EGRESS_PROXY_REQUIRED');
        proxyConfig = await egressProxy.start();
      }
      abortIfNeeded(signal);
      const validServer = proxyConfig && typeof proxyConfig === 'object' && typeof proxyConfig.server === 'string' && /^http:\/\/127\.0\.0\.1:\d{1,5}$/.test(proxyConfig.server);
      const socketBridge = proxyConfig?.transport === 'linux-netns-private-uds' && proxyConfig.username === undefined && proxyConfig.password === undefined;
      const authenticatedLoopback = typeof proxyConfig?.username === 'string' && proxyConfig.username.length >= 16 && typeof proxyConfig?.password === 'string' && proxyConfig.password.length >= 32;
      if (!validServer || (!socketBridge && !authenticatedLoopback)) throw new Error('PLAYWRIGHT_INVALID_EGRESS_PROXY_ENDPOINT');
      context = await browser.newContext({
        acceptDownloads: false,
        serviceWorkers: 'block',
        viewport: this.#viewport,
        permissions: [],
        proxy: { server: proxyConfig.server, ...(authenticatedLoopback ? { username: proxyConfig.username, password: proxyConfig.password } : {}), bypass: '<-loopback>' },
      });
      await context.route('**/*', async (route) => {
        const requestUrl = route.request().url();
        let request;
        try { request = new URL(requestUrl); } catch { await route.abort('blockedbyclient'); return; }
        if (request.protocol !== 'https:' || !allowed.has(request.origin)) {
          return await route.abort('blockedbyclient');
        }
        return await route.continue();
      });
      if (typeof context.routeWebSocket !== 'function') throw new Error('PLAYWRIGHT_WEBSOCKET_ROUTING_REQUIRED');
      await context.routeWebSocket('**/*', async (socket) => {
        await socket.close({ code: 1008, reason: 'WebSocket traffic is disabled in this bounded prototype.' });
      });
      const page = await context.newPage();
      context.on('page', (popup) => {
        if (popup !== page) void popup.close().catch(() => undefined);
      });
      page.on('framenavigated', (frame) => {
        if (frame !== page.mainFrame()) return;
        let destination;
        try { destination = new URL(frame.url()); } catch { void page.close().catch(() => undefined); return; }
        if (destination.protocol !== 'https:' || !allowed.has(destination.origin)) void page.close().catch(() => undefined);
      });
      await page.goto(startUrl, { waitUntil: 'domcontentloaded', timeout: this.#timeoutMs });
      abortIfNeeded(signal);
      const current = new URL(page.url());
      if (current.protocol !== 'https:' || !allowed.has(current.origin)) throw new Error('PLAYWRIGHT_START_REDIRECT_OUT_OF_SCOPE');
      this.#sessions.set(sessionId, {
        context,
        page,
        allowed,
        egressProxy,
        isolatedSession,
        sequence: 0,
        targets: new Map(),
        signal,
      });
    } catch (error) {
      try { await context?.close(); } catch { /* preserve first failure */ }
      try { if (isolatedSession) await isolatedSession.close(); else await egressProxy?.close(); } catch { /* preserve first failure */ }
      throw error;
    }
  }

  async getContext({ sessionId, signal }) {
    const session = this.#get(sessionId);
    abortIfNeeded(signal ?? session.signal);
    let url;
    try { url = new URL(session.page.url()); } catch { return { origin: 'invalid:' }; }
    return { origin: url.origin };
  }

  async observe({ sessionId, signal }) {
    const session = this.#get(sessionId);
    abortIfNeeded(signal ?? session.signal);
    const url = new URL(session.page.url());
    if (url.protocol !== 'https:' || !session.allowed.has(url.origin)) throw new Error('PLAYWRIGHT_CURRENT_ORIGIN_OUT_OF_SCOPE');
    const sequence = session.sequence + 1;
    const collection = session.page.locator(TARGET_SELECTOR);
    const count = Math.min(await collection.count(), this.#maxCandidates);
    const targets = [];
    const targetIndex = new Map();
    for (let index = 0; index < count && targets.length < this.#maxTargets; index += 1) {
      abortIfNeeded(signal ?? session.signal);
      const locator = collection.nth(index);
      if (!(await locator.isVisible().catch(() => false))) continue;
      const descriptor = safeDescriptor(await locator.evaluate((element) => {
        const tag = element.tagName.toLowerCase();
        const associatedLabels = element.labels ? Array.from(element.labels).map((item) => item.innerText).join(' ') : '';
        const name = element.getAttribute('aria-label') || associatedLabels || element.getAttribute('placeholder') || element.getAttribute('title') ||
          (['button', 'a', 'summary'].includes(tag) || element.getAttribute('role') ? (element.innerText || element.textContent || '') : '');
        const parent = element.parentElement;
        const nth = parent ? Array.prototype.indexOf.call(parent.children, element) + 1 : 1;
        const selector = parent ? `${tag}:nth-child(${nth})` : tag;
        const parts = [selector];
        let current = parent;
        while (current && current.tagName.toLowerCase() !== 'body' && current.parentElement) {
          const parentIndex = Array.prototype.indexOf.call(current.parentElement.children, current) + 1;
          parts.unshift(`${current.tagName.toLowerCase()}:nth-child(${parentIndex})`);
          current = current.parentElement;
        }
        const cssPath = `body > ${parts.join(' > ')}`;
        return {
          tag,
          role: element.getAttribute('role') || '',
          name: String(name).replace(/\\s+/g, ' ').trim().slice(0, 200),
          type: element.getAttribute('type') || '',
          autocomplete: element.getAttribute('autocomplete') || '',
          label: associatedLabels,
          href: element.getAttribute('href') || '',
          formAction: element.formAction || element.form?.action || '',
          cssPath,
        };
      }));
      if (!descriptor.name && descriptor.role === 'element') continue;
      const id = `pw-${sequence}-${targets.length + 1}`;
      targets.push(targetFromDescriptor(id, descriptor));
      targetIndex.set(id, Object.freeze({ selector: await locator.evaluate((element) => {
        const tag = element.tagName.toLowerCase();
        const parts = [];
        let current = element;
        while (current && current.tagName && current.tagName.toLowerCase() !== 'body' && current.parentElement) {
          const position = Array.prototype.indexOf.call(current.parentElement.children, current) + 1;
          parts.unshift(`${current.tagName.toLowerCase()}:nth-child(${position})`);
          current = current.parentElement;
        }
        return `body > ${parts.join(' > ')}`;
      }), descriptor }));
    }
    session.sequence = sequence;
    session.targets = targetIndex;
    return {
      sequence,
      observedAt: this.#now(),
      origin: url.origin,
      width: this.#viewport.width,
      height: this.#viewport.height,
      targets,
      hasUntrustedContent: true,
    };
  }

  async execute({ sessionId, action, target, signal }) {
    const session = this.#get(sessionId);
    abortIfNeeded(signal ?? session.signal);
    const current = new URL(session.page.url());
    if (current.protocol !== 'https:' || !session.allowed.has(current.origin)) throw new Error('PLAYWRIGHT_CURRENT_ORIGIN_OUT_OF_SCOPE');
    let locator;
    if (action.targetId) {
      const saved = session.targets.get(action.targetId);
      if (!saved) throw new Error('PLAYWRIGHT_TARGET_NOT_OBSERVED');
      locator = session.page.locator(saved.selector);
      if (await locator.count() !== 1 || !(await locator.isVisible()) || !(await locator.isEnabled())) throw new Error('PLAYWRIGHT_TARGET_NOT_UNIQUE_VISIBLE_ENABLED');
      const currentDescriptor = safeDescriptor(await locator.evaluate((element) => {
        const tag = element.tagName.toLowerCase();
        const labels = element.labels ? Array.from(element.labels).map((item) => item.innerText).join(' ') : '';
        const name = element.getAttribute('aria-label') || labels || element.getAttribute('placeholder') || element.getAttribute('title') ||
          (['button', 'a', 'summary'].includes(tag) || element.getAttribute('role') ? (element.innerText || element.textContent || '') : '');
        return { tag, role: element.getAttribute('role') || '', name: String(name).replace(/\\s+/g, ' ').trim().slice(0, 200), type: element.getAttribute('type') || '', autocomplete: element.getAttribute('autocomplete') || '', label: labels, href: element.getAttribute('href') || '', formAction: element.formAction || element.form?.action || '' };
      }));
      if (!descriptorMatches(saved.descriptor, currentDescriptor)) throw new Error('PLAYWRIGHT_TARGET_IDENTITY_CHANGED');
      if (action.type === 'type' && currentDescriptor.sensitive) throw new Error('USER_INPUT_REQUIRED_FOR_SENSITIVE_FIELD');
    }

    abortIfNeeded(signal ?? session.signal);
    switch (action.type) {
      case 'click': {
        for (const rawUrl of [session.targets.get(action.targetId)?.descriptor?.href, session.targets.get(action.targetId)?.descriptor?.formAction].filter(Boolean)) {
          let destination;
          try { destination = new URL(rawUrl, session.page.url()); } catch { throw new Error('PLAYWRIGHT_CLICK_URL_INVALID'); }
          if (destination.protocol !== 'https:' || destination.username || destination.password || !session.allowed.has(destination.origin)) throw new Error('PLAYWRIGHT_CLICK_OUT_OF_SCOPE');
        }
        await locator.click({ timeout: this.#timeoutMs });
        break;
      }
      case 'type':
        if (!['input', 'textarea'].includes(savedTag(session, action.targetId, target))) {
          const editable = await locator.getAttribute('contenteditable');
          if (editable !== 'true') throw new Error('PLAYWRIGHT_TARGET_NOT_TEXT_INPUT');
        }
        await locator.fill(action.text, { timeout: this.#timeoutMs });
        break;
      case 'keypress': {
        const modifiers = (action.modifiers ?? []).map((item) => ({ CTRL: 'Control', ALT: 'Alt', SHIFT: 'Shift', META: 'Meta' })[item]);
        const key = KEY_NAMES[action.key];
        if (!key) throw new Error('PLAYWRIGHT_KEY_NOT_ALLOWED');
        await session.page.keyboard.press([...modifiers, key].join('+'), { timeout: this.#timeoutMs });
        break;
      }
      case 'scroll': {
        if (locator) {
          await locator.scrollIntoViewIfNeeded({ timeout: this.#timeoutMs });
          const bounds = await locator.boundingBox();
          if (bounds) await session.page.mouse.move(bounds.x + bounds.width / 2, bounds.y + bounds.height / 2);
        }
        const horizontal = action.direction === 'left' ? -action.delta : action.direction === 'right' ? action.delta : 0;
        const vertical = action.direction === 'up' ? -action.delta : action.direction === 'down' ? action.delta : 0;
        await session.page.mouse.wheel(horizontal, vertical);
        break;
      }
      case 'navigate': {
        let destination;
        try { destination = new URL(action.url); } catch { throw new Error('PLAYWRIGHT_NAVIGATION_INVALID'); }
        if (destination.protocol !== 'https:' || destination.username || destination.password || !session.allowed.has(destination.origin)) throw new Error('PLAYWRIGHT_NAVIGATION_OUT_OF_SCOPE');
        await session.page.goto(destination.href, { waitUntil: 'domcontentloaded', timeout: this.#timeoutMs });
        break;
      }
      case 'back':
        await session.page.goBack({ waitUntil: 'domcontentloaded', timeout: this.#timeoutMs });
        break;
      default:
        throw new Error('PLAYWRIGHT_ACTION_NOT_SUPPORTED');
    }
    abortIfNeeded(signal ?? session.signal);
    const after = new URL(session.page.url());
    if (after.protocol !== 'https:' || !session.allowed.has(after.origin)) throw new Error('PLAYWRIGHT_ACTION_LEFT_ALLOWED_ORIGINS');
    return { status: 'completed', evidence: { driver: 'playwright', verified: false, stateChanged: true } };
  }

  async closeSession({ sessionId }) {
    const session = this.#sessions.get(sessionId);
    if (!session) return;
    this.#sessions.delete(sessionId);
    try {
      await session.context.close();
    } finally {
      try { if (session.isolatedSession) await session.isolatedSession.close(); else await session.egressProxy?.close(); } finally { session.targets.clear(); }
    }
  }

  #get(sessionId) {
    const session = this.#sessions.get(sessionId);
    if (!session) throw new Error('PLAYWRIGHT_SESSION_NOT_FOUND');
    return session;
  }
}

function savedTag(session, targetId, publicTarget) {
  // The gateway's public target contains only a bounded role/name descriptor.
  // The driver retains the authoritative DOM tag privately for type validation.
  const saved = session.targets.get(targetId);
  const tag = saved?.descriptor?.tag;
  return tag ?? (publicTarget?.role === 'textbox' ? 'input' : '');
}
