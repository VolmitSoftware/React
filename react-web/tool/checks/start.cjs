// How the page starts, hosted and from disk: language, direction, theme and
// manifest before and after the program runs, a program that is late or never
// arrives, no storage, no scripts. Then every address, and the way back.
//   node tool/checks/start.cjs
const assert = require('assert/strict');
const {open} = require('../page.cjs');
const sampleServers = require('../sample_api.cjs');

const starts = [
  {locale: 'en-GB', dark: true, tag: 'en-US', code: 'en_US'},
  {locale: 'de-AT', dark: false, tag: 'de-DE', code: 'de_DE'},
  {locale: 'zh-HK', dark: true, storage: {'reactor.theme': 'light'}, tag: 'zh-TW', code: 'zh_TW', shown: 'light'},
  {locale: 'fr-FR', dark: false, storage: {'reactor.theme': 'dark', 'reactor.locale': 'he_IL'}, tag: 'he-IL', code: 'he_IL', shown: 'dark', direction: 'rtl'},
  {locale: 'is-IS', dark: false, storage: {'reactor.theme': 'system'}, tag: 'en-US', code: 'en_US'},
];
const facts = page => page.evaluate(() => ({
  tag: document.documentElement.lang,
  direction: document.documentElement.dir,
  shown: document.documentElement.className,
  color: document.querySelector('meta[name=theme-color]').content,
  manifest: document.getElementById('reactor-manifest').getAttribute('href'),
}));
const started = page => page.waitForFunction(() => !document.getElementById('start'));

async function starting(hosted) {
  for (const {locale, dark, storage, tag, code, shown = dark ? 'dark' : 'light', direction = 'ltr'} of starts) {
    const wanted = {
      tag, direction, shown, color: shown === 'dark' ? '#1b1c1f' : '#ffffff',
      manifest: hosted ? `manifests/${code}.webmanifest` : null,
    };
    const {browser, page, problems} = await open({hosted, locale, dark, storage});
    try {
      await started(page);
      assert.deepEqual(await facts(page), wanted, `${locale} started`);
      assert.equal(await page.evaluate(() => localStorage.getItem('reactor.locale')), code);
      assert.deepEqual(problems, [], locale);

      let arrive;
      const late = new Promise(resolve => { arrive = resolve; });
      await page.route(/main\.client\.dart\.js/, async route => {
        await late;
        await route.fallback();
      });
      await page.reload({waitUntil: 'commit'});
      const start = page.locator('#start');
      await page.waitForFunction(() => {
        const line = document.getElementById('start');
        return line && getComputedStyle(line).opacity > .6;
      });
      assert.deepEqual(await facts(page), wanted, `${locale} before the program`);
      assert.equal(await start.innerText(), 'React Web');
      arrive();
      await started(page);
      assert.deepEqual(problems, [], `${locale} late`);
    } finally {
      await browser.close();
    }
  }
}

async function withoutProgram(hosted) {
  const {browser, page} = await open({hosted});
  try {
    await started(page);
    await page.route(/main\.client\.dart\.js/, route => route.abort());
    await page.reload();
    const failed = page.locator('#failed');
    await failed.waitFor();
    assert.match(await failed.innerText(), /React Web could not start\./);
    assert.equal(await page.locator('#start').count(), 0);
    await page.unroute(/main\.client\.dart\.js/);
    await failed.getByRole('button', {name: 'Reload'}).click();
    await page.getByRole('main').waitFor();
    assert.equal(await failed.isVisible(), false);
  } finally {
    await browser.close();
  }
}

async function withoutStorage(hosted) {
  const {browser, context, page, problems} = await open({hosted, locale: 'de-DE'});
  try {
    await context.addInitScript(() => {
      for (const name of ['localStorage', 'sessionStorage']) {
        Object.defineProperty(window, name, {get() { throw new DOMException('denied', 'SecurityError'); }});
      }
    });
    problems.length = 0;
    await page.reload();
    await started(page);
    assert.equal((await facts(page)).tag, 'de-DE');
    assert.deepEqual(problems, []);
  } finally {
    await browser.close();
  }
}

