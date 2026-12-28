import assert from 'node:assert/strict';
import { randomBytes } from 'node:crypto';
import { createServer } from 'node:http';
import { afterEach, test } from 'node:test';
import { acceptOf, dial, proofOf, TEXTS, Wire } from '../core.mjs';
import { exchangeOn, KEY, ORIGIN, Page, Port, PORT, surface, until } from './bench.mjs';

/** @type {import('../core.mjs').Exchange[]} */
const running = [];
const start = (port, options) => {
  const exchange = exchangeOn(port, options);
  running.push(exchange);
  return exchange;
};
afterEach(() => {
  for (const exchange of running.splice(0)) exchange.close();
});

const refusedWith = async (port, headers, options = {}) => {
  await assert.rejects(dial(await port.connect(), PORT, headers, options), /closed/);
};

test('a page with the key gets the calls and its answers come back', async () => {
  const port = new Port();
  const exchange = start(port);
  await until(() => port.held !== null);
  const page = await Page.open(port, { answer: (call) => ({ data: { was: call.tool, ...call.arguments } }) });
  const answer = await exchange.call('demo_edit', { name: 'x' });
  assert.deepEqual(answer, { data: { was: 'demo_edit', name: 'x' } });
  assert.deepEqual(page.heard.map((message) => message.type), ['challenge', 'welcome', 'call']);
});

test('the program proves the key as well', async () => {
  const port = new Port();
  start(port);
  await until(() => port.held !== null);
  const page = await Page.open(port);
  await until(() => page.ready);
  const [challenge, welcome] = page.heard;
  assert.equal(welcome.proof, proofOf(KEY, 'demo', 'hub', page.nonce, challenge.nonce));
  assert.equal(welcome.surface, 'mark-1');
});

test('a wrong key is cut off and hears nothing but a random number', async () => {
  const port = new Port();
  const exchange = start(port);
  await until(() => port.held !== null);
  const good = await Page.open(port, { answer: () => ({ data: { page: 'good' } }) });
  await until(() => good.ready);
  const bad = await Page.open(port, { key: randomBytes(32).toString('base64url') });
  await until(() => bad.closed);
  assert.equal(bad.code, 4401);
  assert.deepEqual(bad.heard.map((message) => Object.keys(message)), [['type', 'nonce']]);
  assert.equal(good.closed, false);
  assert.deepEqual(await exchange.call('demo_project', {}), { data: { page: 'good' } });
});

test('every connection gets a random number of its own', async () => {
  const port = new Port();
  start(port);
  await until(() => port.held !== null);
  const pages = [await Page.open(port), await Page.open(port)];
  await until(() => pages.every((page) => page.heard.length > 0));
  assert.notEqual(pages[0].heard[0].nonce, pages[1].heard[0].nonce);
  assert.equal(Buffer.from(pages[0].heard[0].nonce, 'base64url').length, 32);
});

test('other origins, hosts, paths and plain requests get no answer at all', async () => {
  const port = new Port();
  start(port);
  await until(() => port.held !== null);
  await refusedWith(port, { Origin: 'https://evil.example' });
  await refusedWith(port, { Origin: 'null' });
  await refusedWith(port, { Origin: ORIGIN, Host: 'evil.example' });
  await refusedWith(port, { Origin: ORIGIN, Host: `127.0.0.1:${PORT + 1}` });
  await refusedWith(port, { Origin: ORIGIN, Host: `127.0.0.1.evil.example:${PORT}` });
  await refusedWith(port, { Origin: ORIGIN }, { path: '/other' });
  for (const text of [
    `GET / HTTP/1.1\r\nHost: 127.0.0.1:${PORT}\r\n\r\n`,
    `OPTIONS / HTTP/1.1\r\nHost: 127.0.0.1:${PORT}\r\nOrigin: ${ORIGIN}\r\n\r\n`,
    'nonsense\r\n\r\n',
  ]) {
    const socket = await port.connect();
    let heard = '';
    let ended = false;
    socket.on('data', (part) => (heard += part));
    socket.on('end', () => (ended = true));
    socket.write(text);
    await until(() => ended, text);
    assert.equal(heard, '');
  }
});

test('localhost is accepted as a name of this computer', async () => {
  const port = new Port();
  start(port);
  await until(() => port.held !== null);
  const page = await Page.open(port, { headers: { Origin: ORIGIN, Host: `localhost:${PORT}` } });
  await until(() => page.ready);
});

test('a page from disk is told by null or file://', async () => {
  for (const own of ['null', 'file://']) {
    const port = new Port();
    start(port, { origin: own });
    await until(() => port.held !== null);
    for (const origin of ['null', 'file://']) {
      const page = await Page.open(port, { headers: { Origin: origin } });
      await until(() => page.ready);
    }
    await refusedWith(port, { Origin: ORIGIN });
  }
});

test('a page cannot pass as a program nor a program as a page', async () => {
  const port = new Port();
  start(port);
  await until(() => port.held !== null);
  const page = await Page.open(port, { role: 'peer' });
  await until(() => page.closed);
  const program = await Page.open(port, { role: 'page', headers: {} });
  await until(() => program.closed);
  assert.deepEqual([...page.heard, ...program.heard], []);
});

