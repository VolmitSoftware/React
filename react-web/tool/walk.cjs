// Walks through the whole page, hosted and from disk: every place in every
// window, light and dark, with each menu and each dialog open, and then the
// tasks of tasks.cjs. --short takes the hosted build in one theme per width.
//   node tool/walk.cjs [--short] [--build hosted|disk] [--width 390]
//     [--only frame|servers|watch|code|operate|tasks] [--task 'run a command']
const {open} = require('./page.cjs');
const faults = require('./faults.cjs');
const tasks = require('./tasks.cjs');
const sampleServers = require('./sample_api.cjs');

// Each part of the page keeps its own list, with what opens on a place:
// [address, name, what to do there, only in windows narrower than this].
const parts = Object.fromEntries(['frame', 'servers', 'watch', 'code', 'operate']
  .map(part => [part, require(`./places/${part}.cjs`)]));
const advanced = {'reactor.mode': 'advanced'};
const themes = [{dark: true, opens: true}, {dark: false}];
const sizes = [{width: 1600, height: 1000}, {width: 768, height: 1024, coarse: true}, {width: 390, height: 844, coarse: true}];
const windows = [
  ...['hosted', 'disk'].flatMap(build => sizes.flatMap(size => themes.map(theme => ({build, ...size, ...theme})))),
  // Everything shows, long words, the other direction, and a window of 1440
  // pixels with the page at twice its size.
  {build: 'disk', width: 1440, height: 900, dark: false, storage: advanced, opens: true},
  {build: 'disk', width: 390, height: 844, coarse: true, storage: advanced, opens: true},
  {build: 'disk', width: 1080, height: 800, locale: 'de-DE', storage: advanced},
  {build: 'disk', width: 390, height: 844, coarse: true, dark: false, locale: 'de-DE', storage: advanced},
  {build: 'disk', width: 1440, height: 900, locale: 'he-IL', storage: advanced},
  {build: 'disk', width: 390, height: 844, coarse: true, locale: 'he-IL'},
  {build: 'disk', width: 720, height: 450, storage: advanced, note: '200 %'},
];

const option = name => process.argv.includes(name) ? process.argv[process.argv.indexOf(name) + 1] : null;
const [only, build, size, some] = ['--only', '--build', '--width', '--task'].map(option);
if (only && only !== 'tasks' && !parts[only]) throw new Error(`--only takes ${Object.keys(parts).join(', ')} or tasks`);
const places = Object.entries(parts).filter(([part]) => !only || part === only).flatMap(([, some]) => some);
const short = process.argv.includes('--short');
const chosen = windows.filter(each => (!build || each.build === build) && (!size || each.width === Number(size))
  && (!short || each.build === 'hosted' && each.dark === (each.width !== 768)));

const wrong = [];
const kindOf = ({build, width, dark = true, locale = 'en-US', storage, note}) =>
  [build, width, dark ? 'dark' : 'light', locale.slice(0, 2), storage && 'Advanced', note].filter(Boolean).join(' ');
const answers = build => build === 'hosted' ? {...sampleServers().options, hosted: true} : {};
const begin = async options => {
  const {storage, ...more} = answers(options.build);
  const opened = await open({...options, ...more, storage: {...storage, ...options.storage}});
  await opened.page.waitForFunction(() => !document.getElementById('start'));
  await opened.page.getByRole('main').waitFor();
  return opened;
};

// Goes to an address without a new start of the page.
async function show(page, address, hosted) {
  await page.evaluate(to => {
    history.pushState(null, '', to);
    dispatchEvent(new PopStateEvent('popstate'));
  }, hosted ? address : `#${address}`);
  await page.waitForTimeout(350);
}

// Until what opens or closes has its size.
const still = page => page.evaluate(() => Promise.allSettled(document.getAnimations()
  .filter(each => Number.isFinite(each.effect.getComputedTiming().endTime)).map(each => each.finished)).then(() => {}));

