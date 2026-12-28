import { chmodSync } from 'node:fs';
import { connect as open } from 'node:net';
import { fileURLToPath } from 'node:url';
import { Exchange, LIMIT, McpServer } from './core.mjs';
import { KEY, ORIGIN, SURFACE } from './data.mjs';

const { port, file } = SURFACE;

if (KEY !== '') {
  try {
    chmodSync(fileURLToPath(import.meta.url), 0o600);
  } catch {
    process.stderr.write(`Could not take the rights of others from ${file}.\n`);
  }
}

const exchange = new Exchange({
  surface: SURFACE,
  key: KEY,
  origin: ORIGIN,
  listen: (server) =>
    new Promise((resolve, reject) => {
      server.once('error', reject);
      server.listen({ host: '127.0.0.1', port, exclusive: true }, () => resolve(() => server.close()));
    }),
  connect: () =>
    new Promise((resolve, reject) => {
      const socket = open({ host: '127.0.0.1', port });
      socket.once('error', reject);
      socket.once('connect', () => resolve(socket));
    }),
});

const server = new McpServer({
  surface: SURFACE,
  call: (tool, args, signal) => exchange.call(tool, args, signal),
  write: (message) => process.stdout.write(`${JSON.stringify(message)}\n`),
});

const end = () => {
  exchange.close();
  process.exit(0);
};
process.stdout.on('error', end);

/** @type {string[]} */
let parts = [];
let size = 0;
process.stdin.setEncoding('utf8');
process.stdin.on('data', (/** @type {string} */ text) => {
  const lines = text.split('\n');
  for (const [at, line] of lines.entries()) {
    parts.push(line);
    size += line.length;
    if (size > LIMIT) {
      process.stderr.write('A message has more than 32 MiB.\n');
      end();
    }
    if (at === lines.length - 1) break;
    void server.line(parts.join(''));
    parts = [];
    size = 0;
  }
});
process.stdin.on('end', end);
exchange.start();
