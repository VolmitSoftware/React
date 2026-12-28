// Presses the button `name` of the middle, the first one where there are more.
const press = name => page => page.getByRole('main').getByRole('button', {name}).first().click({timeout: 3000});
const look = text => page => page.locator('#metric-search').fill(text);

module.exports = [
  ['/server/s1'], ['/server/s1?problem=tick-time'], ['/server/s1?problem=gone'], ['/server/s4'],
  ['/server/s1', 'more', press('More actions')],
  ['/server/s1?problem=ticks-per-second', 'dock', async page => {
    const tab = page.getByRole('tab', {name: 'Low TPS'});
    if (await tab.count()) await tab.click();
  }],
  ['/server/s1/metrics'], ['/server/s1/metrics?metric=tick-time'], ['/server/s1/metrics?group=all'],
  ['/server/s1/metrics?group=memory'], ['/server/s1/metrics?group=host'], ['/server/s1/metrics?group=world'],
  ['/server/s1/metrics?group=players'], ['/server/s1/metrics?group=plugins'], ['/server/s1/metrics?group=react'],
  ['/server/s1/metrics', 'search', look('disk')], ['/server/s1/metrics', 'search without a hit', look('zzz')],
];
