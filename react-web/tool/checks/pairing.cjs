// Pairing as a person does it, on the hosted page: links one after another by
// a full load, inside the page and by paste, every way a link can fail, a
// pairing for this tab only, one that is given up, one that takes the place of
// another, a server that is forgotten and comes back, and one that only the
// relay reaches.
//   node tool/checks/pairing.cjs ['a link that fails']
const assert = require('assert/strict');
const {createHash, generateKeyPairSync, sign} = require('crypto');
const {open} = require('../page.cjs');
const sampleServers = require('../sample_api.cjs');

const site = 'https://react.test';
const refused = (code, more = {}) => ({status: 403, json: {error: {code, message: code, ...more}}});
const saved = page => page.evaluate(() => JSON.parse(localStorage.getItem('reactor.fleet') || '[]'));
const stores = page => page.evaluate(() => [localStorage, sessionStorage].map(store => JSON.stringify({...store})));
const titled = (page, name) => page.waitForFunction(
  wanted => document.title.replace(/^\(\d+\) /, '') === `${wanted} \u00b7 React Web`, name,
);
const headed = (page, name) => page.getByRole('heading', {name, exact: true}).waitFor();
const press = (page, name) => page.getByRole('button', {name, exact: true}).click();
const said = (page, text) => page.getByText(text, {exact: true}).first().waitFor();

// Survival behind a relay that wss://relay.test/react names. Its key is made
// here, because the server has to sign. `lines` holds the open connections of
// the page, `opened` when each one came and `asked` when each call came first.
function relay(survival, api) {
  const {publicKey, privateKey} = generateKeyPairSync('ed25519');
  const spki = publicKey.export({type: 'spki', format: 'der'});
  const serverKey = spki.toString('base64url');
  const fingerprint = createHash('sha256').update(spki).digest('hex');
  const lines = new Set();
  const opened = [];
  const asked = {};
  const answer = async ({method, path, headers = {}, body}) => {
    asked[`${method} ${path.replace('/api/v1/', '')}`] ??= Date.now();
    const request = {method: () => method, headers: () => ({authorization: headers.Authorization}), postData: () => body, postDataJSON: () => JSON.parse(body)};
    const {status, json, body: bytes} = await api(new URL(path, `https://${survival.host}`), request) ?? {status: 502, json: {}};
    const text = (json ? JSON.stringify(json) : String(bytes)).replaceAll(survival.fingerprint, fingerprint);
    const challenge = headers['X-React-Challenge'];
    return {status, body: text ? JSON.parse(text) : {error: {message: 'non-json response'}}, headers: challenge ? {
      'X-React-Server-Key': serverKey,
      'X-React-Proof': sign(null, Buffer.from(`react-web-proof/1 ${challenge}`), privateKey).toString('base64url'),
    } : {}};
  };
  return {
    lines, opened, asked, serverKey, fingerprint,
    take: line => {
      lines.add(line);
      opened.push(Date.now());
      line.onClose(() => lines.delete(line));
      line.onMessage(async message => {
        const {type, requestId, payload} = JSON.parse(message);
        if (type === 'subscribe') line.send(JSON.stringify({type: 'status', serverId: fingerprint, payload: {online: true}}));
        if (type === 'route') line.send(JSON.stringify({type: 'data', serverId: fingerprint, requestId, payload: await answer(payload)}));
      });
    },
  };
}