test('a message out of turn ends the handshake', async () => {
  const port = new Port();
  start(port);
  await until(() => port.held !== null);
  for (const message of [
    { type: 'ready', surface: 'mark-1' },
    { type: 'proof', proof: 'x' },
    { type: 'call', id: 1, tool: 'demo_project', arguments: {} },
    { type: 'hello', link: 2, role: 'page', nonce: 'x'.repeat(43) },
    { type: 'hello', link: 1, role: 'page', nonce: 'short' },
    { type: 'hello', link: 1, role: 'page' },
  ]) {
    const page = await Page.open(port, { silent: true });
    page.wire.send(message);
    await until(() => page.closed, JSON.stringify(message));
    assert.deepEqual(page.heard, []);
  }
});

test('before the proof a message has 4 KiB', async () => {
  const port = new Port();
  start(port);
  await until(() => port.held !== null);
  const page = await Page.open(port, { silent: true });
  page.wire.send({ type: 'hello', link: 1, role: 'page', nonce: 'x'.repeat(5000) });
  await until(() => page.closed);
  assert.equal(page.code, 1009);
});

test('a handshake that stands still ends after 10 seconds', async (t) => {
  const port = new Port();
  start(port);
  await until(() => port.held !== null);
  t.mock.timers.enable({ apis: ['setTimeout'] });
  const page = await Page.open(port, { silent: true });
  t.mock.timers.tick(9999);
  await new Promise((done) => setImmediate(done));
  assert.equal(page.closed, false);
  t.mock.timers.tick(1);
  await until(() => page.closed);
});

test('the oldest of more than 16 unproven connections goes first', async () => {
  const port = new Port();
  start(port);
  await until(() => port.held !== null);
  const pages = [];
  for (let at = 0; at < 17; at += 1) pages.push(await Page.open(port, { silent: true }));
  await until(() => pages[0].closed);
  assert.equal(pages.filter((page) => page.closed).length, 1);
});

test('a second page takes the access and the first is told', async () => {
  const port = new Port();
  const exchange = start(port);
  await until(() => port.held !== null);
  const first = await Page.open(port, { answer: () => null });
  await until(() => first.ready);
  const lost = exchange.call('demo_edit', { name: 'x' });
  await until(() => first.heard.at(-1).type === 'call');
  const second = await Page.open(port, { answer: () => ({ data: { page: 2 } }) });
  await until(() => first.closed);
  assert.deepEqual(first.heard.at(-1), { type: 'taken' });
  assert.equal(first.code, 4409);
  assert.deepEqual(await lost, { error: TEXTS.lost });
  assert.equal(second.closed, false);
  assert.deepEqual(await exchange.call('demo_project', {}), { data: { page: 2 } });
});

test('without a page a call waits 5 seconds and says what to do', async (t) => {
  const port = new Port();
  const exchange = start(port);
  await until(() => port.held !== null);
  t.mock.timers.enable({ apis: ['setTimeout'] });
  let answer = null;
  exchange.call('demo_project', {}).then((value) => (answer = value));
  await new Promise((done) => setImmediate(done));
  t.mock.timers.tick(4999);
  await new Promise((done) => setImmediate(done));
  assert.equal(answer, null);
  t.mock.timers.tick(1);
  await until(() => answer !== null);
  assert.match(answer.error, /Open Demo Editor/);
  assert.match(answer.error, /Agent access \(MCP\)/);
});

test('a page that comes within the 5 seconds gets the call', async () => {
  const port = new Port();
  const exchange = start(port);
  await until(() => port.held !== null);
  const answer = exchange.call('demo_project', {});
  await Page.open(port, { answer: () => ({ data: { late: true } }) });
  assert.deepEqual(await answer, { data: { late: true } });
});

test('other tools on the page ask for a new download', async () => {
  const port = new Port();
  const exchange = start(port);
  await until(() => port.held !== null);
  const page = await Page.open(port, { mark: 'mark-2' });
  const answer = await exchange.call('demo_project', {});
  assert.match(answer.error, /Download demo-mcp\.mjs again/);
  assert.equal(page.heard.some((message) => message.type === 'call'), false);
});

test('a call that is cancelled or late is cancelled on the page', async (t) => {
  const port = new Port();
  const exchange = start(port);
  await until(() => port.held !== null);
  const page = await Page.open(port, { answer: () => null });
  await until(() => page.ready);
  const stop = new AbortController();
  const cancelled = exchange.call('demo_project', {}, stop.signal);
  await until(() => page.heard.at(-1).type === 'call');
  const id = page.heard.at(-1).id;
  stop.abort();
  assert.deepEqual(await cancelled, { error: TEXTS.late });
  await until(() => page.heard.at(-1).type === 'cancel');
  assert.equal(page.heard.at(-1).id, id);

  t.mock.timers.enable({ apis: ['setTimeout'] });
  const late = exchange.call('demo_project', {});
  await until(() => page.heard.at(-1).type === 'call');
  t.mock.timers.tick(190_000);
  assert.deepEqual(await late, { error: TEXTS.late });
});

