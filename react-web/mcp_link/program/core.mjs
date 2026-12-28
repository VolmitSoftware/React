import { createHash, createHmac, randomBytes, timingSafeEqual } from 'node:crypto';
import { createServer, request } from 'node:http';

/**
 * @typedef {Record<string, any>} Json
 * @typedef {{ data: Json } | { error: string }} Answer
 * @typedef {{ uri: string, name: string, mimeType: string, tool: string, arguments: Json }} Resource
 * @typedef {{ uriTemplate: string, name: string, mimeType: string, tool: string, argument: string }} Template
 * @typedef {{ name: string, description: string, arguments: Json[], text: string }} Prompt
 */

/**
 * What the build of an editor puts in.
 * @typedef {object} Surface
 * @property {string} id
 * @property {string} title
 * @property {string} file
 * @property {string} version
 * @property {number} port
 * @property {string} mark Hash over the names, arguments and rights of the tools.
 * @property {string} instructions
 * @property {Json[]} tools
 * @property {Resource[]} resources
 * @property {Template[]} templates
 * @property {Prompt[]} prompts
 */

export const LINK = 1;
export const LIMIT = 32 * 1024 * 1024;
const FIRST_LIMIT = 4096;
const UNPROVEN = 16;
const SHAKE_TIME = 10_000;
const PAGE_TIME = 5_000;
const CALL_TIME = 185_000;
const PORT_TIME = 10_000;
const WRONG = 4401;
const TAKEN = 4409;

const AGAIN = 'Check the current revision before retrying.';
export const TEXTS = {
  lost: `The connection to the page ended. ${AGAIN}`,
  late: `Request cancelled or timed out. ${AGAIN}`,
  broken: `The page sent no usable answer. ${AGAIN}`,
};

/** @param {Buffer} bytes */
const text64 = (bytes) => bytes.toString('base64url');

/**
 * @param {string} key
 * @param {string} editor
 * @param {'page' | 'peer' | 'hub'} role The side that proves.
 * @param {string} theirs Random number of the side that checks.
 * @param {string} own Random number of the side that proves.
 */
export function proofOf(key, editor, role, theirs, own) {
  return createHmac('sha256', Buffer.from(key, 'base64url'))
    .update(`mcp-link ${LINK}\n${editor}\n${role}\n${theirs}\n${own}`)
    .digest('base64url');
}

/** Takes the same time wherever the texts differ. */
export function sameText(/** @type {unknown} */ one, /** @type {unknown} */ other) {
  if (typeof one !== 'string' || typeof other !== 'string') return false;
  const [a, b] = [one, other].map((text) => createHash('sha256').update(text).digest());
  return timingSafeEqual(a, b);
}

/** @param {unknown} value */
const isNonce = (value) => typeof value === 'string' && /^[\w-]{43}$/.test(value);

/** @param {string} key */
export const acceptOf = (key) =>
  createHash('sha1').update(`${key}258EAFA5-E914-47DA-95CA-C5AB0DC85B11`).digest('base64');

/**
 * One WebSocket frame. A client has to mask, a server must not.
 * @param {number} kind
 * @param {Buffer} body
 * @param {Buffer} [mask]
 */
export function frameOf(kind, body, mask) {
  const size = body.length;
  const wide = size < 126 ? 0 : size < 65536 ? 2 : 8;
  const head = Buffer.alloc(2 + wide);
  head[0] = 0x80 | kind;
  head[1] = (mask ? 0x80 : 0) | (wide === 0 ? size : wide === 2 ? 126 : 127);
  if (wide === 2) head.writeUInt16BE(size, 2);
  if (wide === 8) head.writeBigUInt64BE(BigInt(size), 2);
  return mask ? Buffer.concat([head, mask, masked(body, mask)]) : Buffer.concat([head, body]);
}

/** @param {Buffer} body @param {Buffer} mask */
function masked(body, mask) {
  const out = Buffer.allocUnsafe(body.length);
  for (let at = 0; at < body.length; at += 1) out[at] = body[at] ^ mask[at & 3];
  return out;
}

/** JSON objects over one WebSocket. */
export class Wire {
  /** @type {(message: Json) => void} */
  onMessage = () => {};
  /** @type {(code: number) => void} */
  onClose = () => {};
  limit = FIRST_LIMIT;

