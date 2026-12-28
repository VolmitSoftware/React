const {snapshots} = require('./sample.cjs')('survival');

const [profile, picture] = ['profile', 'heatmap'].map(kind => snapshots.find(({meta}) => meta.kind === kind).meta.id);

const tap = (role, name) => page => page.getByRole('main').getByRole(role, {name}).first().click({timeout: 3000});
const menu = (role, name) => async page => {
  await tap(role, name)(page);
  await page.getByRole(role === 'combobox' ? 'listbox' : 'menu', {includeHidden: false}).last().waitFor();
};
const more = menu('button', 'More actions');
const question = (open, item) => async page => {
  await open(page);
  await page.getByRole('menuitem', {name: item}).click();
  await page.locator('dialog[open]').waitFor();
};
// The menu of a row comes with the pointer.
const ofRow = async page => {
  await page.getByRole('main').getByRole('link', {name: /^Before the update, /}).hover();
  await menu('button', /^More actions, /)(page);
};
const teleport = async page => {
  // A tab on a phone, a button where the panel would lie over the map.
  const main = page.getByRole('main');
  const details = main.getByRole('tab', {name: /^Chunk /}).or(main.getByRole('button', {name: 'Details', exact: true}));
  if (await details.count()) await details.click();
  await page.getByRole('button', {name: 'Teleport', exact: true}).click({timeout: 3000});
  await page.locator('dialog[open]').waitFor();
};
const clear = async page => {
  await tap('button', 'Stop')(page);
  await page.getByRole('main').getByRole('button', {name: 'Start'}).waitFor();
  await question(more, /^Clear /)(page);
};
// On a phone this shows the tab with the details.
const row = name => tap('button', name);

module.exports = [
  ['/server/s1/map'], ['/server/s1/map?x=0&z=0&r=8'], ['/server/s1/map?x=0&z=0&r=1875000'],
  ['/server/s1/map', 'heatmaps', menu('combobox', 'Heatmap')],
  ['/server/s1/map', 'go to a place', question(more, 'Go to a place')],
  ['/server/s1/map?x=0&z=0&r=8', 'teleport', teleport],
  ['/server/s1/profiler'], ['/server/s1/profiler', 'more', more], ['/server/s1/profiler', 'a plugin', row(/^Iris, /)],
  ['/server/s1/profiler?view=methods'], ['/server/s1/profiler?view=methods&owner=Iris'],
  ['/server/s1/profiler?view=tree'], ['/server/s1/profiler?view=tree&owner=Iris'],
  ['/server/s1/profiler?view=flame'], ['/server/s1/profiler?view=threads'],
  ['/server/s1/profiler?tab=snapshots'],
  ['/server/s1/profiler?tab=snapshots', 'kinds', menu('combobox', 'Kind')],
  ['/server/s1/profiler?tab=snapshots', 'delete', question(ofRow, 'Delete')],
  [`/server/s1/profiler/snapshot/${profile}`], [`/server/s1/profiler/snapshot/${profile}`, 'more', more],
  [`/server/s1/profiler/snapshot/${picture}`], [`/server/s1/profiler/snapshot/${picture}`, 'more', more],
  ['/server/s1/profiler/snapshot/gone'],
  // The last one, as the profiler is off from here.
  ['/server/s1/profiler', 'clear', clear],
];
