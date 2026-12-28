// The downloaded react-mcp.mjs as a process with an MCP client, and the page
// in the browser. No port is opened: the test carries the sockets of the page
// to the process.
//   node tool/checks/mcp.cjs
const assert = require('assert/strict');
const fs = require('fs');
const os = require('os');
const path = require('path');
const {pathToFileURL} = require('url');
const {open} = require('../page.cjs');
const sampleServers = require('../sample_api.cjs');

const port = 28461;
const folder = fs.mkdtempSync(path.join(os.tmpdir(), 'react-mcp-'));
const running = new Set();
let Program;

const panelOf = page => ({
  mark: page.getByRole('contentinfo').getByRole('button', {name: /^Agent access \(MCP\)/}),
  choose: name => page.getByRole('radio', {name}).click(),
  says: text => page.getByRole('status').filter({hasText: text}).first().waitFor(),
});

async function visit(options, work) {
  const servers = sampleServers();
  const programs = {now: null, dialled: 0};
  const origin = options.hosted ? 'https://react.test' : 'null';
  const {browser, context, page, problems} = await open({
    width: 1600, height: 1000, locale: 'en-US', ...options, ...(options.hosted ? servers.options : {}),
    sockets: (url, line) => {
      if (url.hostname !== '127.0.0.1') return options.hosted ? servers.options.sockets(url, line) : line.close();
      assert.equal(url.href, `ws://127.0.0.1:${port}/mcp`);
      programs.dialled += 1;
      return programs.now ? programs.now.carry(line, origin) : line.close();
    },
  });
  context.setDefaultTimeout(10000);
  const start = file => {
    programs.now = new Program(file, port);
    running.add(programs.now);
    return programs.now;
  };
  const download = async () => {
    const [saved] = await Promise.all([
      page.waitForEvent('download'), page.getByRole('button', {name: 'Download react-mcp.mjs'}).click(),
    ]);
    assert.equal(saved.suggestedFilename(), 'react-mcp.mjs');
    const file = path.join(folder, `${fs.readdirSync(folder).length}.mjs`);
    await saved.saveAs(file);
    return file;
  };
  try {
    await page.getByRole('main').waitFor();
    await work({context, page, panel: panelOf(page), servers, programs, start, download});
    assert.deepEqual(problems.filter(line => !/Failed to load resource/.test(line)), []);
  } finally {
    await browser.close();
  }
}

const data = result => {
  assert.notEqual(result.isError, true, JSON.stringify(result.content));
  return result.structuredContent;
};
const refused = (result, words) => {
  assert.equal(result.isError, true, JSON.stringify(result.structuredContent));
  assert.match(result.content[0].text, words);
};

