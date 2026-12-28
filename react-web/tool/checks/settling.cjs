// Nothing moves when the data arrives: every place opens while its requests
// wait, and again where they are answered.
//   node tool/checks/settling.cjs
const {open} = require('../page.cjs');
const sampleServers = require('../sample_api.cjs');

const places = [...new Set(['frame', 'servers', 'watch', 'code', 'operate']
  .flatMap(part => require(`../places/${part}.cjs`)).filter(([, , act]) => !act).map(([at]) => at))];

// The sample values follow the clock. It stands still while a place is
// measured, so that a new value cannot move anything.
const clock = Date.now;
const stopClock = () => { const now = clock(); Date.now = () => now; };

// Every request waits while the place is measured for the first time.
async function settle(width) {
  const servers = sampleServers();
  const wrong = [];
  let release;
  let held;
  const hold = () => { held = new Promise(resolve => { release = resolve; }); };
  hold();
  const {browser, page} = await open({
    ...servers.options, hosted: true, width, height: 900, coarse: width < 760,
    api: async (url, request) => {
      if (url.origin !== 'https://react.test') await held;
      return servers.options.api(url, request);
    },
  });
  try {
    // The first answer of the proxy adds the servers behind it, once.
    release();
    await page.waitForFunction(() => JSON.parse(localStorage.getItem('reactor.fleet')).length === 6);
    hold();
    for (const at of places) {
      stopClock();
      await page.goto('about:blank');
      await page.goto(`https://react.test${at}`);
      await page.getByRole('main').waitFor();
      await page.waitForTimeout(450);
      // The socket brings the first values, later on a slow machine. A server
      // that ended its pairing never sends any.
      await page.waitForFunction(() => {
        const vitals = [...document.querySelectorAll('[id^=vital-]')];
        return !vitals.length || vitals.some(vital => !vital.getAttribute('aria-label').endsWith('--'));
      }, null, {timeout: 3000}).catch(() => {});
      await page.evaluate(() => {
        const main = document.querySelector('main');
        window.placeOf = element => {
          const {left, right, top} = element.getBoundingClientRect();
          // A reminder that arrives pushes the place down as a whole.
          return [left, right, top - (main.contains(element) ? main.getBoundingClientRect().top : 0)];
        };
        window.placesBefore = [...document.querySelectorAll('header, footer, header *, footer *, main *')]
          .filter(element => element.matches('header, footer, h1, h2, h3, a, button, input, select, [role=tab]') && element.getClientRects().length)
          .map(element => [element, window.placeOf(element)]);
      });
      release();
      await page.waitForTimeout(700);
      // One end of it may move, for a text that got longer.
      // A title that is only read out from now on has no place to keep.
      const moved = await page.evaluate(() => window.placesBefore
        .filter(([element]) => element.isConnected && element.getBoundingClientRect().height > 1)
        .map(([element, [left, right, top]]) => {
          const now = window.placeOf(element);
          let sideways = Math.abs(now[0] - left) > 1 && Math.abs(now[1] - right) > 1 ? now[0] - left : 0;
          // The count of a tab moves the tabs before it, and a table by need
          // puts its rows in order once it knows them.
          if (element.matches('[role=tab]') && Math.abs(sideways) < 24) sideways = 0;
          if (element.closest('[data-group="work-row"]')) return ['', '', 0, 0];
          return [element.localName, (element.getAttribute('aria-label') || element.textContent).trim().slice(0, 40), Math.round(sideways), Math.round(now[2] - top)];
        }).filter(([, , x, y]) => Math.abs(x) > 1 || Math.abs(y) > 1));
      for (const [tag, name, x, y] of moved) wrong.push(`${width} ${at}: ${tag} "${name}" moves by ${x}, ${y} px with the data`);
      hold();
    }
  } finally {
    Date.now = clock;
    release();
    await browser.close();
  }
  return wrong;
}

(async () => {
  const wrong = [...await settle(1600), ...await settle(390)];
  if (wrong.length) throw new Error(wrong.join('\n'));
  console.log(`${places.length} places stay where they are`);
})().catch(error => {
  console.error(error.message);
  process.exitCode = 1;
});
