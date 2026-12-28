const keys = combination => page => page.keyboard.press(combination);

module.exports = [
  ['/server/s1', 'search', keys('ControlOrMeta+k')],
  ['/server/s1', 'shortcuts', keys('F1')],
  ['/server/s1', 'connection', page => page.getByRole('contentinfo').getByRole('button').first().click({timeout: 3000})],
  ['/server/s1', 'agent access', page => page.getByRole('contentinfo').getByRole('button').last().click({timeout: 3000})],
  ['/server/s1', 'side column', keys('ControlOrMeta+b'), 760],
  ['/server/s6'], ['/server/gone'], ['/nothing'],
];
