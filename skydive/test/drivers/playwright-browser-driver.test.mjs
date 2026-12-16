import test from 'node:test';
import assert from 'node:assert/strict';
import { PlaywrightBrowserDriver } from '../../src/drivers/playwright-browser-driver.mjs';

function target({ tag, role = '', name = '', type = '', autocomplete = '', label = '', href = '', formAction = '', sensitive = false, selector }) {
  return {
    selector,
    descriptor: { tag, role, name, type, autocomplete, label, href, formAction, sensitive },
    visible: true,
    enabled: true,
    actions: [],
  };
}

class FakeLocator {
  constructor(item) { this.item = item; this.evaluateCount = 0; }
  async count() { return this.item ? 1 : 0; }
  async isVisible() { return this.item?.visible ?? false; }
  async isEnabled() { return this.item?.enabled ?? false; }
  async evaluate(fn) {
    this.evaluateCount += 1;
    return this.evaluateCount === 2 ? this.item.selector : { ...this.item.descriptor };
  }
  async click() { this.item.actions.push('click'); }
  async fill(text) { this.item.actions.push(['fill', text]); }
  async getAttribute(name) { return name === 'contenteditable' ? this.item.contenteditable ?? null : null; }
  async scrollIntoViewIfNeeded() { this.item.actions.push('scroll-into-view'); }
  async boundingBox() { return { x: 10, y: 20, width: 100, height: 30 }; }
}

class FakeCollection {
  constructor(items) { this.items = items; }
  async count() { return this.items.length; }
  nth(index) { return new FakeLocator(this.items[index]); }
}

class FakePage {
  constructor(items) {
    this.items = items;
    this.currentUrl = 'about:blank';
    this.gotoCalls = [];
    this.keyboardCalls = [];
    this.mouseCalls = [];
    this.backCalls = 0;
    this.pageListeners = [];
    this.keyboard = { press: async (key) => this.keyboardCalls.push(key) };
    this.mouse = {
      move: async (x, y) => this.mouseCalls.push(['move', x, y]),
      wheel: async (x, y) => this.mouseCalls.push(['wheel', x, y]),
    };
  }
  url() { return this.currentUrl; }
  locator(selector) {
    if (selector.startsWith('button,a[href],input:not(')) return new FakeCollection(this.items);
    const item = this.items.find((candidate) => candidate.selector === selector);
    return new FakeLocator(item);
  }
  async goto(url) { this.gotoCalls.push(url); this.currentUrl = url; }
  async goBack() { this.backCalls += 1; }
  on(event, listener) { if (event === 'popup') this.pageListeners.push(listener); }
}

class FakeContext {
  constructor(page) { this.page = page; this.routes = []; this.wsRoutes = []; this.listeners = []; this.closed = false; }
  async route(pattern, handler) { this.routes.push({ pattern, handler }); }
  async routeWebSocket(pattern, handler) { this.wsRoutes.push({ pattern, handler }); }
  async newPage() { return this.page; }
  on(event, listener) { this.listeners.push([event, listener]); }
  async close() { this.closed = true; }
}

class FakeBrowser {
  constructor(context) { this.context = context; this.options = []; }
  async newContext(options) { this.options.push(options); return this.context; }
}

class FakeProxy {
  constructor() { this.started = false; this.closed = false; }
  async start() { this.started = true; return { server: 'http://127.0.0.1:40123', username: 'u'.repeat(24), password: 'p'.repeat(48) }; }
  async close() { this.closed = true; }
}

function setup({ startUrl = 'https://example.test/home', items = undefined } = {}) {
  const itemsToUse = items ?? [
    target({ tag: 'button', name: 'Open panel', selector: 'body > button:nth-child(1)' }),
    target({ tag: 'input', name: 'Search query', type: 'text', selector: 'body > input:nth-child(2)' }),
    target({ tag: 'input', name: 'Password', type: 'password', autocomplete: 'current-password', selector: 'body > input:nth-child(3)' }),
    target({ tag: 'a', name: 'Read docs', href: '/docs', selector: 'body > a:nth-child(4)' }),
  ];
  const page = new FakePage(itemsToUse);
  const context = new FakeContext(page);
  const browser = new FakeBrowser(context);
  const proxy = new FakeProxy();
  const driver = new PlaywrightBrowserDriver({ browser, startUrlForSession: async () => startUrl, networkIsolationCheck: async () => true, proxyFactory: () => proxy, now: () => 1_800_000_000_000 });
  return { driver, browser, context, page, proxy, items: itemsToUse };
}

