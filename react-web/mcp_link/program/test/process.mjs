import { spawn } from 'node:child_process';
import { createInterface } from 'node:readline';
import { dial } from '../core.mjs';

const FIRST = 4;
const WIRES = 12;

// Stands in the program before its own code. Instead of opening a port it takes
// the pipes that the test has handed to it.
const PORTLESS = `
  import { Server, Socket } from 'node:net';
  let server = null;
  Server.prototype.listen = function (_, ready) {
    server = this;
    process.nextTick(ready);
    return this;
  };
  Socket.prototype.connect = () => { throw new Error('A test connects to nothing.'); };
  process.on('message', (fd) => server?.emit('connection', new Socket({ fd, readable: true, writable: true })));
  process.channel.unref();
`;

/**
 * The downloaded file as a process of its own, with an MCP client at its standard input. No port is
 * opened: every connection is a pipe.
 */
export class Program {
  #child;
  #wires = 0;
  #last = 0;
  /** @type {Map<number, (message: any) => void>} */
  #open = new Map();

  /** @param {string} path @param {number} port */
  constructor(path, port) {
    this.port = port;
    this.#child = spawn(
      process.execPath,
      ['--import', `data:text/javascript,${encodeURIComponent(PORTLESS)}`, path],
      { stdio: ['pipe', 'pipe', 'inherit', 'ipc', ...Array(WIRES).fill('pipe')] },
    );
    createInterface({ input: this.#child.stdout }).on('line', (line) => {
      const message = JSON.parse(line);
      this.#open.get(message.id)?.(message);
      this.#open.delete(message.id);
    });
  }

  /** A WebSocket to the program, as a page of `origin` opens it. @param {string} origin */
  connect(origin) {
    const fd = FIRST + this.#wires;
    if (this.#wires === WIRES) throw new Error('All pipes are used.');
    this.#wires += 1;
    const socket = /** @type {import('node:net').Socket} */ (this.#child.stdio[fd]);
    this.#child.send(fd);
    return dial(socket, this.port, { Origin: origin });
  }

  /**
   * Leads a socket of the page here, as Playwright's `routeWebSocket` hands it over.
   * @param {any} line @param {string} origin
   */
  async carry(line, origin) {
    /** @type {string[]} */
    const early = [];
    /** @type {import('../core.mjs').Wire | null} */
    let wire = null;
    line.onMessage((/** @type {string} */ text) => (wire ? wire.send(JSON.parse(text)) : early.push(text)));
    line.onClose(() => wire?.close(1000));
    try {
      wire = await this.connect(origin);
    } catch {
      return line.close();
    }
    wire.onMessage = (message) => line.send(JSON.stringify(message));
    wire.onClose = (code) => line.close(code >= 3000 ? { code } : {}).catch(() => {});
    for (const text of early) wire.send(JSON.parse(text));
  }

  /** @param {string} method @param {any} [params] @returns {Promise<any>} */
  ask(method, params = {}) {
    const id = (this.#last += 1);
    const answer = new Promise((resolve) => this.#open.set(id, resolve));
    this.#child.stdin.write(`${JSON.stringify({ jsonrpc: '2.0', id, method, params })}\n`);
    return answer;
  }

  /** @param {string} name @param {any} [args] */
  async call(name, args = {}) {
    const { result, error } = await this.ask('tools/call', { name, arguments: args });
    if (error) throw new Error(error.message);
    return result;
  }

  /** The client ends. @returns {Promise<number | null>} */
  end() {
    const { exitCode, signalCode } = this.#child;
    if (exitCode !== null || signalCode !== null) return Promise.resolve(exitCode);
    return new Promise((resolve) => {
      this.#child.once('exit', resolve);
      this.#child.stdin.end();
    });
  }
}
