import assert from 'node:assert/strict';
import { test } from 'node:test';
import { serverOn, surface, until } from './bench.mjs';

const fine = async () => ({ data: { name: 'Lantern' } });

test('a client is greeted with the version it asks for', async () => {
  const { ask, lines } = serverOn(fine);
  await ask({ id: 1, method: 'initialize', params: { protocolVersion: '2025-06-18', capabilities: {} } });
  assert.deepEqual(lines[0], {
    jsonrpc: '2.0',
    id: 1,
    result: {
      protocolVersion: '2025-06-18',
      capabilities: { tools: {}, resources: {}, prompts: {} },
      serverInfo: { name: 'demo-mcp', title: 'Demo Editor', version: '1.0.0' },
      instructions: 'Start with demo_project.',
    },
  });
  await ask({ id: 2, method: 'initialize', params: { protocolVersion: '1999-01-01' } });
  assert.equal(lines[1].result.protocolVersion, '2025-11-25');
});

test('tools, resources, templates and prompts are listed without what the program keeps for itself', async () => {
  const { ask, lines } = serverOn(fine);
  await ask({ id: 1, method: 'tools/list' });
  await ask({ id: 2, method: 'resources/list' });
  await ask({ id: 3, method: 'resources/templates/list' });
  await ask({ id: 4, method: 'prompts/list' });
  await ask({ id: 5, method: 'ping' });
  assert.deepEqual(lines[0].result.tools, surface.tools);
  assert.deepEqual(lines[1].result.resources, [
    { uri: 'demo://project', name: 'project', mimeType: 'application/json' },
  ]);
  assert.deepEqual(lines[2].result.resourceTemplates, [
    { uriTemplate: 'demo://file/{+path}', name: 'file', mimeType: 'application/json' },
  ]);
  assert.deepEqual(lines[3].result.prompts, [
    { name: 'rename', description: 'Rename it.', arguments: [{ name: 'task', required: true }] },
  ]);
  assert.deepEqual(lines[4], { jsonrpc: '2.0', id: 5, result: {} });
});

test('a tool answers with text and structured content', async () => {
  const { ask, lines } = serverOn(fine);
  await ask({ id: 1, method: 'tools/call', params: { name: 'demo_project', arguments: {} } });
  assert.deepEqual(lines[0].result, {
    content: [{ type: 'text', text: '{"name":"Lantern"}' }],
    structuredContent: { name: 'Lantern' },
  });
});

test('older clients get no structured content', async () => {
  const { ask, lines } = serverOn(fine);
  await ask({ id: 1, method: 'initialize', params: { protocolVersion: '2025-03-26' } });
  await ask({ id: 2, method: 'tools/call', params: { name: 'demo_project' } });
  assert.deepEqual(Object.keys(lines[1].result), ['content']);
});

test('a picture becomes an image and leaves the data', async () => {
  const { ask, lines } = serverOn(async () => ({ data: { width: 2, png: 'iVBORw==' } }));
  await ask({ id: 1, method: 'tools/call', params: { name: 'demo_project' } });
  assert.deepEqual(lines[0].result, {
    content: [
      { type: 'image', data: 'iVBORw==', mimeType: 'image/png' },
      { type: 'text', text: '{"width":2}' },
    ],
    structuredContent: { width: 2 },
  });
});

test('a refusal is a result with an error, so the assistant reads it', async () => {
  const { ask, lines } = serverOn(async () => ({ error: 'Read the project again.' }));
  await ask({ id: 1, method: 'tools/call', params: { name: 'demo_project' } });
  assert.deepEqual(lines[0].result, {
    content: [{ type: 'text', text: 'Read the project again.' }],
    isError: true,
  });
});

test('an unknown tool and arguments that are no object are refused here', async () => {
  let calls = 0;
  const { ask, lines } = serverOn(async () => ({ data: { calls: ++calls } }));
  await ask({ id: 1, method: 'tools/call', params: { name: 'other' } });
  await ask({ id: 2, method: 'tools/call', params: { name: 'demo_edit', arguments: [1] } });
  await ask({ id: 3, method: 'tools/call' });
  assert.deepEqual(lines.map((line) => line.error.code), [-32602, -32602, -32602]);
  assert.equal(calls, 0);
});

