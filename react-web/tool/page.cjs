// Opens the build in a headless browser without a server.
//   const {open} = require('./page.cjs');
//   const {browser, page, problems} = await open({at: '/servers', width: 390});
// `hosted` answers https://react.test from jaspr/ with the headers and
// the rewrite of firebase.json. Otherwise local/ is opened from disk.
// `api` answers other addresses: (url, request) => ({status, json}) or null.
// `sockets` takes over sockets: (url, socket). Without it they close at once.
// `scripts: false` opens it with JavaScript switched off.
// The environment variable BROWSER names the program of another Chrome.
const fs = require('fs');
const path = require('path');
const {pathToFileURL} = require('url');

const {chromium} = require(process.env.PLAYWRIGHT_MODULE
  || '/opt/homebrew/lib/node_modules/@playwright/cli/node_modules/playwright');
const root = path.resolve(__dirname, '..');
const build = process.env.BUILD_DIR || path.join(root, 'build');
const hosting = JSON.parse(fs.readFileSync(path.join(root, 'firebase.json'), 'utf8')).hosting;
const types = {
  '.css': 'text/css', '.html': 'text/html; charset=utf-8', '.ico': 'image/x-icon', '.js': 'text/javascript',
  '.json': 'application/json', '.png': 'image/png', '.svg': 'image/svg+xml', '.ttf': 'font/ttf', '.txt': 'text/plain',
  '.webmanifest': 'application/manifest+json', '.webp': 'image/webp', '.woff2': 'font/woff2',
};

const pattern = source => new RegExp('^' + source
  .replace(/[.+^${}()|[\]\\]/g, '\\$&').replace(/@\\\(([^)]*)\\\)/g, (_, list) => `(${list.replace(/\\\|/g, '|')})`)
  .replace(/\*\*\/?/g, '\0').replace(/\*/g, '[^/]*').replace(/\0/g, '.*') + '$');
const headersFor = name => Object.fromEntries((hosting.headers || [])
  .filter(rule => pattern(rule.source).test(name))
  .flatMap(rule => rule.headers.map(({key, value}) => [key.toLowerCase(), value])));

async function open({hosted = false, at = '/', width = 1440, height = 900, dark = true, coarse = false, locale, storage = {}, api, sockets, reducedMotion, scripts = true} = {}) {
  // Without the hinting flag a headless shell on Linux rounds each digit to
  // whole pixels, so equal digits are not equally wide as they are in Chrome.
  const browser = await chromium.launch({headless: true, executablePath: process.env.BROWSER || undefined, args: ['--mute-audio', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--font-render-hinting=none']});
  const context = await browser.newContext({
    viewport: {width, height}, colorScheme: dark ? 'dark' : 'light', hasTouch: coarse, isMobile: coarse, locale, reducedMotion, javaScriptEnabled: scripts,
  });
  await context.addInitScript(values => {
    try {
      for (const [key, value] of Object.entries(values)) if (localStorage.getItem(key) === null) localStorage.setItem(key, value);
    } catch (_) { /* An empty page has no storage. */ }
  }, storage);
  await context.route(/^https?:/, async route => {
    const url = new URL(route.request().url());
    const answer = await api?.(url, route.request());
    if (answer) {
      const {json, body, status = 200, headers = {}} = answer;
      return route.fulfill({
        status, body: json === undefined ? body : JSON.stringify(json),
        headers: {'access-control-allow-origin': '*', 'access-control-allow-headers': '*', 'content-type': 'application/json', ...headers},
      });
    }
    if (url.origin !== 'https://react.test') return route.abort();
    const place = path.join(build, 'jaspr', decodeURIComponent(url.pathname));
    const file = fs.existsSync(place) && fs.statSync(place).isFile() ? place : path.join(build, 'jaspr/index.html');
    return route.fulfill({
      status: 200, body: fs.readFileSync(file),
      headers: {...headersFor(url.pathname), 'content-type': types[path.extname(file)] || 'application/octet-stream'},
    });
  });
  await context.routeWebSocket(/^wss?:/, socket => {
    if (!sockets) return socket.close();
    return sockets(new URL(socket.url()), socket);
  });
  const page = await context.newPage();
  const problems = [];
  // The browser itself reports each request that a server refuses or never
  // answers. Only a file that the page misses is a fault of the page.
  const refused = message => /^Failed to load resource/.test(message.text()) && /^https?:/.test(message.location().url)
    && !message.location().url.startsWith('https://react.test/');
  page.on('console', message => {
    if (['error', 'warning'].includes(message.type()) && !refused(message)) problems.push(message.text());
  });
  page.on('pageerror', error => problems.push(String(error)));
  await page.goto(hosted ? 'https://react.test' + at
    : pathToFileURL(path.join(build, 'local/index.html')).href + (at === '/' ? '' : '#' + at));
  return {browser, context, page, problems};
}

module.exports = {open};
