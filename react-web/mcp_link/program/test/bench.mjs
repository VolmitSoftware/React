import { randomBytes } from 'node:crypto';
import { duplexPair } from 'node:stream';
import { dial, Exchange, McpServer, proofOf } from '../core.mjs';

export const PORT = 28464;
export const ORIGIN = 'https://demo.example';
export const KEY = randomBytes(32).toString('base64url');

/** @type {import('../core.mjs').Surface} */
export const surface = {
  id: 'demo',
  title: 'Demo Editor',
  file: 'demo-mcp.mjs',
  version: '1.0.0',
  port: PORT,
  mark: 'mark-1',
  instructions: 'Start with demo_project.',
  tools: [
    {
      name: 'demo_project',
      description: 'The open project.',
      inputSchema: { type: 'object', properties: {}, additionalProperties: false },
      annotations: { readOnlyHint: true },
    },
    {
      name: 'demo_edit',
      description: 'Renames it.',
      inputSchema: { type: 'object', properties: { name: { type: 'string' } } },
      annotations: { readOnlyHint: false },
    },
  ],
  resources: [
    { uri: 'demo://project', name: 'project', mimeType: 'application/json', tool: 'demo_project', arguments: {} },
  ],
  templates: [
    { uriTemplate: 'demo://file/{+path}', name: 'file', mimeType: 'application/json', tool: 'demo_edit', argument: 'name' },
  ],
  prompts: [
    { name: 'rename', description: 'Rename it.', arguments: [{ name: 'task', required: true }], text: 'Rename: {task}' },
  ],
};

/** One port of a computer that exists only in this process. */
export class Port {
  /** @type {import('node:http').Server | null} */
  held = null;
  /** Another program that has the port and does not speak the protocol. */
  stranger = false;
  tries = 0;

  /** @returns {Promise<() => void>} */
  listen = async (server) => {
    this.tries += 1;
    if (this.held !== null || this.stranger) {
      throw Object.assign(new Error('taken'), { code: 'EADDRINUSE' });
    }
    this.held = server;
    return () => {
      if (this.held === server) this.held = null;
    };
  };

  connect = async () => {
    if (this.held === null && !this.stranger) {
      throw Object.assign(new Error('refused'), { code: 'ECONNREFUSED' });
    }
    const [here, there] = duplexPair();
    // Before Node 24 a destroyed end leaves the other one open.
    there.once('close', () => here.push(null));
    if (this.stranger) there.end('220 hello\r\n');
    else this.held.emit('connection', there);
    return here;
  };
}

/** A page that answers with `answer`, or stops in the middle of the handshake. */
export class Page {
  /** @type {any[]} */
  heard = [];
  code = 0;
  closed = false;

  constructor(wire, { key = KEY, mark = surface.mark, role = 'page', answer = () => ({ data: {} }) } = {}) {
    this.wire = wire;
    this.key = key;
    this.mark = mark;
    this.role = role;
    this.answer = answer;
    this.nonce = randomBytes(32).toString('base64url');
    wire.onMessage = (message) => this.#hear(message);
    wire.onClose = (code) => {
      this.closed = true;
      this.code = code;
    };
  }

  static async open(port, options = {}) {
    const headers = options.headers ?? { Origin: ORIGIN };
    const wire = await dial(await port.connect(), PORT, headers);
    const page = new Page(wire, options);
    if (options.silent !== true) page.hello();
    return page;
  }

  hello() {
    this.wire.send({ type: 'hello', link: 1, role: this.role, nonce: this.nonce });
  }

  async #hear(message) {
    this.heard.push(message);
    if (message.type === 'challenge') {
      this.wire.send({
        type: 'proof',
        proof: proofOf(this.key, surface.id, this.role, message.nonce, this.nonce),
      });
    } else if (message.type === 'welcome') {
      this.wire.send({ type: 'ready', surface: this.mark });
    } else if (message.type === 'call') {
      const answer = await this.answer(message);
      if (answer !== null) this.wire.send({ type: 'answer', id: message.id, ...answer });
    }
  }

  get ready() {
    return this.heard.some((message) => message.type === 'welcome');
  }
}

export const exchangeOn = (port, options = {}) => {
  const exchange = new Exchange({
    surface,
    key: KEY,
    origin: ORIGIN,
    listen: port.listen,
    connect: port.connect,
    ...options,
  });
  exchange.start();
  return exchange;
};

/** An MCP server with its lines in a list. */
export const serverOn = (call) => {
  const lines = [];
  const server = new McpServer({ surface, call, write: (message) => lines.push(message) });
  return { server, lines, ask: (message) => server.line(JSON.stringify({ jsonrpc: '2.0', ...message })) };
};

export const until = async (check, what = 'the condition') => {
  for (let turn = 0; turn < 2000; turn += 1) {
    if (check()) return;
    await new Promise((done) => setImmediate(done));
  }
  throw new Error(`Waited for ${what} without success.`);
};