test('resources read through their tool', async () => {
  const calls = [];
  const { ask, lines } = serverOn(async (tool, args) => {
    calls.push([tool, args]);
    return tool === 'demo_edit' ? { data: { png: 'AAAA' } } : { data: { a: 1 } };
  });
  await ask({ id: 1, method: 'resources/read', params: { uri: 'demo://project' } });
  await ask({ id: 2, method: 'resources/read', params: { uri: 'demo://file/a%20b/c.json' } });
  await ask({ id: 3, method: 'resources/read', params: { uri: 'demo://nothing' } });
  await ask({ id: 4, method: 'resources/read', params: { uri: 'demo://file/%E0%A4%A' } });
  assert.deepEqual(calls, [['demo_project', {}], ['demo_edit', { name: 'a b/c.json' }]]);
  assert.deepEqual(lines[0].result.contents, [
    { uri: 'demo://project', mimeType: 'application/json', text: '{"a":1}' },
  ]);
  assert.deepEqual(lines[1].result.contents, [
    { uri: 'demo://file/a%20b/c.json', mimeType: 'image/png', blob: 'AAAA' },
  ]);
  assert.deepEqual(lines.slice(2).map((line) => line.error.code), [-32002, -32002]);
});

test('a resource that the page refuses is an error with its sentence', async () => {
  const { ask, lines } = serverOn(async () => ({ error: 'No server is open.' }));
  await ask({ id: 1, method: 'resources/read', params: { uri: 'demo://project' } });
  assert.deepEqual(lines[0].error, { code: -32603, message: 'No server is open.' });
});

test('a prompt puts the task into its text', async () => {
  const { ask, lines } = serverOn(fine);
  await ask({ id: 1, method: 'prompts/get', params: { name: 'rename', arguments: { task: 'to $& {task}' } } });
  await ask({ id: 2, method: 'prompts/get', params: { name: 'rename' } });
  await ask({ id: 3, method: 'prompts/get', params: { name: 'other' } });
  assert.deepEqual(lines[0].result.messages, [
    { role: 'user', content: { type: 'text', text: 'Rename: to $& {task}' } },
  ]);
  assert.deepEqual(lines.slice(1).map((line) => line.error.code), [-32602, -32602]);
});

test('broken lines get the errors of JSON-RPC', async () => {
  const { server, lines, ask } = serverOn(fine);
  await server.line('{');
  await server.line('"x"');
  await server.line('{"id":3,"method":"ping"}');
  await ask({ id: {}, method: 'ping' });
  await ask({ id: 5, method: 'nothing' });
  assert.deepEqual(lines.map((line) => [line.id, line.error.code]), [
    [null, -32700],
    [null, -32600],
    [3, -32600],
    [null, -32600],
    [5, -32601],
  ]);
});

test('notifications, answers and blank lines get nothing back', async () => {
  const { server, lines, ask } = serverOn(fine);
  await ask({ method: 'notifications/initialized' });
  await ask({ method: 'nothing' });
  await ask({ id: 1, result: {} });
  await server.line('  ');
  assert.deepEqual(lines, []);
});

test('several requests in one line are answered in one', async () => {
  const { server, lines } = serverOn(fine);
  await server.line('[{"jsonrpc":"2.0","id":1,"method":"ping"},{"jsonrpc":"2.0","method":"x"},{"jsonrpc":"2.0","id":2,"method":"ping"}]');
  await server.line('[]');
  assert.deepEqual(lines[0].map((line) => line.id), [1, 2]);
  assert.equal(lines[1].error.code, -32600);
});

test('a cancelled request ends its call and gets no answer', async () => {
  let ended = false;
  const { ask, lines } = serverOn(
    (tool, args, signal) =>
      new Promise((done) => {
        signal.addEventListener('abort', () => {
          ended = true;
          done({ error: 'late' });
        });
      }),
  );
  const open = ask({ id: 'a', method: 'tools/call', params: { name: 'demo_project' } });
  await ask({ method: 'notifications/cancelled', params: { requestId: 'a' } });
  await until(() => ended);
  await open;
  assert.deepEqual(lines, []);
});

test('a fault inside is told without its details', async () => {
  const { ask, lines } = serverOn(async () => {
    throw new Error('secret path');
  });
  await ask({ id: 1, method: 'tools/call', params: { name: 'demo_project' } });
  assert.equal(lines[0].error.code, -32603);
  assert.doesNotMatch(lines[0].error.message, /secret/);
});
