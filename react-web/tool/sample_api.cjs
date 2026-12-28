// The sample servers of a page from disk, for checks of the hosted page.
//   const servers = require('./sample_api.cjs')();
//   const {page} = await open({hosted: true, ...servers.options});
// `options` has the saved pairings and answers requests and sockets. The
// servers are survival.test, creative.test, network.test and old.test.
// `calls` lists every request as 'POST survival.test/actions/gc/execute'.
// `down` holds the names of servers that do not answer, and `faults` answers
// a call from that list with {status, json} instead.
const fs = require('fs');
const path = require('path');
const zlib = require('zlib');

const folder = path.join(process.env.BUILD_DIR || path.join(__dirname, '../build'), 'checks');
globalThis.self ??= globalThis;
globalThis.sampleText = name => fs.readFileSync(path.join(folder, name), 'utf8');
globalThis.samplePack = bytes => new Uint8Array(zlib.gzipSync(bytes));
require(path.join(folder, 'sample_api.js'));

module.exports = () => {
  // A hosted page reaches its servers over HTTPS only.
  const saved = JSON.parse(globalThis.sampleText('sample/index.json')).saved
    .map(entry => ({...entry, host: entry.host.replace(/sample$/, 'test'), secure: true}));
  const hosts = new Set(saved.map(entry => entry.host));
  const answer = globalThis.sampleFleet();
  const calls = [];
  const down = new Set();
  const faults = {};

  const ask = async (method, url, authorization = null, body = null) => {
    const host = url.hostname;
    if (!hosts.has(host) || down.has(host)) return null;
    const call = `${method} ${host}${url.pathname.replaceAll('/api/v1', '')}`;
    calls.push(call + url.search);
    if (faults[call]) return faults[call];
    const there = new URL(url);
    there.hostname = host.replace(/test$/, 'sample');
    try {
      const {status, type, bytes} = await answer(method, there.href, authorization, body);
      return {status, body: Buffer.from(bytes), headers: {'content-type': type}};
    } catch (_) {
      return null;
    }
  };

  // Values, or new log lines, once a second after the first frame, which has
  // the token.
  const socket = (url, line) => {
    const log = url.pathname.endsWith('/logs');
    const at = new URL(url.pathname.replace(/ws\/\w+$/, log ? 'api/v1/logs' : 'api/v1/metrics'), `https://${url.host}`);
    let last;
    let timer;
    const send = async token => {
      at.search = log ? `limit=200${last === undefined ? '' : `&after=${last}`}` : 'compact=1';
      const answer = await ask('GET', at, token);
      if (answer?.status !== 200) return line.close({code: answer?.status === 401 ? 4401 : 1011});
      if (!log) return line.send(answer.body.toString());
      const {data, lastSeq} = JSON.parse(answer.body);
      if (last !== undefined && data.length) line.send(JSON.stringify({type: 'logs', lines: data}));
      last = lastSeq;
    };
    line.onMessage(message => {
      const token = `Bearer ${JSON.parse(message).token}`;
      const next = () => send(token).catch(() => clearInterval(timer));
      clearInterval(timer);
      timer = setInterval(next, 1000);
      next();
    });
    line.onClose(() => clearInterval(timer));
  };

  return {
    calls, down, faults, saved,
    options: {
      storage: {'reactor.fleet': JSON.stringify(saved)},
      api: (url, request) => ask(request.method(), url, request.headers().authorization, request.postData()),
      sockets: socket,
    },
  };
};