async function withoutScripts(hosted) {
  const {browser, page} = await open({hosted, scripts: false});
  try {
    assert.equal(await page.locator('#start').isVisible(), false);
    assert.match(await page.locator('body').innerText(), /requires JavaScript/);
  } finally {
    await browser.close();
  }
}

// What each address opens, and the address after that when it is another one.
const addresses = [
  ['/', 'Servers', '/fleet'],
  ['/fleet?tab=compare', 'Servers', '/fleet?compare=ticks-per-second'],
  ['/fleet?compare=players&tag=eu', 'Servers'],
  ['/alerts?severity=critical&server=s1', 'Alerts'],
  ['/settings?tab=alerts', 'Settings'],
  ['/settings?tab=servers', 'Servers', '/fleet'],
  ['/pair?server=s1', 'Pair a server'],
  ['/server/s1', 'Now, Survival'],
  ['/server/s1/incidents', 'Now, Survival', '/server/s1'],
  ['/server/s1/performance?tab=memory', 'Metrics, Survival', '/server/s1/metrics?group=memory'],
  ['/server/s1/metrics?metric=gc-pause-p95', 'Metrics, Survival'],
  ['/server/s1/map?world=minecraft%3Aworld&map=entity-pressure-heatmap&x=-120&z=200&r=8', 'Map, Survival'],
  ['/server/s1/profiler?view=flame&owner=iris', 'Profiler, Survival'],
  ['/server/s1/profiler?tab=snapshots&kind=heatmap', 'Profiler, Survival'],
  ['/server/s1/profiler/snapshot/abc?view=threads', 'Profiler, Survival'],
  ['/server/s1/plugins/My%20Plugin', 'Plugins, Survival'],
  ['/server/s1/plugins?tab=packs&pack=new', 'Plugins, Survival'],
  ['/server/s1/actions?action=collect-garbage', 'Console, Survival', '/server/s1/console'],
  ['/server/s1/tuning?tab=config', 'Tuning, Survival'],
  ['/server/s8', 'Now, Network'],
  ['/server/s6', 'Now, Old test'],
  ['/server/gone', 'Now'],
  ['/nothing', 'No page at this address'],
];
// The number of alerts can stand before the name.
const titled = (page, name) => page.waitForFunction(
  wanted => document.title.replace(/^\(\d+\) /, '') === `${wanted} \u00b7 React Web`, name,
);

async function opening(hosted) {
  const servers = hosted ? sampleServers().options : {};
  const {browser, page, problems} = await open({hosted, ...servers});
  const base = hosted ? 'https://react.test' : `${page.url().split('#')[0]}#`;
  const shown = () => page.url().slice(base.length);
  try {
    for (const [address, name, after = address] of addresses) {
      await page.goto('about:blank');
      await page.goto(base + address);
      await titled(page, name);
      // The Console opens the action it is asked for, over the page, and then
      // forgets it.
      await page.waitForFunction(wanted => location.href === wanted, base + after)
        .catch(() => assert.equal(shown(), after));
      await page.getByRole('main', {includeHidden: true}).waitFor();
    }
    await page.goto('about:blank');
    await page.goto(base + '/server/s1');
    const side = page.getByRole('navigation', {name: 'Servers'});
    await side.getByRole('link', {name: /^Metrics/}).click();
    await titled(page, 'Metrics, Survival');
    await side.getByRole('link', {name: /^Map/}).click();
    await titled(page, 'Map, Survival');
    await page.reload();
    await titled(page, 'Map, Survival');
    await page.goBack();
    await titled(page, 'Metrics, Survival');
    await page.goBack();
    await titled(page, 'Now, Survival');
    await page.goForward();
    await titled(page, 'Metrics, Survival');
    assert.equal(shown(), '/server/s1/metrics');
    // The policy of the hosting reports what it blocks as an error.
    assert.deepEqual(problems, []);
  } finally {
    await browser.close();
  }
}

(async () => {
  for (const hosted of [true, false]) {
    await starting(hosted);
    await withoutProgram(hosted);
    await withoutStorage(hosted);
    await withoutScripts(hosted);
    await opening(hosted);
    console.log(`${hosted ? 'hosted' : 'from disk'}: ${starts.length} starts, no program, no storage, no scripts, ${addresses.length} addresses`);
  }
})().catch(error => {
  console.error(error);
  process.exitCode = 1;
});