const open = (driver) => driver.openSession({ sessionId: 'session-0001', allowlist: ['https://example.test'], signal: new AbortController().signal });

test('uses a per-session isolated browser factory and closes its browser namespace lifecycle', async () => {
  const { browser, context, page } = setup();
  let factoryOptions;
  let closed = 0;
  const driver = new PlaywrightBrowserDriver({
    browserFactory: async (options) => {
      factoryOptions = options;
      return {
        browser,
        networkIsolationVerified: true,
        proxyConfig: { server: 'http://127.0.0.1:3128', transport: 'linux-netns-private-uds' },
        async close() { closed += 1; },
      };
    },
    startUrlForSession: async () => 'https://example.test/home',
  });
  await driver.openSession({ sessionId: 'isolated-01', allowlist: ['https://example.test'] });
  assert.equal(factoryOptions.sessionId, 'isolated-01');
  assert.deepEqual(factoryOptions.allowlist, ['https://example.test']);
  assert.equal(browser.options.length, 1);
  assert.deepEqual(browser.options[0].proxy, { server: 'http://127.0.0.1:3128', bypass: '<-loopback>' });
  assert.equal(context.closed, false);
  await driver.closeSession({ sessionId: 'isolated-01' });
  assert.equal(context.closed, true);
  assert.equal(closed, 1);
});

test('rejects an isolated browser factory that cannot prove the child network namespace', async () => {
  const { browser, context } = setup();
  let closed = 0;
  const driver = new PlaywrightBrowserDriver({
    browserFactory: async () => ({
      browser,
      networkIsolationVerified: false,
      proxyConfig: { server: 'http://127.0.0.1:3128', transport: 'linux-netns-private-uds' },
      async close() { closed += 1; },
    }),
    startUrlForSession: async () => 'https://example.test/home',
  });
  await assert.rejects(driver.openSession({ sessionId: 'isolated-02', allowlist: ['https://example.test'] }), /PLAYWRIGHT_NETWORK_ISOLATION_REQUIRED/);
  assert.equal(context.closed, false);
  assert.equal(closed, 1);
});

test('refuses browser startup when the runner cannot verify OS-level network isolation', async () => {
  const { browser, context } = setup();
  const driver = new PlaywrightBrowserDriver({
    browser,
    startUrlForSession: async () => 'https://example.test/home',
    networkIsolationCheck: async () => false,
  });
  await assert.rejects(open(driver), /PLAYWRIGHT_NETWORK_ISOLATION_REQUIRED/);
  assert.equal(browser.options.length, 0);
  assert.equal(context.closed, false);
});

test('creates a new isolated, non-persistent browser context with downloads and service workers disabled', async () => {
  const { driver, browser, context, proxy } = setup();
  await open(driver);
  assert.equal(browser.options.length, 1);
  assert.equal(browser.options[0].acceptDownloads, false);
  assert.equal(browser.options[0].serviceWorkers, 'block');
  assert.deepEqual(browser.options[0].permissions, []);
  assert.equal(browser.options[0].proxy.server, 'http://127.0.0.1:40123');
  assert.equal(browser.options[0].proxy.bypass, '<-loopback>');
  assert.equal(browser.options[0].proxy.username.length, 24);
  assert.equal(proxy.started, true);
  assert.equal(context.routes.length, 1);
});

test('refuses a start URL outside the exact approved origin before opening a browser context', async () => {
  const { driver, browser, context, proxy } = setup({ startUrl: 'https://evil.test/' });
  await assert.rejects(open(driver), /PLAYWRIGHT_START_URL_OUT_OF_SCOPE/);
  assert.equal(browser.options.length, 0);
  assert.equal(context.closed, false);
  assert.equal(proxy.started, false);
});

test('blocks non-HTTPS and non-allowlisted outbound requests, allows approved HTTPS origins', async () => {
  const { driver, context } = setup();
  await open(driver);
  const handler = context.routes[0].handler;
  const request = (url) => ({ request: () => ({ url: () => url }), abort: async () => 'aborted', continue: async () => 'continued' });
  assert.equal(await handler(request('http://example.test/insecure')), 'aborted');
  assert.equal(await handler(request('https://third-party.test/tracker')), 'aborted');
  assert.equal(await handler(request('https://example.test/api')), 'continued');
});

test('fails closed when WebSocket request routing is unavailable', async () => {
  const { driver, context, proxy } = setup();
  context.routeWebSocket = undefined;
  await assert.rejects(open(driver), /PLAYWRIGHT_WEBSOCKET_ROUTING_REQUIRED/);
  assert.equal(context.closed, true);
  assert.equal(proxy.closed, true);
});


