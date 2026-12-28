const pack = require('./sample.cjs')('survival')['plugin-api-packs'].packs[0].id;

const tap = (role, name) => page => page.getByRole('main').getByRole(role, {name}).first().click();
const menu = name => async page => {
  await tap('button', name)(page);
  await page.getByRole('menu').waitFor();
};
const preset = async page => {
  // One of the actions on a phone.
  const apart = await page.getByRole('main').getByRole('button', {name: 'Preset'}).count();
  await menu(apart ? 'Preset' : 'More actions')(page);
  if (!apart) await page.getByRole('menuitem', {name: 'Preset'}).click();
  await page.getByRole('menuitem', {name: 'Balanced'}).click();
  await page.locator('dialog[open]').waitFor();
};
const edited = async page => {
  await page.getByRole('main').getByRole('spinbutton', {name: 'Panic, world', exact: true}).fill('1');
  await page.getByText(/Has to be above/).waitFor();
};

module.exports = [
  ['/server/s1/console'],
  ['/server/s1/console', 'more', menu('More actions')],
  ['/server/s1/console?action=purge-entities', 'an action that asks', page => page.locator('dialog[open]').waitFor()],
  ['/server/s1/tuning'],
  ['/server/s1/tuning', 'preset', preset],
  ['/server/s1/tuning', 'more', menu('More actions')],
  ['/server/s1/tuning?q=mob%20stacking'],
  ['/server/s1/tuning?q=no%20such%20thing'],
  ['/server/s1/tuning?tab=worlds'],
  ['/server/s1/tuning?tab=worlds', 'a limit that is wrong', edited],
  ['/server/s1/tuning?tab=config'],
  ['/server/s1/plugins'], ['/server/s1/plugins/Iris'],
  ['/server/s1/plugins?tab=packs'],
  ['/server/s1/plugins?tab=packs', 'more', menu('More actions')],
  [`/server/s1/plugins?tab=packs&pack=${pack}`],
  ['/server/s1/plugins?tab=packs&pack=new'],
];