// The sample servers with `POST /pair`. `answers` holds one answer for a
// server, `held` a promise that its answer waits for.
function world({keep = () => false, expired = null} = {}) {
  const servers = sampleServers();
  const byName = Object.fromEntries(servers.saved.map(entry => [entry.label, entry]));
  // The secret of each link and when it ends, as the server knows it.
  const secrets = new Map();
  const answers = {};
  const held = {};
  const sent = [];
  let links = 0;

  const link = (name, {minutes = 10, ...other} = {}) => {
    const {host, port, fingerprint, serverKey, scopes, role} = byName[name];
    links++;
    const secret = String(links).padStart(43, 's');
    const ends = Date.now() + minutes * 60000;
    secrets.set(secret, ends);
    const code = Buffer.from(JSON.stringify({
      v: 1, directUrl: `https://${host}:${port}`, fingerprint, serverKey, tokenId: `tok_${String(links).padStart(16, 'l')}`, secret,
      expiresAt: new Date(ends).toISOString(), serverName: name, scopes, role,
      lifetimeSeconds: 30 * 86400, ...other,
    })).toString('base64url');
    return `${site}/pair#RCT3.${code}`;
  };
  const pair = async (entry, body) => {
    sent.push(body);
    await held[entry.label];
    if (answers[entry.label]) return answers[entry.label];
    const ends = secrets.get(body.secret);
    if (!secrets.delete(body.secret)) return refused('pairing_used');
    if (ends < Date.now()) return refused('pairing_expired');
    return {status: 200, json: {data: {
      token: entry.bearer, tokenId: entry.tokenId, scopes: entry.scopes, role: entry.role, fingerprint: entry.fingerprint,
      serverName: entry.label, expiresAt: new Date(Date.now() + 30 * 86400000).toISOString(), lifetimeSeconds: 30 * 86400,
    }}};
  };
  // When the page has asked an address that a firewall swallows.
  const silent = [];
  const api = (url, request) => {
    if (url.hostname === 'silent.test') {
      silent.push(Date.now());
      return new Promise(() => {});
    }
    const entry = servers.saved.find(({host}) => host === url.hostname);
    if (entry && url.pathname.endsWith('/pair')) {
      return servers.down.has(entry.host) ? null : pair(entry, request.postDataJSON());
    }
    if (entry && request.headers().authorization === 'Bearer tok_beforexxxxxxxxxx.before') {
      return {status: 401, json: {error: {code: 'token_revoked', message: 'The pairing ended.'}}};
    }
    return servers.options.api(url, request);
  };
  const far = relay(byName.Survival, api);
  return {
    ...servers, link, answers, held, sent, far, silent,
    options: {
      ...servers.options, hosted: true, at: '/pair', api,
      sockets: (url, line) => (url.hostname === 'relay.test' ? far.take(line) : servers.options.sockets(url, line)),
      storage: {'reactor.fleet': JSON.stringify(servers.saved.filter(keep).map(entry => (
        entry.label === expired ? {...entry, bearer: 'tok_beforexxxxxxxxxx.before', tokenId: 'tok_beforexxxxxxxxxx'} : entry)))},
    },
  };
}

async function scene(name, setup, act) {
  const here = world(setup);
  const {browser, context, page, problems} = await open(here.options);
  page.setDefaultTimeout(10000);
  try {
    await page.getByRole('main').waitFor();
    await act({...here, context, page});
    // A refusal is an error for the browser, not for the page.
    assert.deepEqual(problems.filter(problem => !/Failed to load resource|WebSocket connection/.test(problem)), []);
    console.log(name);
  } catch (error) {
    console.error(`${name}, at ${page.url()}\n${await page.locator('main').innerText().catch(() => '')}\n`);
    throw error;
  } finally {
    await browser.close();
  }
}

// Its place is open, and it answers.
const live = async (page, name) => {
  await titled(page, `Now, ${name}`);
  await page.getByRole('contentinfo').getByRole('button', {name: 'Online'}).waitFor();
};
const codeGone = async page => {
  assert.equal(page.url().includes('RCT3'), false, 'the code stays in the address');
  assert.equal(page.url(), `${site}/pair`);
};