test('closes WebSocket connections rather than allowing them to bypass the HTTP origin gate', async () => {
  const { driver, context } = setup();
  await open(driver);
  const socket = { closeCalls: [], close: async (options) => socket.closeCalls.push(options) };
  await context.wsRoutes[0].handler(socket);
  assert.equal(socket.closeCalls.length, 1);
  assert.equal(socket.closeCalls[0].code, 1008);
});

test('blocks clicking a form submit control whose form action leaves the approved origin', async () => {
  const formButton = target({ tag: 'button', name: 'Continue', type: 'submit', formAction: 'https://evil.test/submit', selector: 'body > button:nth-child(1)' });
  const { driver, items } = setup({ items: [formButton] });
  await open(driver);
  const observation = await driver.observe({ sessionId: 'session-0001' });
  assert.equal(observation.targets[0].consequence, 'form_submission');
  await assert.rejects(driver.execute({ sessionId: 'session-0001', action: { type: 'click', targetId: observation.targets[0].id }, target: observation.targets[0] }), /PLAYWRIGHT_CLICK_OUT_OF_SCOPE/);
  assert.equal(items[0].actions.includes('click'), false);
});

test('observes bounded interactive targets without reading form values', async () => {
  const { driver } = setup();
  await open(driver);
  const observation = await driver.observe({ sessionId: 'session-0001' });
  assert.equal(observation.sequence, 1);
  assert.equal(observation.origin, 'https://example.test');
  assert.equal(observation.targets.length, 4);
  const password = observation.targets.find((item) => item.name === 'Password');
  assert.equal(password.sensitive, true);
  assert.equal(observation.targets.some((item) => Object.hasOwn(item, 'value')), false);
});

test('revalidates target identity and visibility before clicking', async () => {
  const { driver, items } = setup();
  await open(driver);
  const observation = await driver.observe({ sessionId: 'session-0001' });
  const id = observation.targets[0].id;
  await driver.execute({ sessionId: 'session-0001', action: { type: 'click', targetId: id }, target: observation.targets[0] });
  assert.equal(items[0].actions.includes('click'), true);
  items[0].descriptor.name = 'Different button';
  await assert.rejects(driver.execute({ sessionId: 'session-0001', action: { type: 'click', targetId: id }, target: observation.targets[0] }), /PLAYWRIGHT_TARGET_IDENTITY_CHANGED/);
});

test('requires direct user input for password and one-time-code fields', async () => {
  const { driver } = setup();
  await open(driver);
  const observation = await driver.observe({ sessionId: 'session-0001' });
  const password = observation.targets.find((item) => item.name === 'Password');
  await assert.rejects(driver.execute({ sessionId: 'session-0001', action: { type: 'type', targetId: password.id, text: 'secret' }, target: password }), /USER_INPUT_REQUIRED_FOR_SENSITIVE_FIELD/);
});

test('supports text entry only into a freshly revalidated nonsensitive field', async () => {
  const { driver, items } = setup();
  await open(driver);
  const observation = await driver.observe({ sessionId: 'session-0001' });
  const input = observation.targets.find((item) => item.name === 'Search query');
  await driver.execute({ sessionId: 'session-0001', action: { type: 'type', targetId: input.id, text: 'nexus project' }, target: input });
  assert.deepEqual(items[1].actions, [['fill', 'nexus project']]);
});

test('restricts navigation to approved HTTPS origins and supports Back', async () => {
  const { driver, page } = setup();
  await open(driver);
  await assert.rejects(driver.execute({ sessionId: 'session-0001', action: { type: 'navigate', url: 'https://evil.test' } }), /PLAYWRIGHT_NAVIGATION_OUT_OF_SCOPE/);
  await driver.execute({ sessionId: 'session-0001', action: { type: 'navigate', url: 'https://example.test/docs' } });
  assert.equal(page.currentUrl, 'https://example.test/docs');
  await driver.execute({ sessionId: 'session-0001', action: { type: 'back' } });
  assert.equal(page.backCalls, 1);
});

test('closes the browser context and clears driver session state', async () => {
  const { driver, context, proxy } = setup();
  await open(driver);
  await driver.closeSession({ sessionId: 'session-0001' });
  assert.equal(context.closed, true);
  assert.equal(proxy.closed, true);
  await assert.rejects(driver.observe({ sessionId: 'session-0001' }), /PLAYWRIGHT_SESSION_NOT_FOUND/);
});

