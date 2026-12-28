const {Buffer} = require('buffer');
const path = require('path');
const fs = require('fs');

const build = process.env.BUILD_DIR || path.join(__dirname, '../../build');
const [survival] = JSON.parse(fs.readFileSync(path.join(build, 'checks/sample/index.json'), 'utf8')).saved;
const link = `https://react.test/pair#RCT3.${Buffer.from(JSON.stringify({
  v: 1, directUrl: `http://${survival.host}:${survival.port}`, relayUrl: 'wss://relay.test/react', fingerprint: survival.fingerprint,
  serverKey: survival.serverKey, tokenId: survival.tokenId, secret: 's'.repeat(43), expiresAt: '2099-01-01T12:00:00Z',
  serverName: survival.label, scopes: survival.scopes, role: 'admin', lifetimeSeconds: 2592000, label: 'Office',
})).toString('base64url')}`;

const press = (role, name) => page => page.getByRole(role, {name}).first().click({timeout: 3000});
// Servers has this menu only in Advanced.
const more = async page => {
  const button = page.getByRole('button', {name: 'More actions', exact: true});
  if (await button.count()) await button.first().click({timeout: 3000});
};
const paste = page => page.getByRole('textbox', {name: 'Pairing link'}).fill(link);

module.exports = [
  ['/fleet'], ['/fleet', 'more', more], ['/fleet', 'compare', press('combobox', 'Compare')],
  ['/fleet?compare=ticks-per-second'], ['/fleet?tag=eu'], ['/fleet?edit=s1'], ['/fleet?edit=s8'], ['/fleet?edit=s6'],
  ['/alerts'], ['/alerts', 'more', more], ['/alerts', 'severity', press('combobox', 'Severity')],
  ['/alerts?severity=critical&server=s4'], ['/settings'], ['/settings', 'language', press('button', 'English')],
  ['/settings?tab=alerts'], ['/pair'], ['/pair', 'link', paste], ['/pair?server=s1'], ['/pair?server=s6'],
  ['/server/s6'], ['/server/s8'],
];
