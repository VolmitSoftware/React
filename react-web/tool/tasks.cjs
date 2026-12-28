// What a person comes for, from the first press to the result, with the data
// of the sample servers. walk.cjs runs each of them hosted and from disk, on a
// wide window and on a phone. `go` opens an address, `at` reads it.
const assert = require('assert/strict');

const dialogOf = page => page.locator('dialog[open]');
// The latest message lies on top.
const undo = page => page.getByRole('button', {name: 'Undo'}).first();

// On a phone the dock is a tab of the content.
async function dock(page, phone, tab) {
  if (phone && tab) await page.getByRole('main').getByRole('tab', {name: tab}).click();
  return phone ? page.getByRole('main') : page.getByRole('complementary');
}

module.exports = {
  async 'see what is wrong and put it aside'({page, go, at, phone}) {
    await go('/server/s1');
    const main = page.getByRole('main');
    const row = main.getByRole('button', {name: /^Tick time, /});
    await row.click();
    assert.equal(at(), '/server/s1?problem=tick-time');
    const details = await dock(page, phone, 'Tick time');
    await details.getByRole('button', {name: 'Run Incident Playbook'}).waitFor();
    if (phone) await main.getByRole('tab', {name: 'Problems'}).click();
    await row.locator('xpath=ancestor::*[@data-group="work-row"]').getByRole('button', {name: 'Acknowledge'}).click();
    await main.getByRole('button', {name: /^Tick time.*Acknowledged/}).waitFor();
    await undo(page).click();
    await main.getByRole('button', {name: /^Tick time, Value/}).waitFor();
  },

  async 'close one thing at a time with Escape'({page, go, at}) {
    await go('/server/s1?problem=tick-time');
    await page.getByRole('contentinfo').getByRole('button', {name: /^Online/}).click();
    const name = page.getByRole('textbox', {name: 'Name'});
    await name.waitFor();
    await page.keyboard.press('Escape');
    await name.waitFor({state: 'detached'});
    assert.equal(at(), '/server/s1?problem=tick-time');
    await page.keyboard.press('Escape');
    await page.waitForFunction(() => !location.href.includes('problem='));
  },

  async 'move a limit'({page, go}) {
    await go('/settings?tab=alerts');
    const field = page.getByRole('main').getByRole('spinbutton', {name: 'Ping p95, warning above'});
    await field.fill('900');
    await field.press('Enter');
    await go('/alerts?server=s1');
    await page.getByRole('main').getByText('Tick time').first().waitFor();
    assert.equal(await page.getByRole('main').getByText('Ping p95').count(), 0, 'the alert is gone');
    await go('/settings?tab=alerts');
    assert.equal(await field.inputValue(), '900');
    await field.fill('200');
    await field.press('Enter');
  },

  async 'find a metric and look at another time'({page, go, at, phone}) {
    await go('/server/s1');
    await page.keyboard.press('ControlOrMeta+k');
    const search = dialogOf(page);
    await search.getByRole('textbox').or(search.getByRole('combobox')).or(search.getByRole('searchbox')).first().fill('gc pause');
    await search.getByText(/^GC pause/i).first().waitFor();
    await page.keyboard.press('Enter');
    await page.waitForFunction(() => /metrics\?metric=gc-pause/.test(location.href));
    const main = page.getByRole('main');
    if (phone) {
      await main.getByRole('combobox', {name: 'Time range'}).click();
      await page.getByRole('option', {name: '24h'}).click();
    } else {
      await main.getByRole('radio', {name: '24h'}).click();
    }
    await page.waitForFunction(() => document.getElementById('metric-chart')?.getAttribute('aria-valuetext')?.includes('24h'));
    assert.match(at(), /metric=gc-pause/);
  },

  async 'send a player to a place'({page, go, phone}) {
    await go('/server/s1/map?x=0&z=0&r=8');
    const details = await dock(page, phone, 'Chunk 0, 0');
    await details.getByRole('button', {name: 'Teleport'}).click();
    const asked = dialogOf(page);
    await asked.getByRole('button', {name: 'Cancel'}).click();
    await asked.waitFor({state: 'detached'});
    await details.getByRole('button', {name: 'Teleport'}).click();
    await asked.getByRole('button', {name: 'Teleport'}).click();
    await asked.waitFor({state: 'detached'});
    await page.getByText(/^Teleport of .* queued$/).first().waitFor();
  },

  async 'profile and keep the result'({page, go, at}) {
    const main = page.getByRole('main');
    await go('/server/s1/profiler');
    const start = main.getByRole('button', {name: 'Start'});
    const stop = main.getByRole('button', {name: 'Stop'});
    await start.or(stop).first().waitFor();
    if (await stop.count()) await stop.click();
    await start.click();
    await stop.waitFor();
    const save = main.getByRole('button', {name: 'Save a snapshot'});
    if (!await save.count()) await main.getByRole('button', {name: 'More actions', exact: true}).click();
    await save.or(page.getByRole('menuitem', {name: 'Save a snapshot'})).first().click();
    await page.locator('[data-toast-stack]').getByRole('button', {name: 'Open', exact: true}).first().click();
    await page.waitForFunction(() => /profiler\/snapshot\//.test(location.href));
    assert.match(at(), /^\/server\/s1\/profiler\/snapshot\//);
    await main.getByRole('tab').first().waitFor();
  },

  async 'run a command'({page, go}) {
    await go('/server/s1/console');
    const field = page.getByRole('textbox', {name: 'Command'});
    await field.fill('/say hello');
    await field.press('Enter');
    await page.getByRole('log').getByText(/hello/).first().waitFor();
    assert.equal(await field.inputValue(), '');
    await field.press('ArrowUp');
    assert.equal(await field.inputValue(), 'say hello', 'the last command comes back');
    await field.fill('');
  },

  async 'run an action'({page, go, phone}) {
    await go('/server/s1/console');
    const list = await dock(page, phone, 'Actions');
    await list.getByRole('button', {name: 'Run Purge Entities on Survival'}).click();
    const dialog = dialogOf(page);
    await dialog.getByText('Run Purge Entities on Survival?').waitFor();
    await dialog.getByRole('button', {name: 'Run'}).click();
    await dialog.waitFor({state: 'detached'});
    await list.getByRole('group', {name: 'Recent runs'}).getByText('Done').first().waitFor();
  },

  async 'switch a feature and take it back'({page, go}) {
    await go('/server/s1/tuning?q=mob%20stacking');
    const toggle = page.getByRole('main').getByRole('switch', {name: 'Mob Stacking'});
    await toggle.locator('xpath=..').getByText('Off', {exact: true}).click();
    await page.getByText('Mob Stacking is off').first().waitFor();
    await undo(page).click();
    await page.getByText('Mob Stacking is on').first().waitFor();
    assert.equal(await toggle.isChecked(), true);
  },

  async 'set the limit of a world'({page, go}) {
    await go('/server/s1/tuning?tab=worlds');
    const main = page.getByRole('main');
    const field = main.getByRole('spinbutton', {name: 'Budget, world', exact: true});
    const before = await field.inputValue();
    await field.fill('34');
    await main.getByRole('button', {name: 'Save 1 change'}).click();
    await main.getByRole('button', {name: /^Save/}).waitFor({state: 'detached'});
    await field.fill(before);
    await page.keyboard.press('ControlOrMeta+s');
    await main.getByRole('button', {name: /^Save/}).waitFor({state: 'detached'});
    assert.equal(await field.inputValue(), before);
  },

  async 'write an API pack'({page, go, at}) {
    await go('/server/s1/plugins?tab=packs&pack=new');
    const main = page.getByRole('main');
    const field = main.getByRole('textbox', {name: 'TOML content'});
    await field.fill('schema = "react.plugin-api/v1"\nid = "community.towns"\n\n[[metrics]]\nid = "towns"\n');
    await main.getByRole('button', {name: 'Install pack'}).click();
    await page.waitForFunction(() => /pack=community\.towns/.test(location.href));
    await main.getByRole('link', {name: 'Back'}).click();
    assert.equal(at(), '/server/s1/plugins?tab=packs');
    await main.getByText('community.towns').first().waitFor();
  },

  async 'name a server, forget it and take that back'({page, go, phone}) {
    await go('/fleet?edit=s4');
    const details = await dock(page, phone);
    const field = details.getByRole('textbox', {name: 'Name'});
    await field.fill('Building');
    await field.press('Enter');
    const table = page.getByRole('main').getByRole('group', {name: 'Servers'});
    if (phone) await page.getByRole('main').getByRole('tab', {name: 'Servers', exact: true}).click();
    await table.getByRole('link', {name: /^Building/}).waitFor();
    if (phone) {
      // The messages lie over the end of the page.
      const close = page.locator('[data-toast-stack]').getByRole('button', {name: 'Dismiss'});
      for (let left = await close.count(); left > 0; left--) await close.first().click();
      await page.getByRole('main').getByRole('tab', {name: 'Details'}).click();
    }
    await details.getByRole('button', {name: 'Forget server'}).click();
    await table.getByRole('link', {name: /^Building/}).waitFor({state: 'detached'});
    await undo(page).click();
    await table.getByRole('link', {name: /^Building/}).waitFor();
  },

  async 'change the theme and the language'({page, go, phone}) {
    await go('/settings');
    const main = page.getByRole('main');
    const theme = () => page.evaluate(() => document.documentElement.className);
    const pick = async name => {
      if (!phone) return main.getByRole('radio', {name}).click({force: true});
      await main.getByRole('combobox', {name: 'Theme'}).click();
      await page.getByRole('option', {name}).click();
    };
    await pick('Light');
    assert.equal(await theme(), 'light');
    await pick('Dark');
    assert.equal(await theme(), 'dark');
    await main.getByRole('button', {name: 'English'}).click();
    await page.getByRole('option', {name: /Deutsch/}).click();
    await main.getByRole('heading', {name: 'Einstellungen'}).waitFor();
    assert.equal(await page.evaluate(() => document.documentElement.lang), 'de-DE');
    await go('/server/s1/tuning');
    await main.getByText('Aus', {exact: true}).first().waitFor();
    assert.equal(await main.getByText('Off', {exact: true}).count(), 0, 'a switch speaks German');
  },
};