// Opens what a button has, looks at it and closes it with Escape.
async function menus(page, look) {
  const triggers = 'button[aria-haspopup]:not([disabled])';
  const count = await page.locator(triggers).count();
  const isOpen = async button => await button.getAttribute('aria-expanded') === 'true';
  for (let index = 0; index < count; index++) {
    const button = page.locator(triggers).nth(index);
    // The tools of a row show under the pointer, once for each table.
    if (!await button.isVisible() || await button.evaluate(element => !!element.closest('[data-group="work-row"], dialog'))) continue;
    const name = await button.evaluate(element => (element.ariaLabel || element.textContent).trim());
    await button.click({timeout: 3000});
    await page.waitForTimeout(200);
    if (!await isOpen(button)) wrong.push(`${look.at}: "${name}" does not open`);
    await look.now(name);
    // The tip of what has the focus closes first.
    const tip = await page.evaluate(() => [...document.querySelectorAll('[role=tooltip]:popover-open')]
      .some(each => each.textContent === document.activeElement.ariaLabel));
    for (let press = 0; press < (tip ? 2 : 1); press++) {
      await page.keyboard.press('Escape');
      await page.waitForTimeout(200);
    }
    if (await isOpen(button)) wrong.push(`${look.at}: Escape does not close "${name}"`);
  }
}

async function visit(options) {
  const {width, coarse = false, opens = false, build} = options;
  const kind = kindOf(options);
  const {browser, page, problems} = await begin(options);
  const seen = new Set();
  try {
    for (const [address, what, act, below = Infinity] of places) {
      if (width >= below || act && !opens) continue;
      await show(page, address, build === 'hosted');
      const at = `${kind} ${address}${what ? ` (${what})` : ''}`;
      const now = async name => {
        await still(page);
        for (const line of await page.evaluate(faults, coarse)) wrong.push(`${at}${name ? ` "${name}"` : ''}: ${line}`);
      };
      if (act) {
        await act(page);
        await page.waitForTimeout(300);
      }
      await now();
      if (act) {
        await page.keyboard.press('Escape');
        await page.waitForTimeout(250);
      } else if (opens && !seen.has(address.split('?')[0])) {
        seen.add(address.split('?')[0]);
        await menus(page, {at, now});
      }
    }
    wrong.push(...problems.map(problem => `${kind}: ${problem}`));
  } catch (error) {
    wrong.push(`${kind}: ${error.stack}`);
  } finally {
    await browser.close();
  }
}

async function work(options) {
  const {width, build} = options;
  const {browser, page, problems} = await begin(options);
  page.setDefaultTimeout(12000);
  const hosted = build === 'hosted';
  const at = () => { const {hash, pathname, search} = new URL(page.url()); return hosted ? pathname + search : hash.slice(1); };
  try {
    for (const [name, task] of Object.entries(tasks).filter(([name]) => !some || name.includes(some))) {
      try {
        await task({page, at, go: to => show(page, to, hosted), phone: width < 760});
      } catch (error) {
        wrong.push(`${kindOf(options)}, ${name}: ${error.stack}`);
        await page.keyboard.press('Escape');
      }
    }
    wrong.push(...problems.map(problem => `${kindOf(options)}: ${problem}`));
  } finally {
    await browser.close();
  }
}

(async () => {
  for (const options of chosen) {
    const before = wrong.length, began = Date.now();
    const works = options.dark && !options.storage && !options.locale && options.width !== 768 && (!only || only === 'tasks');
    if (only === 'tasks' && !works) continue;
    if (only !== 'tasks') await visit(options);
    if (works) await work(options);
    const found = wrong.slice(before);
    console.log([`${kindOf(options)}: ${found.length || 'no'} faults, ${Math.round((Date.now() - began) / 1000)} s`, ...found].join('\n  '));
  }
  if (wrong.length) throw new Error(`${wrong.length} faults`);
})().catch(error => {
  console.error(error.message);
  process.exitCode = 1;
});