const working = () => visit({hosted: true, at: '/server/s1'}, async ({context, page, panel, servers, programs, start, download}) => {
  // A granted permission would deny all others, the one for this computer too.
  await page.evaluate(() => {
    navigator.clipboard.writeText = async text => { window.copied = text; };
  });
  await panel.mark.click();
  assert.equal(await page.getByRole('radio', {name: 'Off'}).getAttribute('aria-checked'), 'true');
  assert.equal(programs.dialled, 0, 'a page without access connects to nothing');
  const file = await download();
  await page.getByRole('button', {name: 'Copy command'}).click();
  assert.match(await page.evaluate(() => window.copied), /^node .*react-mcp\.mjs/);

  await panel.choose('Read only');
  await panel.says('Waiting for react-mcp.mjs');
  const program = start(file);
  const hello = await program.ask('initialize', {protocolVersion: '2025-11-25', capabilities: {}, clientInfo: {name: 'check', version: '1'}});
  assert.equal(hello.result.serverInfo.name, 'react-mcp');
  await page.getByRole('button', {name: 'Try now'}).click();
  await panel.says('Connected');
  // The program takes the file away from the other users of the computer.
  if (process.platform !== 'win32') assert.equal(fs.statSync(file).mode & 0o077, 0);

  // Every tool that reads, with what the page shows.
  const {tools} = (await program.ask('tools/list')).result;
  assert.equal(tools.length, 18);
  const project = data(await program.call('react_project'));
  assert.ok(project.servers.some(server => server.name === 'Survival'));
  const health = data(await program.call('react_health'));
  assert.ok(health.problems.length > 0);
  const hour = data(await program.call('react_metrics', {ids: ['tick-time'], range: '1h', points: 30}));
  assert.ok(hour.series[0].points.length > 5 && hour.series[0].points.length <= 30);
  const map = await program.call('react_map');
  const picture = map.content.find(part => part.type === 'image');
  assert.equal(picture.mimeType, 'image/png');
  assert.equal(Buffer.from(picture.data, 'base64').subarray(1, 4).toString(), 'PNG');
  for (const [name, args] of [
    ['react_plugins'], ['react_profile'], ['react_log'], ['react_views'], ['react_validate'],
    ['react_catalog', {kind: 'actions'}], ['react_list', {kind: 'features'}], ['react_search', {query: 'stack'}],
    ['react_read', {path: 'features/mob-stacking'}], ['react_schema', {path: 'features/mob-stacking'}],
  ]) data(await program.call(name, args));
  const resource = await program.ask('resources/read', {uri: 'react://settings/features/mob-stacking'});
  const {key} = JSON.parse(resource.result.contents[0].text).settings.find(each => each.name === 'Max Stack Size');

  // Read only tries an edit and makes none.
  const change = (value, more = {}) => ({changes: [{path: 'features/mob-stacking', key, value}], ...more});
  let {revision} = data(await program.call('react_project'));
  data(await program.call('react_edit', {revision, ...change(12, {dryRun: true})}));
  refused(await program.call('react_edit', {revision, ...change(12)}), /Edit draft/);

  await panel.choose('Edit draft');
  await panel.says('Connected');
  await page.keyboard.press('Escape');
  data(await program.call('react_open', {view: 'tuning', path: 'features/mob-stacking'}));
  ({revision} = data(await program.call('react_edit', {revision, ...change(12)})));
  await page.getByText('A program prepared 1 change for Survival').waitFor();
  // The mode is Simple, where only a feature with an edit opens.
  await page.getByRole('main').getByRole('button', {name: 'Mob Stacking', exact: true}).click();
  const field = page.getByRole('main').getByRole('spinbutton', {name: 'Max Stack Size'});
  assert.equal(await field.inputValue(), '12');
  await page.getByRole('button', {name: 'Save 1 change'}).waitFor();
  refused(await program.call('react_edit', {revision: '0000000000000000', ...change(13)}), /Stale revision/);

  // While the person types, a program waits.
  await field.fill('4');
  refused(await program.call('react_edit', {revision, ...change(14)}), /Finish the current editor action/);
  assert.equal(await field.inputValue(), '4');
  await field.fill('12');
  await field.blur();
  ({revision} = data(await program.call('react_undo', {revision})));
  await page.getByRole('button', {name: 'Save 1 change'}).waitFor({state: 'detached'});
  data(await program.call('react_redo', {revision}));
  await page.getByRole('button', {name: 'Save 1 change'}).waitFor();
  assert.deepEqual(servers.calls.filter(call => !call.startsWith('GET ')), [], 'a program sent something to a server');

  // A second page takes the access, and the first one says so.
  const other = await context.newPage();
  await other.goto('https://react.test/servers');
  const second = panelOf(other);
  await second.mark.click();
  await second.choose('Read only');
  await second.says('Connected');
  await panel.mark.click();
  await panel.says('Another page has the access');
  assert.equal(await page.getByRole('radio', {name: 'Off'}).getAttribute('aria-checked'), 'true');
  assert.equal(data(await program.call('react_project')).access, 'read');
  await other.close();
  await panel.choose('Read only');
  await panel.says('Connected');

  // The client ends, and another one starts.
  assert.equal(await program.end(), 0);
  await panel.says('Waiting for react-mcp.mjs');
  start(file);
  await page.getByRole('button', {name: 'Try now'}).click();
  await panel.says('Connected');

  // A new key: the file of before is refused, a new one is not.
  await page.getByRole('button', {name: 'New key'}).click();
  await panel.says('Wrong key');
  const fresh = await download();
  start(fresh);
  await page.getByRole('button', {name: 'Try now'}).click();
  await panel.says('Connected');

  await page.reload();
  await panel.mark.click();
  assert.equal(await page.getByRole('radio', {name: 'Off'}).getAttribute('aria-checked'), 'true', 'access is on after a reload');
});

const blocked = () => visit({hosted: true, at: '/servers'}, async ({context, page, panel, programs}) => {
  await context.addInitScript(() => {
    const ask = navigator.permissions.query.bind(navigator.permissions);
    navigator.permissions.query = wanted => {
      if (wanted.name !== 'loopback-network') return ask(wanted);
      window.reach ??= Object.assign(new EventTarget(), {state: 'denied'});
      return Promise.resolve(window.reach);
    };
  });
  await page.reload();
  await panel.mark.click();
  await panel.choose('Read only');
  await panel.says('Blocked by the browser');
  await page.getByText('Allow access to apps on this device').waitFor();
  assert.equal(programs.dialled, 0, 'a page that is blocked tries nothing');
  await page.evaluate(() => {
    window.reach.state = 'granted';
    window.reach.dispatchEvent(new Event('change'));
  });
  await panel.says('Waiting for react-mcp.mjs');
  assert.equal(programs.dialled, 1);
});

const fromDisk = () => visit({hosted: false, width: 390, height: 844, coarse: true}, async ({page, panel, start, download}) => {
  await panel.mark.click();
  const sheet = page.getByRole('dialog', {name: 'Agent access (MCP)'});
  await sheet.waitFor();
  const program = start(await download());
  await panel.choose('Read only');
  await panel.says('Connected');
  assert.ok(data(await program.call('react_project')).servers.length > 0);
  assert.equal(await page.evaluate(() => document.documentElement.scrollWidth), 390);
});

(async () => {
  ({Program} = await import(pathToFileURL(path.join(__dirname, '../../mcp_link/program/test/process.mjs')).href));
  for (const work of [working, blocked, fromDisk]) await work();
  console.log('download, handshake, every tool, edits, two pages, new key, blocked, from disk');
})().catch(error => {
  console.error(error);
  process.exitCode = 1;
}).finally(async () => {
  await Promise.all([...running].map(program => program.end()));
  fs.rmSync(folder, {recursive: true, force: true});
});
