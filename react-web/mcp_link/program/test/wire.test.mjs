import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { duplexPair } from 'node:stream';
import { test } from 'node:test';
import { acceptOf, frameOf, LIMIT, proofOf, sameText, Wire } from '../core.mjs';
import { until } from './bench.mjs';

const wireOn = (options = {}) => {
  const [here, there] = duplexPair();
  const wire = new Wire(here, options);
  const sent = [];
  const seen = { messages: [], code: 0, closed: false };
  there.on('data', (part) => sent.push(part));
  wire.onMessage = (message) => seen.messages.push(message);
  wire.onClose = (code) => {
    seen.closed = true;
    seen.code = code;
  };
  return { wire, there, seen, sent: () => Buffer.concat(sent) };
};

const masked = (text, first = 0x81) => {
  const body = Buffer.from(text);
  const mask = Buffer.from([0x37, 0xfa, 0x21, 0x3d]);
  const head = body.length < 126 ? [first, 0x80 | body.length] : [first, 0xfe, body.length >> 8, body.length & 255];
  return Buffer.concat([Buffer.from(head), mask, body.map((byte, at) => byte ^ mask[at % 4])]);
};

test('proofs equal those of another implementation', () => {
  const sample = JSON.parse(readFileSync(new URL('../../test/handshake.json', import.meta.url), 'utf8'));
  assert.equal(proofOf(sample.key, sample.editor, 'page', sample.hub, sample.client), sample.page);
  assert.equal(proofOf(sample.key, sample.editor, 'peer', sample.hub, sample.client), sample.peer);
  assert.equal(proofOf(sample.key, sample.editor, 'hub', sample.client, sample.hub), sample.welcome);
});

test('texts are compared whatever their length or type', () => {
  assert.equal(sameText('abc', 'abc'), true);
  assert.equal(sameText('abc', 'abd'), false);
  assert.equal(sameText('abc', 'abcd'), false);
  assert.equal(sameText('abc', undefined), false);
});

test('the accept key and frames are those of RFC 6455', () => {
  assert.equal(acceptOf('dGhlIHNhbXBsZSBub25jZQ=='), 's3pPLMBiTxaQ9kYGzzhZRbK+xOo=');
  assert.equal(frameOf(0x1, Buffer.from('Hello')).toString('hex'), '810548656c6c6f');
  assert.equal(
    frameOf(0x1, Buffer.from('Hello'), Buffer.from('37fa213d', 'hex')).toString('hex'),
    '818537fa213d7f9f4d5158',
  );
  assert.equal(frameOf(0x1, Buffer.alloc(256)).subarray(0, 4).toString('hex'), '817e0100');
  assert.equal(frameOf(0x1, Buffer.alloc(65536)).subarray(0, 10).toString('hex'), '817f0000000000010000');
});

test('a message that comes byte by byte is read once', async () => {
  const { there, seen } = wireOn();
  for (const byte of masked('{"type":"hello"}')) there.write(Buffer.from([byte]));
  await until(() => seen.messages.length === 1);
  assert.deepEqual(seen.messages, [{ type: 'hello' }]);
});

test('two messages in one part are both read', async () => {
  const { there, seen } = wireOn();
  there.write(Buffer.concat([masked('{"n":1}'), masked('{"n":2}')]));
  await until(() => seen.messages.length === 2);
  assert.deepEqual(seen.messages, [{ n: 1 }, { n: 2 }]);
});

test('a message in several frames is put together, with a ping in between', async () => {
  const { there, seen, sent } = wireOn();
  there.write(Buffer.concat([masked('{"text":"\u00e4', 0x01), masked('hi', 0x89), masked('\u00f6"}', 0x80)]));
  await until(() => seen.messages.length === 1);
  assert.deepEqual(seen.messages, [{ text: '\u00e4\u00f6' }]);
  assert.equal(sent().toString('hex'), '8a026869');
});

test('what breaks the protocol closes the connection with its code', async () => {
  const cases = [
    ['no mask', frameOf(0x1, Buffer.from('{}')), 1002],
    ['a reserved bit', masked('{}', 0xc1), 1002],
    ['an unknown kind', masked('{}', 0x83), 1002],
    ['a binary message', masked('{}', 0x82), 1003],
    ['the rest of nothing', masked('{}', 0x80), 1002],
    ['a new message inside another', Buffer.concat([masked('{', 0x01), masked('{}')]), 1002],
    ['a ping in parts', masked('hi', 0x09), 1002],
    ['a long ping', masked('x'.repeat(126), 0x89), 1002],
    ['broken UTF-8', Buffer.from('818200000000c328', 'hex'), 1007],
    ['no JSON', masked('hello'), 1007],
    ['no object', masked('[1]'), 1007],
  ];
  for (const [name, bytes, code] of cases) {
    const { there, seen } = wireOn();
    there.write(bytes);
    await until(() => seen.closed, name);
    assert.equal(seen.code, code, name);
    assert.deepEqual(seen.messages, [], name);
  }
});

test('a message over the limit closes before its bytes are kept', async () => {
  const { wire, there, seen } = wireOn();
  wire.limit = 100;
  there.write(masked('x'.repeat(125)).subarray(0, 6));
  await until(() => seen.closed);
  assert.equal(seen.code, 1009);
});

test('frames of one message count together', async () => {
  const { wire, there, seen } = wireOn();
  wire.limit = 100;
  there.write(Buffer.concat([masked('x'.repeat(60), 0x01), masked('x'.repeat(60), 0x80)]));
  await until(() => seen.closed);
  assert.equal(seen.code, 1009);
});

test('a length beyond 32 bits closes', async () => {
  const { wire, there, seen } = wireOn();
  wire.limit = LIMIT;
  there.write(Buffer.from('81ff0000000100000000', 'hex'));
  await until(() => seen.closed);
  assert.equal(seen.code, 1009);
});

test('what the other side sends with its close is answered and told once', async () => {
  const { there, seen, sent } = wireOn();
  const body = Buffer.from([0x11, 0x31]);
  const mask = Buffer.from([1, 2, 3, 4]);
  there.write(frameOf(0x8, body, mask));
  await until(() => seen.closed);
  assert.equal(seen.code, 4401);
  assert.equal(sent().toString('hex'), '88021131');
});

test('a connection that ends without a word is told as 1006', async () => {
  const { there, seen } = wireOn();
  there.end();
  await until(() => seen.closed);
  assert.equal(seen.code, 1006);
});

test('nothing is sent after the end', async () => {
  const { wire, there, sent } = wireOn();
  wire.close(4401);
  wire.send({ type: 'late' });
  await until(() => there.readableEnded || sent().length > 0);
  assert.equal(sent().toString('hex'), '88021131');
});
