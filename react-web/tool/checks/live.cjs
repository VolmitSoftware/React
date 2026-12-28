// Live values on the hosted page, with the requests and sockets of the sample
// servers answered here: values move and no row does, a pick and a range hold
// over other servers, a server that stops keeps its last values and comes
// back, and a pairing that ended asks for nothing more.
//   node tool/checks/live.cjs
const assert = require('assert/strict');
const {open} = require('../page.cjs');
const sampleServers = require('../sample_api.cjs');

const wait = {timeout: 15000};

async function walk() {
  const servers = sampleServers();
  const ended = new Set();
  const refused = [];
  const lines = [];
  const {browser, page, problems} = await open({
    ...servers.options, hosted: true, at: '/server/s1', width: 1600, height: 1000,
    api: (url, request) => {
      if (!ended.has(url.hostname)) return servers.options.api(url, request);
      refused.push(url.pathname);
      return {status: 401, json: {error: {code: 'token_revoked', message: 'revoked'}}};
    },
    sockets: (url, line) => {
      if (ended.has(url.hostname)) return line.close({code: 4401});
      lines.push([url.hostname, line]);
      return servers.options.sockets(url, line);
    },
  });
  const main = page.getByRole('main');
  const dock = page.getByRole('complementary');
  const side = page.getByRole('navigation', {name: 'Servers'});
  const address = () => new URL(page.url()).pathname + new URL(page.url()).search;
  const asked = (host, from = 0) => servers.calls.slice(from).filter(call => call.includes(` ${host}/`));
  // The stored entities of an hour, which come in pages.
  const anHour = calls => calls.some(call => {
    const query = new URLSearchParams(call.split('?')[1]);
    return query.get('ids') === 'entities' && query.get('to') - query.get('from') === 3600000;
  });

  // Resolves once `read` gives something else than it does now.
  const moves = async (read, what) => {
    const first = await read();
    for (const end = Date.now() + wait.timeout; Date.now() < end; await page.waitForTimeout(200)) {
      if (await read() !== first) return;
    }
    assert.fail(`${what} stays at ${first}`);
  };
  const rows = () => page.locator('[id^="metrics-"][data-group="work-row"]')
    .evaluateAll(all => all.map(row => `${row.id} ${Math.round(row.getBoundingClientRect().top)}`));

  try {
    // Now: the values move, the picked problem does not.
    const tick = main.getByRole('link', {name: /^Tick time/});
    await tick.waitFor(wait);
    await main.getByRole('button', {name: /^Tick time, /}).waitFor(wait);
    await moves(() => tick.innerText(), 'the tick time');
    await main.getByRole('button', {name: /^Tick time, /}).click();
    assert.equal(address(), '/server/s1?problem=tick-time');
    await moves(() => tick.innerText(), 'the tick time with a pick');
    await dock.getByRole('heading', {name: 'Tick time'}).waitFor(wait);

    // Metrics: every row keeps its place while its value moves.
    await tick.click();
    assert.equal(address(), '/server/s1/metrics?metric=tick-time');
    await main.getByRole('tab', {name: 'World'}).click();
    const chunks = main.getByRole('button', {name: /^Entities, /});
    await chunks.waitFor(wait);
    await page.waitForTimeout(1500);
    const before = await rows();
    assert.ok(before.length > 10, `${before.length} rows`);
    await moves(() => chunks.innerText(), 'the entities');
    await page.waitForTimeout(3000);
    assert.deepEqual(await rows(), before);

    // A pick and a range hold over a change of the server, which is asked
    // for the same range.
    await chunks.click();
    await main.getByRole('radio', {name: '1h'}).click();
    await page.waitForFunction(() => document.getElementById('metric-chart')?.getAttribute('aria-valuetext')?.includes('1h'), null, wait);
    assert.ok(anHour(asked('survival.test')), 'nobody asked for an hour');
    const values = await chunks.innerText();
    let from = servers.calls.length;
    await side.getByRole('link', {name: /Creative/}).click();
    await page.waitForFunction(() => location.pathname === '/server/s4/metrics' && location.search === '?metric=entities', null, wait);
    await chunks.waitFor(wait);
    assert.notEqual(await chunks.innerText(), values);
    assert.equal(await main.getByRole('radio', {name: '1h'}).getAttribute('aria-checked'), 'true');
    assert.equal(await page.locator('#metric-chart').getAttribute('aria-label'), 'Entities');
    await page.waitForTimeout(1500);
    assert.ok(anHour(asked('creative.test', from)), 'the other server was not asked for an hour');
    assert.ok(!anHour(asked('survival.test', from)), 'the first server was asked again');
    await main.getByRole('radio', {name: 'Live'}).click();

    // A server that stops: its last values stay, and move on when it is back.
    const footer = page.getByRole('contentinfo');
    await footer.getByRole('button', {name: 'Online'}).waitFor(wait);
    servers.down.add('creative.test');
    await footer.getByRole('button', {name: 'Not reachable'}).waitFor({timeout: 40000});
    const last = await chunks.innerText();
    assert.match(last, /\d/);
    await page.waitForTimeout(2500);
    assert.equal(await chunks.innerText(), last);
    servers.down.delete('creative.test');
    await footer.getByRole('button', {name: 'Online'}).waitFor({timeout: 70000});
    await moves(() => chunks.innerText(), 'the entities of the server that came back');

    // An ended pairing asks for nothing more.
    ended.add('creative.test');
    for (const [host, line] of lines) if (host === 'creative.test') line.close({code: 4401}).catch(() => {});
    await main.getByText(/pairing/i).first().waitFor({timeout: 40000});
    // Whatever runs learns it from its next answer, at the latest after 5 s.
    await page.waitForTimeout(7000);
    const learned = refused.splice(0);
    assert.equal(new Set(learned).size, learned.length, learned.join(' '));
    await page.waitForTimeout(12000);
    assert.deepEqual(refused, []);

    // The browser itself writes down each request without an answer.
    const real = problems.filter(line => !/Failed to load resource|WebSocket connection|ERR_FAILED/.test(line));
    assert.deepEqual(real, []);
  } finally {
    await browser.close();
  }
}

walk().then(() => console.log('live values, picks, ranges, no answer, ended pairing')).catch(error => {
  console.error(error);
  process.exitCode = 1;
});
