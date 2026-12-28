// Tables that are too long to build every row: all metrics, 300 plugins and an
// open call tree. Only what is near the window is there, the wheel, a finger
// and the keys reach the last row, and the page stays quick.
//   node tool/checks/long.cjs
const assert = require('assert/strict');
const {open} = require('../page.cjs');
const sampleServers = require('../sample_api.cjs');

const wait = {timeout: 15000};

// The rows of a table that are built, in view, and the last of those.
const look = (page, table) => page.evaluate(prefix => {
  const rows = [...document.querySelectorAll(`main [data-group="work-row"][id^="${prefix}-"]`)];
  const list = rows[0]?.closest('[id^="work-rows"]');
  let around = rows[0]?.parentElement;
  while (around && !(around.scrollHeight > around.clientHeight + 1 && /auto|scroll/.test(getComputedStyle(around).overflowY))) around = around.parentElement;
  const view = around.getBoundingClientRect();
  const seen = rows.filter(row => {
    const at = row.getBoundingClientRect();
    return at.bottom <= view.bottom + 1 && at.top >= view.top - 1;
  });
  return {
    built: rows.length, seen: seen.length, last: seen.at(-1)?.id, rest: Math.round(around.scrollHeight - around.clientHeight - around.scrollTop),
    height: Math.round(list.getBoundingClientRect().height), focus: document.activeElement.closest('[data-group="work-row"]')?.id,
  };
}, table);

async function walk(name, {at, table, all, prepare, change, ...more}) {
  const servers = sampleServers();
  const {browser, page, problems} = await open({
    ...servers.options, hosted: true, at, width: 1600, height: 1000, ...more,
    api: (url, request) => change ? change(url, request, servers.options.api) : servers.options.api(url, request),
    storage: {...servers.options.storage, 'reactor.mode': 'advanced'},
  });
  page.setDefaultTimeout(wait.timeout);
  try {
    const first = page.locator(`main [data-group="work-row"][id^="${table}-"]`).first();
    await first.waitFor(wait);
    await prepare?.(page);
    await page.waitForTimeout(500);
    const top = await look(page, table);
    const count = Math.round(top.height / (more.coarse ? 48 : 28));
    assert.ok(count > all, `${name}: ${count} rows, ${top.height} px`);
    assert.ok(top.seen > 0 && top.built < count, `${name}: ${JSON.stringify(top)}`);

    // To the end by wheel, and back by key.
    const box = await page.locator(`[id="${top.last}"]`).boundingBox();
    await page.mouse.move(box.x + 60, box.y + box.height / 2);
    for (let turn = 0; turn < 60 && (await look(page, table)).rest > 1; turn++) {
      await page.mouse.wheel(0, 600);
      await page.waitForTimeout(60);
    }
    await page.waitForTimeout(400);
    const end = await look(page, table);
    assert.ok(end.rest <= 1 && end.seen > 3 && end.last !== top.last, `${name}, at the end: ${JSON.stringify(end)}`);
    assert.ok(end.built < count, `${name}: ${end.built} of ${count} rows at the end`);
    if (!more.coarse) {
      await page.locator(`[id="${end.last.replace(/-row$/, '')}"]`).focus();
      await page.keyboard.press('Home');
      await page.waitForTimeout(400);
      const back = await look(page, table);
      assert.ok(back.focus && back.focus !== end.last && back.rest > 1, `${name}, after Home: ${JSON.stringify(back)}`);
    }
    assert.deepEqual(problems, []);
    console.log(`${name}: ${count} rows, ${top.built} built`);
  } finally {
    await browser.close();
  }
}

// Another answer than that of the sample server for paths that end in `end`.
const instead = (end, change) => async (url, request, api) => {
  const answer = await api(url, request);
  if (!url.pathname.endsWith(end) || !answer) return answer;
  const {data, ...rest} = answer.json ?? JSON.parse(answer.body.toString());
  return {status: 200, json: {...rest, data: change(data)}};
};
const plugins = instead('/owners', owners => Array.from({length: 320}, (_, at) => {
  const owner = owners[at % owners.length];
  return at < owners.length ? owner : {...owner, id: `${owner.id}-${at}`, name: `${owner.name} ${at}`};
}));
// The node with the most calls gets five times as many.
const wider = node => ({
  ...node, children: node.children.length < 10 ? node.children.map(wider)
    : [0, 1, 2, 3, 4].flatMap(at => node.children.map(call => ({...call, method: call.method + at}))),
});
const calls = instead('/profiler/tree', tree => ({...tree, roots: tree.roots.map(wider)}));

(async () => {
  const metrics = {at: '/server/s1/metrics?group=all', table: 'metrics', all: 100};
  await walk('all metrics', metrics);
  await walk('all metrics in a low window', {...metrics, height: 560});
  await walk('all metrics on a phone', {...metrics, width: 390, height: 844, coarse: true});
  await walk('320 plugins', {at: '/server/s1/plugins', table: 'plugins', all: 300, change: plugins});
  await walk('an open call tree', {
    at: '/server/s1/profiler?view=tree', table: 'profile-tree', all: 100, change: calls,
    prepare: page => page.locator('#profile-tree-filter').fill('i'),
  });
})().catch(error => {
  console.error(error);
  process.exitCode = 1;
});