test('an answer to nothing and a broken answer do no harm', async () => {
  const port = new Port();
  const exchange = start(port);
  await until(() => port.held !== null);
  const page = await Page.open(port, { answer: () => ({}) });
  await until(() => page.ready);
  page.wire.send({ type: 'answer', id: 99, data: {} });
  page.wire.send({ type: 'something' });
  assert.deepEqual(await exchange.call('demo_project', {}), { error: TEXTS.broken });
});

test('a second program passes its calls through the first', async () => {
  const port = new Port();
  const first = start(port);
  await until(() => port.held !== null);
  const second = start(port);
  await Page.open(port, { answer: (call) => ({ data: call.arguments }) });
  const answers = await Promise.all([first.call('demo_edit', { name: 'a' }), second.call('demo_edit', { name: 'b' })]);
  assert.deepEqual(answers, [{ data: { name: 'a' } }, { data: { name: 'b' } }]);
});

test('a second program with other tools is told so, the first goes on', async () => {
  const port = new Port();
  const first = start(port);
  await until(() => port.held !== null);
  const second = start(port, { surface: { ...surface, mark: 'mark-0' } });
  await Page.open(port);
  assert.match((await second.call('demo_project', {})).error, /Download demo-mcp\.mjs again/);
  assert.deepEqual(await first.call('demo_project', {}), { data: {} });
});

test('a cancelled call of the second program reaches the page', async () => {
  const port = new Port();
  start(port);
  await until(() => port.held !== null);
  const second = start(port);
  const page = await Page.open(port, { answer: () => null });
  await until(() => page.ready);
  const stop = new AbortController();
  const answer = second.call('demo_project', {}, stop.signal);
  await until(() => page.heard.at(-1).type === 'call');
  stop.abort();
  assert.deepEqual(await answer, { error: TEXTS.late });
  await until(() => page.heard.at(-1).type === 'cancel');
});

test('when the first program ends, one of the others takes the port', async () => {
  const port = new Port();
  const first = start(port);
  await until(() => port.held !== null);
  const others = [start(port), start(port)];
  const page = await Page.open(port, { answer: () => null });
  await until(() => page.ready);
  const lost = others[0].call('demo_edit', { name: 'x' });
  await until(() => page.heard.at(-1).type === 'call');
  const before = port.held;
  first.close();
  assert.deepEqual(await lost, { error: TEXTS.lost });
  await until(() => port.held !== null && port.held !== before);
  await until(() => page.closed);
  await Page.open(port, { answer: () => ({ data: { again: true } }) });
  assert.deepEqual(await others[0].call('demo_project', {}), { data: { again: true } });
  assert.deepEqual(await others[1].call('demo_project', {}), { data: { again: true } });
});

test('a port that belongs to something else is named', async () => {
  const port = new Port();
  port.stranger = true;
  const exchange = start(port);
  const answer = await exchange.call('demo_project', {});
  assert.match(answer.error, new RegExp(`Port ${PORT}`));
});

test('a program with another key is not used, and its port is taken once it ends', async (t) => {
  const port = new Port();
  const stale = start(port, { key: randomBytes(32).toString('base64url') });
  await until(() => port.held !== null);
  t.mock.timers.enable({ apis: ['setTimeout'] });
  const fresh = start(port);
  assert.match((await fresh.call('demo_project', {})).error, new RegExp(`Port ${PORT}`));
  const tries = port.tries;
  assert.match((await fresh.call('demo_project', {})).error, new RegExp(`Port ${PORT}`));
  assert.equal(port.tries, tries, 'asks again only after a while');
  stale.close();
  t.mock.timers.tick(10_000);
  await until(() => port.held !== null);
  await Page.open(port);
  assert.deepEqual(await fresh.call('demo_project', {}), { data: {} });
});

test('a program that has the port without the key gets no call', async () => {
  const port = new Port();
  const heard = [];
  const server = createServer();
  server.on('upgrade', (asked, socket) => {
    socket.write(
      `HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: ${acceptOf(asked.headers['sec-websocket-key'])}\r\n\r\n`,
    );
    const wire = new Wire(socket);
    wire.onMessage = (message) => {
      heard.push(message);
      if (message.type === 'hello') wire.send({ type: 'challenge', nonce: 'x'.repeat(43) });
      // Sends the proof back that it was given.
      if (message.type === 'proof') wire.send({ type: 'welcome', proof: message.proof, surface: 'mark-1' });
    };
  });
  port.held = server;
  const exchange = start(port);
  assert.match((await exchange.call('demo_edit', { name: 'x' })).error, new RegExp(`Port ${PORT}`));
  assert.deepEqual(new Set(heard.map((message) => message.type)), new Set(['hello', 'proof']));
});

test('a file without a key listens to nobody', async () => {
  const port = new Port();
  const exchange = start(port, { key: '' });
  const answer = await exchange.call('demo_project', {});
  assert.match(answer.error, /Download demo-mcp\.mjs/);
  assert.equal(port.tries, 0);
});