  #socket;
  #client;
  /** @type {Buffer[]} */
  #parts = [];
  #size = 0;
  /** @type {{ kind: number, last: boolean, mask: Buffer | null, size: number } | null} */
  #frame = null;
  /** @type {Buffer[] | null} */
  #message = null;
  #length = 0;
  #open = true;

  /**
   * @param {import('node:stream').Duplex} socket
   * @param {{ client?: boolean, head?: Buffer }} [options]
   */
  constructor(socket, { client = false, head } = {}) {
    this.#socket = socket;
    this.#client = client;
    socket.on('data', (part) => this.#take(part));
    socket.on('error', () => this.#end(1006));
    socket.on('end', () => this.#end(1006));
    socket.on('close', () => this.#end(1006));
    if (head?.length) queueMicrotask(() => this.#take(head));
  }

  get open() {
    return this.#open;
  }

  /** @param {Json} message */
  send(message) {
    this.#write(0x1, Buffer.from(JSON.stringify(message)));
  }

  /** @param {number} code */
  close(code) {
    if (!this.#open) return;
    const body = Buffer.alloc(2);
    body.writeUInt16BE(code);
    this.#write(0x8, body);
    this.#end(code);
  }

  /** @param {number} kind @param {Buffer} body */
  #write(kind, body) {
    if (!this.#open || this.#socket.destroyed) return;
    this.#socket.write(frameOf(kind, body, this.#client ? randomBytes(4) : undefined));
  }

  /** @param {number} code */
  #end(code) {
    if (!this.#open) return;
    this.#open = false;
    this.#parts = [];
    this.#message = null;
    this.#socket.end();
    // The other side may never close its half.
    setTimeout(() => this.#socket.destroy(), 1000).unref?.();
    this.onClose(code);
  }

  /** @param {Buffer} part */
  #take(part) {
    if (!this.#open) return;
    this.#parts.push(part);
    this.#size += part.length;
    while (this.#open && this.#step());
  }

  /** @param {number} count */
  #read(count) {
    const all = this.#parts.length === 1 ? this.#parts[0] : Buffer.concat(this.#parts);
    this.#parts = count === all.length ? [] : [all.subarray(count)];
    this.#size -= count;
    return all.subarray(0, count);
  }

  /** @param {number} count */
  #peek(count) {
    if (this.#parts[0]?.length < count) this.#parts = [Buffer.concat(this.#parts)];
    return this.#parts[0];
  }

  #step() {
    if (this.#frame === null) return this.#head();
    if (this.#size < this.#frame.size) return false;
    const { kind, last, mask, size } = this.#frame;
    this.#frame = null;
    const body = this.#read(size);
    this.#body(kind, last, mask ? masked(body, mask) : body);
    return true;
  }

  #head() {
    if (this.#size < 2) return false;
    const [first, second] = this.#peek(2);
    const [kind, last, short] = [first & 0x0f, first >= 0x80, second & 0x7f];
    const [hasMask, wide] = [second >= 0x80, short === 126 ? 2 : short === 127 ? 8 : 0];
    const control = kind >= 0x8;
    if (first & 0x70 || hasMask === this.#client || ![0x0, 0x1, 0x2, 0x8, 0x9, 0xa].includes(kind)) return this.#fail(1002);
    if (control ? !last || wide > 0 : (kind === 0x0) !== (this.#message !== null)) return this.#fail(1002);
    if (kind === 0x2) return this.#fail(1003);
    const need = 2 + wide + (hasMask ? 4 : 0);
    if (this.#size < 2 + wide) return false;
    const seen = this.#peek(2 + wide);
    const size = wide === 0 ? short : wide === 2 ? seen.readUInt16BE(2) : Number(seen.readBigUInt64BE(2));
    if (!control && this.#length + size > this.limit) return this.#fail(1009);
    if (this.#size < need) return false;
    const head = this.#read(need);
    this.#frame = { kind, last, mask: hasMask ? head.subarray(need - 4) : null, size };
    return true;
  }

  /** @param {number} kind @param {boolean} last @param {Buffer} body */
  #body(kind, last, body) {
    if (kind === 0x8) return this.close(body.length >= 2 ? body.readUInt16BE() : 1000);
    if (kind === 0x9) return this.#write(0xa, body);
    if (kind === 0xa) return;
    this.#message ??= [];
    this.#message.push(body);
    this.#length += body.length;
    if (!last) return;
    const whole = Buffer.concat(this.#message);
    this.#message = null;
    this.#length = 0;
    let message;
    try {
      message = JSON.parse(new TextDecoder('utf-8', { fatal: true }).decode(whole));
    } catch {
      return this.#fail(1007);
    }
    if (!isObject(message)) return this.#fail(1007);
    this.onMessage(message);
  }

  /** @param {number} code */
  #fail(code) {
    this.close(code);
    return false;
  }
}

/** @param {unknown} value @returns {value is Json} */
const isObject = (value) => typeof value === 'object' && value !== null && !Array.isArray(value);

/**
 * Opens a WebSocket over a connected socket.
 * @param {import('node:stream').Duplex} socket
 * @param {number} port
 * @param {Record<string, string>} [headers]
 * @param {{ path?: string }} [options]
 * @returns {Promise<Wire>}
 */
export function dial(socket, port, headers = {}, { path = '/mcp' } = {}) {
  return new Promise((resolve, reject) => {
    const key = randomBytes(16).toString('base64');
    const fail = () => {
      clearTimeout(timer);
      socket.destroy();
      reject(new Error('The connection was closed.'));
    };
    const timer = setTimeout(fail, SHAKE_TIME);
    const ask = request({
      createConnection: () => /** @type {any} */ (socket),
      path,
      headers: {
        Host: `127.0.0.1:${port}`,
        Connection: 'Upgrade',
        Upgrade: 'websocket',
        'Sec-WebSocket-Version': '13',
        'Sec-WebSocket-Key': key,
        ...headers,
      },
    });
    ask.on('error', fail);
    ask.on('response', fail);
    ask.on('upgrade', (response, _, head) => {
      if (response.headers['sec-websocket-accept'] !== acceptOf(key)) return fail();
      clearTimeout(timer);
      resolve(new Wire(socket, { client: true, head }));
    });
    ask.end();
  });
}

/** The calls that are open on one wire. */
class Calls {
  /** @type {Map<number, (answer: Answer) => void>} */
  #open = new Map();
  #last = 0;

  /** @param {Wire} wire */
  constructor(wire) {
    this.wire = wire;
  }

  /** @param {Json} call @param {AbortSignal} [signal] @returns {Promise<Answer>} */
  send(call, signal) {
    const id = (this.#last += 1);
    return new Promise((resolve) => {
      const stop = () => {
        this.wire.send({ type: 'cancel', id });
        done({ error: TEXTS.late });
      };
      const timer = setTimeout(stop, CALL_TIME);
      const done = (/** @type {Answer} */ answer) => {
        clearTimeout(timer);
        signal?.removeEventListener('abort', stop);
        this.#open.delete(id);
        resolve(answer);
      };
      this.#open.set(id, done);
      this.wire.send({ type: 'call', id, ...call });
      if (signal?.aborted) stop();
      else signal?.addEventListener('abort', stop);
    });
  }

  /** @param {Json} message */
  answer(message) {
    const { id, data, error } = message;
    const known = typeof error === 'string' ? { error } : isObject(data) ? { data } : { error: TEXTS.broken };
    this.#open.get(id)?.(known);
  }

  end() {
    for (const done of [...this.#open.values()]) done({ error: TEXTS.lost });
  }
}

/** The program that has the port: proves pages and other programs and passes the calls on. */
class Hub {
  /** @type {{ calls: Calls, mark: string } | null} */
  #page = null;
  /** @type {Set<() => void>} */
  #hopes = new Set();
  /** @type {Wire[]} */
  #unproven = [];
  /** @type {Set<Wire>} */
  #wires = new Set();
  #surface;
  #key;

  /** @param {Surface} surface @param {string} key */
  constructor(surface, key) {
    this.#surface = surface;
    this.#key = key;
  }

  /** @param {Wire} wire @param {'page' | 'peer'} role What the request can be. */
  admit(wire, role) {
    this.#wires.add(wire);
    this.#unproven.push(wire);
    if (this.#unproven.length > UNPROVEN) this.#unproven[0].close(WRONG);
    const { id, mark, version } = this.#surface;
    const own = text64(randomBytes(32));
    let theirs = '';
    let turn = 'hello';
    const timer = setTimeout(() => wire.close(WRONG), SHAKE_TIME);
    wire.onClose = () => this.#forget(wire, timer);
    wire.onMessage = (message) => {
      if (message.type !== turn) return wire.close(WRONG);
      if (turn === 'hello') {
        if (message.link !== LINK || message.role !== role || !isNonce(message.nonce)) return wire.close(WRONG);
        theirs = message.nonce;
        turn = 'proof';
        return wire.send({ type: 'challenge', nonce: own });
      }
      if (turn === 'proof') {
        if (!sameText(message.proof, proofOf(this.#key, id, role, own, theirs))) return wire.close(WRONG);
        turn = 'ready';
        return wire.send({ type: 'welcome', proof: proofOf(this.#key, id, 'hub', theirs, own), surface: mark, version });
      }
      this.#forget(wire, timer);
      this.#wires.add(wire);
      wire.limit = LIMIT;
      if (role === 'page') this.#take(wire, String(message.surface));
      else this.#serve(wire);
    };
  }

  /** @param {Wire} wire @param {NodeJS.Timeout} timer */
  #forget(wire, timer) {
    clearTimeout(timer);
    this.#wires.delete(wire);
    this.#unproven = this.#unproven.filter((other) => other !== wire);
  }

  /** @param {Wire} wire @param {string} mark */
  #take(wire, mark) {
    const before = this.#page?.calls.wire;
    const calls = new Calls(wire);
    wire.onMessage = (message) => {
      if (message.type === 'answer') calls.answer(message);
    };
    wire.onClose = () => {
      this.#wires.delete(wire);
      if (this.#page?.calls === calls) this.#page = null;
      calls.end();
    };
    this.#page = { calls, mark };
    before?.send({ type: 'taken' });
    before?.close(TAKEN);
    for (const hope of [...this.#hopes]) hope();
  }

  /** @param {Wire} wire */
  #serve(wire) {
    /** @type {Map<number, AbortController>} */
    const open = new Map();
    wire.onClose = () => {
      this.#wires.delete(wire);
      for (const stop of open.values()) stop.abort();
    };
    wire.onMessage = async (message) => {
      const { type, id, tool, surface } = message;
      if (type === 'cancel') return open.get(id)?.abort();
      if (type !== 'call' || typeof tool !== 'string' || !isObject(message.arguments)) return;
      const stop = new AbortController();
      open.set(id, stop);
      const answer = await this.call(tool, message.arguments, String(surface), stop.signal);
      open.delete(id);
      wire.send({ type: 'answer', id, ...answer });
    };
  }

  /**
   * @param {string} tool
   * @param {Json} args
   * @param {string} mark
   * @param {AbortSignal} [signal]
   * @returns {Promise<Answer>}
   */
  async call(tool, args, mark, signal) {
    if (this.#page === null) await this.#pageOr(PAGE_TIME, signal);
    const { title, file } = this.#surface;
    if (signal?.aborted) return { error: TEXTS.late };
    if (this.#page === null) {
      return {
        error: `No page is connected. Open ${title}, turn on Agent access (MCP) at the bottom right and keep the page open. If it is on, press Try now there.`,
      };
    }
    if (this.#page.mark !== mark) {
      return {
        error: `${file} and the page have different versions. Download ${file} again from Agent access (MCP) at the bottom right of ${title}, then restart this client.`,
      };
    }
    return this.#page.calls.send({ tool, arguments: args }, signal);
  }

  /** @param {number} time @param {AbortSignal} [signal] @returns {Promise<void>} */
  #pageOr(time, signal) {
    return new Promise((resolve) => {
      const done = () => {
        clearTimeout(timer);
        signal?.removeEventListener('abort', done);
        this.#hopes.delete(done);
        resolve();
      };
      const timer = setTimeout(done, time);
      signal?.addEventListener('abort', done);
      this.#hopes.add(done);
    });
  }

  close() {
    for (const wire of [...this.#wires]) wire.close(1001);
  }
}

/**
 * Lets in WebSockets for this port and closes everything else without an answer, so that another
 * web page learns nothing, not even through a name of its own that leads to 127.0.0.1.
 * @param {{ port: number, origin: string, admit: (wire: Wire, role: 'page' | 'peer') => void }} options
 */
function doorOf({ port, origin, admit }) {
  const hosts = [`127.0.0.1:${port}`, `localhost:${port}`];
  // A browser uses one or the other for a page from disk, not always the same.
  const disk = ['null', 'file://'];
  const origins = disk.includes(origin) ? disk : [origin];
  const server = createServer((asked) => asked.socket.destroy());
  server.on('clientError', (_, socket) => socket.destroy());
  server.on('upgrade', (asked, socket, head) => {
    socket.on('error', () => socket.destroy());
    const { host = '', origin: from, upgrade, 'sec-websocket-key': key } = asked.headers;
    const known = hosts.includes(host) && (from === undefined || origins.includes(from));
    const asks = asked.url === '/mcp' && upgrade?.toLowerCase() === 'websocket' && key !== undefined;
    if (!known || !asks) return socket.destroy();
    socket.write(
      `HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: ${acceptOf(key)}\r\n\r\n`,
    );
    admit(new Wire(socket, { head }), from === undefined ? 'peer' : 'page');
  });
  return server;
}

/**
 * Proves the key to the program that has the port, and hears its proof.
 * @param {Wire} wire
 * @param {Surface} surface
 * @param {string} key
 * @returns {Promise<boolean>}
 */
function introduce(wire, surface, key) {
  return new Promise((resolve) => {
    const own = text64(randomBytes(32));
    let theirs = '';
    const timer = setTimeout(() => wire.close(WRONG), SHAKE_TIME);
    wire.onClose = () => {
      clearTimeout(timer);
      resolve(false);
    };
    wire.onMessage = (message) => {
      if (message.type === 'challenge' && theirs === '' && isNonce(message.nonce)) {
        theirs = message.nonce;
        return wire.send({ type: 'proof', proof: proofOf(key, surface.id, 'peer', theirs, own) });
      }
      const proven = message.type === 'welcome' && theirs !== '';
      if (!proven || !sameText(message.proof, proofOf(key, surface.id, 'hub', own, theirs))) return wire.close(WRONG);
      clearTimeout(timer);
      wire.limit = LIMIT;
      wire.send({ type: 'ready', surface: surface.mark });
      resolve(true);
    };
    wire.send({ type: 'hello', link: LINK, role: 'peer', nonce: own });
  });
}

/** The way to the page: through the port of this program, or through the program that has it. */
export class Exchange {
  /** @type {((tool: string, args: Json, signal?: AbortSignal) => Promise<Answer>) | null} */
  #way = null;
  /** @type {() => void} */
  #leave = () => {};
  /** @type {Promise<void> | null} */
  #settling = null;
  /** @type {NodeJS.Timeout | undefined} */
  #timer;
  #closed = false;
  #options;

  /**
   * @param {{
   *   surface: Surface,
   *   key: string,
   *   origin: string,
   *   listen: (server: import('node:http').Server) => Promise<() => void>,
   *   connect: () => Promise<import('node:stream').Duplex>,
   * }} options `listen` fails with EADDRINUSE while another program has the port.
   */
  constructor(options) {
    this.#options = options;
  }

  start() {
    void this.#settle();
  }

  /** @param {string} tool @param {Json} args @param {AbortSignal} [signal] @returns {Promise<Answer>} */
  async call(tool, args, signal) {
    const { file, title, port } = this.#options.surface;
    if (this.#options.key === '') {
      return { error: `This file has no key. Download ${file} from Agent access (MCP) at the bottom right of ${title}.` };
    }
    if (this.#way === null) await this.#settling;
    if (this.#way === null) {
      return {
        error: `Port ${port} is used by another program, or by ${file} from another browser or from before New key. End that program and try again.`,
      };
    }
    return this.#way(tool, args, signal);
  }

  close() {
    this.#closed = true;
    clearTimeout(this.#timer);
    this.#leave();
  }

  #settle() {
    this.#settling ??= this.#find().finally(() => (this.#settling = null));
    return this.#settling;
  }

  async #find() {
    if (this.#options.key === '') return;
    for (let turn = 0; turn < 3 && !this.#closed; turn += 1) {
      if ((await this.#own()) || (await this.#join())) return;
    }
    if (!this.#closed) this.#timer = setTimeout(() => this.#settle(), PORT_TIME);
  }

  async #own() {
    const { surface, key, origin, listen } = this.#options;
    const hub = new Hub(surface, key);
    const server = doorOf({ port: surface.port, origin, admit: (wire, role) => hub.admit(wire, role) });
    let free;
    try {
      free = await listen(server);
    } catch {
      return false;
    }
    this.#way = (tool, args, signal) => hub.call(tool, args, surface.mark, signal);
    this.#leave = () => {
      this.#way = null;
      free();
      hub.close();
    };
    if (this.#closed) this.#leave();
    return true;
  }

  async #join() {
    const { surface, key, connect } = this.#options;
    let wire;
    try {
      wire = await dial(await connect(), surface.port);
    } catch {
      return false;
    }
    if (!(await introduce(wire, surface, key))) return false;
    const calls = new Calls(wire);
    wire.onMessage = (message) => {
      if (message.type === 'answer') calls.answer(message);
    };
    wire.onClose = () => {
      this.#way = null;
      calls.end();
      if (!this.#closed) void this.#settle();
    };
    this.#way = (tool, args, signal) => calls.send({ tool, arguments: args, surface: surface.mark }, signal);
    this.#leave = () => wire.close(1001);
    if (this.#closed) this.#leave();
    return true;
  }
}

const VERSIONS = ['2025-11-25', '2025-06-18', '2025-03-26', '2024-11-05'];

class Fault extends Error {
  /** @param {number} code @param {string} message */
  constructor(code, message) {
    super(message);
    this.code = code;
  }
}

/** MCP over lines of JSON-RPC. */
export class McpServer {
  #version = VERSIONS[0];
  /** @type {Map<string | number, AbortController>} */
  #open = new Map();
  #surface;
  #call;
  #write;

  /**
   * @param {{
   *   surface: Surface,
   *   call: (tool: string, args: Json, signal: AbortSignal) => Promise<Answer>,
   *   write: (message: Json | Json[]) => void,
   * }} options
   */
  constructor({ surface, call, write }) {
    this.#surface = surface;
    this.#call = call;
    this.#write = write;
  }

  /** @param {string} text */
  async line(text) {
    if (text.trim() === '') return;
    let message;
    try {
      message = JSON.parse(text);
    } catch {
      return this.#write(failed(null, new Fault(-32700, 'This line is no JSON.')));
    }
    if (!Array.isArray(message) || message.length === 0) {
      const answer = await this.#answer(message);
      return answer === null ? undefined : this.#write(answer);
    }
    const answers = (await Promise.all(message.map((one) => this.#answer(one)))).filter((one) => one !== null);
    if (answers.length > 0) this.#write(answers);
  }

  /** @param {any} message @returns {Promise<Json | null>} */
  async #answer(message) {
    const id = message?.id;
    const named = typeof id === 'string' || typeof id === 'number';
    if (!isObject(message) || message.jsonrpc !== '2.0' || (id !== undefined && !named)) {
      return failed(named ? id : null, new Fault(-32600, 'This is no JSON-RPC 2.0 request.'));
    }
    if (typeof message.method !== 'string') return null;
    const params = isObject(message.params) ? message.params : {};
    if (!named) {
      if (message.method === 'notifications/cancelled') this.#open.get(params.requestId)?.abort();
      return null;
    }
    const stop = new AbortController();
    this.#open.set(id, stop);
    try {
      const result = await this.#result(message.method, params, stop.signal);
      return stop.signal.aborted ? null : { jsonrpc: '2.0', id, result };
    } catch (error) {
      if (stop.signal.aborted) return null;
      return failed(id, error instanceof Fault ? error : new Fault(-32603, 'The program failed at this request.'));
    } finally {
      this.#open.delete(id);
    }
  }

  /** @param {string} method @param {Json} params @param {AbortSignal} signal @returns {Promise<Json>} */
  async #result(method, params, signal) {
    const { tools, resources, templates, prompts } = this.#surface;
    switch (method) {
      case 'initialize':
        return this.#greet(params);
      case 'ping':
        return {};
      case 'tools/list':
        return { tools };
      case 'tools/call':
        return this.#tool(params, signal);
      case 'resources/list':
        return { resources: resources.map(({ tool, arguments: _, ...shown }) => shown) };
      case 'resources/templates/list':
        return { resourceTemplates: templates.map(({ tool, argument, ...shown }) => shown) };
      case 'resources/read':
        return this.#resource(String(params.uri), signal);
      case 'prompts/list':
        return { prompts: prompts.map(({ text, ...shown }) => shown) };
      case 'prompts/get':
        return this.#prompt(params);
      default:
        throw new Fault(-32601, `There is no method ${method}.`);
    }
  }

  /** @param {Json} params */
  #greet(params) {
    const { id, title, version, instructions } = this.#surface;
    this.#version = VERSIONS.includes(params.protocolVersion) ? params.protocolVersion : VERSIONS[0];
    return {
      protocolVersion: this.#version,
      capabilities: { tools: {}, resources: {}, prompts: {} },
      serverInfo: { name: `${id}-mcp`, title, version },
      instructions,
    };
  }

  /** @param {Json} params @param {AbortSignal} signal */
  async #tool({ name, arguments: args = {} }, signal) {
    if (!this.#surface.tools.some((tool) => tool.name === name)) throw new Fault(-32602, 'Unknown tool.');
    if (!isObject(args)) throw new Fault(-32602, 'The arguments of a tool are an object.');
    const answer = await this.#call(name, args, signal);
    if ('error' in answer) return { content: [{ type: 'text', text: answer.error }], isError: true };
    const { png, ...data } = answer.data;
    const picture = typeof png === 'string' ? [{ type: 'image', data: png, mimeType: 'image/png' }] : [];
    const content = [...picture, { type: 'text', text: JSON.stringify(data) }];
    return this.#version < '2025-06-18' ? { content } : { content, structuredContent: data };
  }

  /** @param {string} uri @param {AbortSignal} signal */
  async #resource(uri, signal) {
    const found = this.#source(uri);
    if (found === null) throw new Fault(-32002, 'Unknown resource.');
    const answer = await this.#call(found.tool, found.arguments, signal);
    if ('error' in answer) throw new Fault(-32603, answer.error);
    const { png, ...data } = answer.data;
    return {
      contents: [
        typeof png === 'string'
          ? { uri, mimeType: 'image/png', blob: png }
          : { uri, mimeType: found.mimeType, text: JSON.stringify(data) },
      ],
    };
  }

  /** @param {string} uri @returns {{ tool: string, arguments: Json, mimeType: string } | null} */
  #source(uri) {
    const fixed = this.#surface.resources.find((resource) => resource.uri === uri);
    if (fixed) return fixed;
    for (const { uriTemplate, tool, argument, mimeType } of this.#surface.templates) {
      const start = uriTemplate.slice(0, uriTemplate.indexOf('{'));
      if (!uri.startsWith(start) || uri === start) continue;
      try {
        return { tool, arguments: { [argument]: decodeURIComponent(uri.slice(start.length)) }, mimeType };
      } catch {
        return null;
      }
    }
    return null;
  }

  /** @param {Json} params */
  #prompt({ name, arguments: given = {} }) {
    const prompt = this.#surface.prompts.find((one) => one.name === name);
    if (prompt === undefined) throw new Fault(-32602, 'Unknown prompt.');
    let text = prompt.text;
    for (const argument of prompt.arguments) {
      const value = given[argument.name];
      if (argument.required && typeof value !== 'string') throw new Fault(-32602, `Give ${argument.name} as text.`);
      text = text.replace(`{${argument.name}}`, () => String(value ?? ''));
    }
    return { description: prompt.description, messages: [{ role: 'user', content: { type: 'text', text } }] };
  }
}

/** @param {string | number | null} id @param {Fault} fault */
const failed = (id, { code, message }) => ({ jsonrpc: '2.0', id, error: { code, message } });
