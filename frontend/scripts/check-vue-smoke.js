import assert from 'node:assert/strict';

const pages = await (await fetch('http://127.0.0.1:9222/json/list')).json();
const page = pages.find((item) => item.type === 'page');
assert.ok(page, 'Chrome debugging page is unavailable');
const socket = new WebSocket(page.webSocketDebuggerUrl);
await new Promise((resolve) => socket.addEventListener('open', resolve, { once: true }));

let sequence = 0;
const pending = new Map();
const errors = [];
socket.addEventListener('message', (event) => {
  const message = JSON.parse(event.data);
  if (message.id) {
    const task = pending.get(message.id);
    pending.delete(message.id);
    if (message.error) task.reject(new Error(message.error.message));
    else task.resolve(message.result);
  }
  if (message.method === 'Runtime.exceptionThrown')
    errors.push(message.params.exceptionDetails.text);
  if (message.method === 'Runtime.consoleAPICalled' && message.params.type === 'error') {
    errors.push(message.params.args.map((item) => item.value ?? item.description).join(' '));
  }
});

function command(method, params = {}) {
  return new Promise((resolve, reject) => {
    const id = ++sequence;
    pending.set(id, { resolve, reject });
    socket.send(JSON.stringify({ id, method, params }));
  });
}

async function evaluate(expression) {
  const result = await command('Runtime.evaluate', {
    expression,
    awaitPromise: true,
    returnByValue: true,
  });
  if (result.exceptionDetails) throw new Error(result.exceptionDetails.text);
  return result.result.value;
}

async function waitFor(selector) {
  for (let attempt = 0; attempt < 100; attempt++) {
    if (await evaluate(`Boolean(document.querySelector(${JSON.stringify(selector)}))`)) return;
    await new Promise((resolve) => setTimeout(resolve, 50));
  }
  throw new Error(`Timed out waiting for ${selector}`);
}

async function waitForValue(expression, message) {
  for (let attempt = 0; attempt < 100; attempt++) {
    const value = await evaluate(expression);
    if (value) return value;
    await new Promise((resolve) => setTimeout(resolve, 50));
  }
  throw new Error(message);
}

async function navigate(route, selector) {
  errors.length = 0;
  await command('Page.navigate', { url: `http://127.0.0.1:5173/#${route}` });
  await waitForValue(
    `location.hash === ${JSON.stringify(`#${route}`)}`,
    `Timed out navigating to ${route}`,
  );
  await waitFor(selector);
  await new Promise((resolve) => setTimeout(resolve, 200));
  assert.deepEqual(errors, [], `${route} emitted browser errors`);
}

await command('Runtime.enable');
await command('Page.enable');

await navigate('/board', '.travel-board');
assert.equal(
  await evaluate("document.querySelector('#board-left').classList.contains('collapsed')"),
  false,
);
await evaluate("document.querySelector('#board-left .panel-head button').click()");
assert.equal(
  await evaluate("document.querySelector('#board-left').classList.contains('collapsed')"),
  true,
);

const originalLang = await evaluate('document.documentElement.lang');
await evaluate("document.querySelector('.nav-pref').click()");
assert.notEqual(
  await waitForValue(
    `document.documentElement.lang !== ${JSON.stringify(originalLang)} && document.documentElement.lang`,
    'Language did not change',
  ),
  originalLang,
);
await evaluate("document.querySelector('.nav-pref').click()");
assert.equal(
  await waitForValue(
    `document.documentElement.lang === ${JSON.stringify(originalLang)} && document.documentElement.lang`,
    'Language did not reset',
  ),
  originalLang,
);

await navigate('/map', '.map-page');
const sheetWasOpen = await evaluate(
  "document.querySelector('.map-sheet__handle').getAttribute('aria-expanded')",
);
await evaluate(
  "const handle = document.querySelector('.map-sheet__handle'); handle.dispatchEvent(new PointerEvent('pointerdown', { bubbles: true, clientY: 100 })); handle.dispatchEvent(new PointerEvent('pointerup', { bubbles: true, clientY: 100 }))",
);
assert.notEqual(
  await evaluate("document.querySelector('.map-sheet__handle').getAttribute('aria-expanded')"),
  sheetWasOpen,
);
await evaluate("document.querySelector('.fab-menu').click()");
assert.equal(
  await evaluate("document.querySelector('.fab-menu').getAttribute('aria-expanded')"),
  'true',
);

await navigate('/login', '.auth-page form');
await evaluate(
  "document.querySelector('.auth-page form').dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))",
);
await waitForValue(
  "document.querySelector('.field-error').textContent.trim()",
  'Login validation did not render',
);

await navigate('/signup', '.auth-page form');
await evaluate(
  "document.querySelector('.auth-page form').dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))",
);
await waitForValue(
  "document.querySelector('.field-error').textContent.trim()",
  'Signup validation did not render',
);

await navigate('/forgot-password', '.auth-page form');
await navigate('/missing', 'main .card');

console.log('Vue route and interaction smoke check passed.');
await command('Browser.close').catch(() => {});
socket.close();
