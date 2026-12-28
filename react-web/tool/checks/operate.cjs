// What a person does to a server: switches with their way back, one save for
// several edits of which one fails, an action from start to end, the log that
// follows and rests, and the text of an API pack by keyboard.
//   node tool/checks/operate.cjs
const assert = require('assert/strict');
const {open} = require('../page.cjs');
const sampleServers = require('../sample_api.cjs');

const writes = servers => servers.calls.filter(call => !call.startsWith('GET '));

async function visit(at, work) {
  const servers = sampleServers();
  const {browser, page, problems} = await open({
    hosted: true, width: 1600, height: 1000, locale: 'en-US', at: `/server/s1${at}`,
    ...servers.options, storage: {...servers.options.storage, 'reactor.mode': 'advanced'},
  });
  page.setDefaultTimeout(10000);
  const main = page.getByRole('main');
  try {
    await main.waitFor();
    await work({page, main, servers});
    // A server that refuses is reported by the browser as well.
    assert.deepEqual(problems.filter(line => !/Failed to load resource/.test(line)), [], at);
  } finally {
    await browser.close();
  }
}

const switching = () => visit('/tuning?q=mob%20stacking', async ({page, main, servers}) => {
  const toggle = main.getByRole('switch', {name: 'Mob Stacking'});
  await toggle.waitFor();
  assert.equal(await toggle.isChecked(), true);
  // A person presses the half that says "Off", which lies over the switch.
  await toggle.locator('xpath=..').getByText('Off', {exact: true}).click();
  assert.equal(await toggle.isChecked(), false, 'a switch shows its new state at once');
  await page.getByText('Mob Stacking is off').waitFor();
  await page.getByRole('button', {name: 'Undo'}).click();
  await page.getByText('Mob Stacking is on').waitFor();
  assert.equal(await toggle.isChecked(), true);
  assert.deepEqual(writes(servers), Array(2).fill('PUT survival.test/features/mob-stacking'));

  // The browser turns Space on a button into a click of its own.
  const row = main.getByRole('button', {name: 'Mob Stacking', exact: true});
  await row.focus();
  await page.keyboard.press('Space');
  await page.getByText('Mob Stacking is off').waitFor();
  assert.equal(await row.getAttribute('aria-expanded'), 'false', 'Space switches and does not open');
  await page.keyboard.press('Enter');
  assert.equal(await row.getAttribute('aria-expanded'), 'true');
});

const saving = () => visit('/tuning?q=mob%20stacking', async ({page, main, servers}) => {
  await main.getByRole('button', {name: 'Mob Stacking', exact: true}).click();
  await main.getByRole('spinbutton', {name: 'Max Stack Size'}).fill('9000');
  await page.getByRole('tab', {name: 'Worlds'}).click();
  await main.getByRole('spinbutton', {name: 'Budget, world', exact: true}).fill('34');
  servers.faults['PUT survival.test/features/mob-stacking/config'] = {status: 400, json: {error: {code: 'bad_request', message: 'Out of range'}}};
  await main.getByRole('button', {name: 'Save 2 changes'}).click();
  await page.getByText('Saved 1 of 2 changes').waitFor();
  assert.deepEqual(writes(servers), ['PUT survival.test/features/mob-stacking/config', 'PUT survival.test/worlds/world']);
  await page.getByRole('tab', {name: /^Features and tweaks/}).click();
  await main.getByText(/Out of range/).waitFor();
  assert.equal(await main.getByRole('spinbutton', {name: 'Max Stack Size'}).inputValue(), '9000');
  delete servers.faults['PUT survival.test/features/mob-stacking/config'];
  await page.keyboard.press('ControlOrMeta+S');
  await main.getByRole('button', {name: /^Save/}).waitFor({state: 'detached'});
  assert.equal(writes(servers).length, 3);
});

const running = () => visit('/console', async ({page, main, servers}) => {
  const actions = page.getByRole('group', {name: 'Actions'});
  await actions.getByRole('button', {name: 'Run Capture Profile on Survival'}).click();
  const dialog = page.getByRole('dialog', {name: 'Capture Profile on Survival'});
  await dialog.getByRole('spinbutton', {name: 'Duration'}).fill('45');
  await dialog.getByRole('button', {name: 'Run'}).click();
  await dialog.waitFor({state: 'detached'});
  const runs = page.getByRole('group', {name: 'Recent runs'});
  await runs.getByText('Done').waitFor();
  assert.deepEqual(writes(servers), ['POST survival.test/actions/capture-profile/execute']);

  await actions.getByRole('button', {name: 'Run Purge Entities on Survival'}).click();
  await page.getByRole('dialog').waitFor();
  await page.keyboard.press('Escape');
  await page.getByRole('dialog').waitFor({state: 'detached'});
  assert.equal(writes(servers).length, 1, 'Escape runs nothing');
});

const following = () => visit('/console', async ({page, main}) => {
  const log = main.getByRole('log');
  await log.waitFor();
  const below = () => log.evaluate(element => {
    let around = element;
    while (around && around.scrollHeight <= around.clientHeight + 1) around = around.parentElement;
    return around.scrollHeight - around.clientHeight - around.scrollTop;
  });
  const lines = () => log.evaluate(element => element.textContent.length);
  await page.waitForTimeout(1500);
  assert.ok(await below() < 4, 'the log opens at its end');
  const before = await lines();
  await page.waitForFunction(length => document.querySelector('[role=log]').textContent.length !== length, before);
  assert.ok(await below() < 40, 'the log follows new lines');
  await log.hover();
  await page.mouse.wheel(0, -1500);
  await main.getByRole('button', {name: /new lines?, go to the end/}).waitFor();
  const rest = await below();
  assert.ok(rest > 500);
  await main.getByRole('button', {name: /go to the end/}).click();
  await page.waitForFunction(() => !/go to the end/i.test(document.querySelector('main').innerText));
  assert.ok(await below() < 40);
});

const writing = () => visit('/plugins?tab=packs&pack=new', async ({page, main, servers}) => {
  const field = main.getByRole('textbox', {name: 'TOML content'});
  await field.focus();
  await page.keyboard.press('ControlOrMeta+Home');
  await page.keyboard.press('Tab');
  assert.match(await field.inputValue(), /^\s+schema/, 'Tab writes');
  await page.keyboard.press('Escape');
  await page.keyboard.press('Tab');
  assert.equal(await field.evaluate(element => element === document.activeElement), false, 'Tab leaves after Escape');

  const text = 'schema = "react.plugin-api/v1"\nid = "community.towns"\n\n[[metrics]]\nid = "towns"\n';
  await field.fill(text);
  await main.getByRole('link', {name: 'Back'}).click();
  await main.getByRole('button', {name: 'New pack'}).click();
  assert.equal(await field.inputValue(), text, 'the text waits');
  await field.focus();
  await page.keyboard.press('ControlOrMeta+S');
  await page.waitForURL(/pack=community\.towns/);
  assert.equal(await field.inputValue(), text);
  assert.ok(writes(servers).includes('PUT survival.test/plugin-api-packs/community.towns'));
});

(async () => {
  for (const each of [switching, saving, running, following, writing]) {
    await each();
    console.log(`${each.name}: fine`);
  }
})().catch(error => {
  console.error(error);
  process.exitCode = 1;
});