const scenes = [
  ['links one after another', {}, async ({page, link}) => {
    await page.goto('about:blank');
    await page.goto(link('Survival'));
    await headed(page, 'Pair Survival');
    await codeGone(page);
    await press(page, 'Pair');
    await live(page, 'Survival');
    await page.goBack();
    await page.waitForTimeout(100);
    assert.equal(page.url().includes('RCT3'), false, 'the code stays in the history');

    await page.goto(`${site}/pair`);
    await headed(page, 'Pair a server');
    const inside = link('Creative');
    await page.evaluate(to => { location.hash = to; }, inside.split('#')[1]);
    await headed(page, 'Pair Creative');
    await codeGone(page);
    // A second link while the first one stands there.
    await page.evaluate(to => { location.hash = to; }, link('Network').split('#')[1]);
    await headed(page, 'Pair Network');
    await codeGone(page);
    await press(page, 'Pair');
    await titled(page, 'Now, Network');

    await page.goto(`${site}/pair`);
    await page.getByRole('textbox', {name: 'Pairing link'}).fill(inside);
    await headed(page, 'Pair Creative');
    await page.keyboard.press('Enter');
    await live(page, 'Creative');
    assert.deepEqual((await saved(page)).map(({label}) => label).slice(0, 2), ['Survival', 'Network']);
    assert.equal((await saved(page)).some(({label}) => label === 'Creative'), true);
  }],

  ['a link that fails', {}, async ({page, link, answers, down, sent}) => {
    const paste = async text => {
      const field = page.getByRole('textbox', {name: 'Pairing link'});
      await field.fill(text);
    };
    await paste(`${site}/pair`);
    await page.keyboard.press('Enter');
    await said(page, 'This is not a pairing link.');
    await page.goto('about:blank');
    await page.goto(`${site}/pair#RCT3.broken`);
    await said(page, 'This is not a pairing link.');
    await codeGone(page);

    // Only a new link helps, so its field is back.
    for (const [answer, words] of [
      [refused('pairing_used'), 'This link was already used.'],
      [refused('pairing_expired'), 'This link expired.'],
      [refused('pairing_revoked'), 'This link was revoked.'],
      [refused('pairing_unknown'), 'The server does not know this link.'],
      [{status: 200, json: {data: {fingerprint: '0'.repeat(64)}}}, 'A different server answered.'],
    ]) {
      answers.Survival = answer;
      await paste(link('Survival'));
      await press(page, 'Pair');
      await said(page, words);
      await page.getByRole('textbox', {name: 'Pairing link'}).waitFor();
    }
    delete answers.Survival;
    let before = sent.length;
    await paste(link('Survival', {minutes: -1}));
    await press(page, 'Pair');
    await said(page, 'This link expired.');
    assert.equal(sent.length, before + 1, 'the server says whether a link is over');
    before = sent.length;
    await paste(link('Survival', {directUrl: 'http://survival.test:9696'}));
    await press(page, 'Pair');
    await said(page, 'The browser blocked the connection to your server.');
    assert.equal(sent.length, before, 'nothing goes out without HTTPS');

    // The link still works, so Pair stays.
    await paste(link('Survival', {directUrl: 'https://192.168.1.5:9696'}));
    await press(page, 'Pair');
    await said(page, 'The browser blocked the connection to your server.');
    await press(page, 'Cancel');
    await paste(link('Survival'));
    for (const [answer, words] of [
      [refused('origin_not_allowed', {origin: site, configKey: 'allowedOrigins', configFile: 'plugins/React/web.toml'}), 'The server does not accept this page\'s address.'],
      [{status: 429, json: {error: {code: 'rate_limited'}}}, 'The server is busy.'],
      [{status: 400, json: {error: {code: 'bad_request'}}}, 'The server refused the link.'],
    ]) {
      answers.Survival = answer;
      await press(page, 'Pair');
      await said(page, words);
    }
    down.add('survival.test');
    await press(page, 'Pair');
    await said(page, 'The server did not answer.');
    down.clear();
    delete answers.Survival;
    await press(page, 'Pair');
    await live(page, 'Survival');
  }],

  ['the name of the browser', {}, async ({page, link, sent}) => {
    await page.getByRole('textbox', {name: 'Pairing link'}).fill(link('Survival'));
    await press(page, 'Details');
    const name = page.getByRole('textbox', {name: 'Browser name'});
    assert.match(await name.inputValue(), /Chrom/);
    await name.fill('Office');
    await name.press('Enter');
    await live(page, 'Survival');
    assert.deepEqual(sent.map(({client}) => client), ['Office']);
  }],

  ['a pairing for this tab', {}, async ({context, page, link}) => {
    await page.getByRole('textbox', {name: 'Pairing link'}).fill(link('Survival'));
    await page.getByRole('main').getByText('Off', {exact: true}).click();
    assert.equal(await page.getByRole('switch', {name: 'Remember this browser'}).isChecked(), false);
    await press(page, 'Pair');
    await live(page, 'Survival');
    const [local, tab] = await stores(page);
    const token = 'samplesamplesample';
    assert.equal(local.includes(token), false, 'the token is kept for good');
    assert.equal(tab.includes(token), true, 'the tab has no token');
    await page.reload();
    await live(page, 'Survival');
    const other = await context.newPage();
    await other.goto(`${site}/fleet`);
    await other.getByRole('main').getByText('Pairing ended', {exact: true}).waitFor();
    await other.close();
  }],

  ['a pairing that is given up', {}, async ({page, link, held}) => {
    let answer;
    held.Survival = new Promise(resolve => { answer = resolve; });
    await page.getByRole('textbox', {name: 'Pairing link'}).fill(link('Survival'));
    await press(page, 'Pair');
    await page.getByRole('button', {name: 'Pairing with Survival'}).waitFor();
    await press(page, 'Cancel');
    await headed(page, 'Pair a server');
    answer();
    await said(page, 'Survival is paired');
    await page.waitForTimeout(300);
    await codeGone(page);
    // The notice of the first problem has a button with this name as well.
    await page.getByRole('button', {name: 'Open', exact: true}).last().click();
    await live(page, 'Survival');
  }],

  ['a pairing that takes the place of another', {keep: ({label}) => label !== 'Old test'}, async ({page, link}) => {
    const before = await saved(page);
    await page.goto('about:blank');
    await page.goto(link('Creative'));
    await press(page, 'Pair');
    await live(page, 'Creative');
    const after = await saved(page);
    const kept = after.slice(0, before.length);
    assert.deepEqual(kept.map(({id, label}) => [id, label]), before.map(({id, label}) => [id, label]));
    assert.equal(new URL(page.url()).pathname, `/server/${before.find(({label}) => label === 'Creative').id}`);
  }],

  ['pairing again where it ended', {keep: ({label}) => label !== 'Old test', expired: 'Survival'}, async ({page, link, saved: [survival]}) => {
    await page.goto(`${site}/server/${survival.id}`);
    await said(page, 'The pairing with Survival ended.');
    await page.getByRole('textbox', {name: 'Pairing link'}).fill(link('Survival'));
    await press(page, 'Pair');
    await live(page, 'Survival');
    assert.equal(new URL(page.url()).pathname, `/server/${survival.id}`);
    const [entry] = await saved(page);
    assert.equal(entry.bearer, survival.bearer);
  }],

  ['a server that is forgotten and comes back', {keep: ({label}) => label !== 'Old test'}, async ({page, saved: [survival], calls}) => {
    await page.goto(`${site}/fleet?edit=${survival.id}`);
    // The first answer of the proxy adds the two servers behind it.
    await page.waitForFunction(() => JSON.parse(localStorage.getItem('reactor.fleet')).length === 5);
    const tags = page.getByRole('textbox', {name: 'Tags'});
    await tags.fill('eu, main');
    await tags.press('Enter');
    const before = await saved(page);
    const [localBefore] = await stores(page);
    await press(page, 'Forget server');
    await page.waitForFunction(id => !JSON.parse(localStorage.getItem('reactor.fleet')).some(entry => entry.id === id), survival.id);
    assert.equal((await stores(page)).join('').includes(survival.tokenId), false, 'the token of a forgotten server stays');
    // The message about the tags offers its own, below the newest one.
    await page.getByRole('button', {name: 'Undo', exact: true}).first().click();
    await page.waitForFunction(id => JSON.parse(localStorage.getItem('reactor.fleet')).some(entry => entry.id === id), survival.id);
    assert.deepEqual(await saved(page), before);
    const tagsIn = store => JSON.parse(store)['reactor.fleet.tags'];
    assert.equal(tagsIn((await stores(page))[0]), tagsIn(localBefore));
    assert.match(tagsIn(localBefore), /"eu","main"/);
    await page.goto(`${site}/server/${survival.id}`);
    await live(page, 'Survival');

    // The server hears of it once the notice with its Undo has gone.
    const ended = () => calls.filter(call => call === 'DELETE survival.test/token').length;
    await page.goto(`${site}/fleet?edit=${survival.id}`);
    await press(page, 'Forget server');
    const notice = page.locator('[data-toast-stack]');
    await notice.getByRole('button', {name: 'Undo', exact: true}).waitFor();
    await page.waitForTimeout(300);
    assert.equal(ended(), 0, 'the pairing ends while Undo is there');
    await notice.getByRole('button', {name: 'Dismiss'}).first().click();
    for (let wait = 0; wait < 50 && ended() === 0; wait++) await page.waitForTimeout(100);
    assert.equal(ended(), 1, 'the pairing goes on at the server');
  }],

  ['a server that only the relay reaches', {}, async ({page, link, far, silent, calls}) => {
    const {serverKey, fingerprint} = far;
    const relayUrl = 'wss://relay.test/react';
    await page.getByRole('textbox', {name: 'Pairing link'})
      .fill(link('Survival', {directUrl: 'https://silent.test:9696', relayUrl, serverKey, fingerprint}));
    await press(page, 'Pair');
    await live(page, 'Survival');
    // The page gives the silent address 3 seconds, and does not wait for them.
    for (const [call, since] of [['POST pair', silent[0]], ['GET metrics?compact=1', silent[1]]]) {
      const wait = far.asked[call] - since;
      assert.ok(wait < 2500, `${call} waits ${wait} ms for the silent address`);
    }

    // The relay restarts.
    const before = far.opened.length;
    const left = Date.now();
    for (const line of far.lines) await line.close({code: 4012});
    while (far.opened.length === before) await page.waitForTimeout(20);
    const back = far.opened[before] - left;
    assert.ok(back >= 190 && back < 2000, `the page is back after ${back} ms`);
    const asked = calls.length;
    while (calls.length === asked) await page.waitForTimeout(20);
    await live(page, 'Survival');

    await page.goto(`${site}/fleet?edit=${(await saved(page))[0].id}`);
    await page.getByRole('complementary').getByText('Relay', {exact: true}).waitFor();
    await press(page, 'Forget server');
    await page.locator('[data-toast-stack]').getByRole('button', {name: 'Dismiss'}).first().click();
    for (let wait = 0; wait < 50 && !calls.includes('DELETE survival.test/token'); wait++) await page.waitForTimeout(100);
    assert.ok(calls.includes('DELETE survival.test/token'), 'the pairing goes on at the server');
  }],
];

(async () => {
  const only = process.argv[2];
  for (const [name, setup, act] of scenes) if (!only || name === only) await scene(name, setup, act);
})().catch(error => {
  console.error(error);
  process.exitCode = 1;
});
