// The map under a hand, from disk: one canvas in the pixels of the screen,
// drags, the wheel, two fingers, the keys, and a saved grid as a picture. On
// the hosted page a long drag does not flood the server.
//   node tool/checks/map.cjs
const assert = require('assert/strict');
const fs = require('fs');
const {open} = require('../page.cjs');
const sampleServers = require('../sample_api.cjs');

const wait = {timeout: 15000};
const start = '/server/s1/map';
const near = (value, wanted, slack, what) => assert.ok(Math.abs(value - wanted) <= slack, `${what}: ${value} is not ${wanted}`);

async function visit(options, work) {
  const {browser, context, page, problems} = await open({at: start, locale: 'en-US', ...options});
  page.setDefaultTimeout(wait.timeout);
  const map = page.locator('#map');
  // The address has the middle in blocks, a moment after a move.
  const place = () => page.evaluate(() => {
    const {hash, search} = location;
    const query = new URLSearchParams(hash.includes('?') ? hash.split('?')[1] : search);
    return {x: Math.floor(query.get('x') / 16), z: Math.floor(query.get('z') / 16), r: Number(query.get('r'))};
  });
  const rests = async (wanted, what) => {
    let now;
    for (const end = Date.now() + 5000; Date.now() < end; await page.waitForTimeout(100)) {
      now = await place();
      if (Object.entries(wanted).every(([key, value]) => Math.abs(now[key] - value) <= 1)) return now;
    }
    return assert.fail(`${what}: ${JSON.stringify(now)} is not ${JSON.stringify(wanted)}`);
  };
  const picture = () => map.locator('canvas').evaluate(canvas => canvas.toDataURL());
  const canvases = () => map.locator('canvas').evaluateAll(all => all.map(canvas => {
    const {width, height} = canvas.getBoundingClientRect();
    return [canvas.width, canvas.height, Math.round(width * devicePixelRatio), Math.round(height * devicePixelRatio)];
  }));
  const inPixels = async what => {
    let all;
    for (const end = Date.now() + 5000; Date.now() < end; await page.waitForTimeout(100)) {
      all = await canvases();
      const [[wide, high, ...wanted]] = all;
      if (all.length === 1 && wide === wanted[0] && high === wanted[1] && Math.min(wide, high) > 200) return;
    }
    assert.fail(`${what}: ${JSON.stringify(all)} is not one canvas in the pixels of the screen`);
  };
  try {
    await map.locator('canvas').waitFor();
    await page.getByText(/^Data from/).or(page.getByText('Spawn')).first().waitFor({state: 'attached'});
    await page.waitForTimeout(600);
    const box = await map.boundingBox();
    await work({context, page, map, box, middle: [box.x + box.width / 2, box.y + box.height / 2], place, rests, picture, inPixels});
    assert.deepEqual(problems, []);
  } finally {
    await browser.close();
  }
}

const canvas = () => visit({width: 1440, height: 900}, async ({context, page, inPixels}) => {
  await inPixels('at 1440');
  const line = await context.newCDPSession(page);
  const screen = (width, height, deviceScaleFactor) => line.send('Emulation.setDeviceMetricsOverride', {width, height, deviceScaleFactor, mobile: false});
  await screen(1200, 800, 2);
  await inPixels('on a finer screen');
  await page.getByRole('combobox', {name: 'Heatmap'}).click();
  await page.getByRole('option', {name: 'Entity pressure'}).click();
  await page.waitForTimeout(600);
  await inPixels('with another map');
});

const dragging = () => visit({width: 1440, height: 900}, async ({page, map, middle: [x, y], place, rests, picture}) => {
  const before = await picture();
  const from = await place();
  const edge = await map.evaluate(element => Math.min(element.clientWidth, element.clientHeight));
  const chunk = edge / (from.r * 2 + 1);
  await page.mouse.move(x, y);
  await page.mouse.down();
  await page.mouse.move(x - chunk * 3, y + chunk * 2, {steps: 12});
  assert.notEqual(await picture(), before, 'the map follows before the hand lets go');
  await page.mouse.up();
  await rests({x: from.x + 3, z: from.z - 2, r: from.r}, 'dragged');
  assert.equal(await page.locator('#map-cell').count(), 0, 'a drag picks nothing');
  await page.mouse.click(x, y);
  const cell = await page.locator('#map-cell').textContent();
  assert.match(cell, /^Chunk \d+, -\d+, /, 'a click picks a cell');
  await page.getByRole('heading', {name: cell.split(', ').slice(0, 2).join(', ')}).waitFor();
});

const turning = () => visit({width: 1440, height: 900}, async ({page, box, middle: [x, y], place, rests}) => {
  const under = () => page.getByRole('main').innerText().then(text => /Chunks? (-?\d+)[^,]*, (-?\d+)/.exec(text)?.slice(1).map(Number));
  const at = [box.x + box.width * .75, box.y + box.height * .3];
  await page.mouse.move(...at);
  await page.waitForTimeout(200);
  const cell = await under();
  await page.mouse.wheel(0, -100);
  await rests({r: 4}, 'one step in');
  await page.mouse.move(at[0] + 1, at[1]);
  await page.waitForTimeout(200);
  assert.deepEqual(await under(), cell, 'the chunk under the pointer stays');
  await page.mouse.wheel(0, 100);
  await rests({x: 0, z: 0, r: 8}, 'and back');
  // Two fingers on a trackpad.
  await page.mouse.move(x, y);
  await page.keyboard.down('Control');
  for (let step = 0; step < 5; step++) await page.mouse.wheel(0, 14);
  await page.keyboard.up('Control');
  await page.waitForTimeout(600);
  const wide = await place();
  assert.ok(wide.r > 12 && wide.r < 22, `a pinch on a trackpad goes to ${wide.r}`);
  assert.equal(await page.evaluate(() => visualViewport.scale), 1, 'the page keeps its size');
});

const keys = () => visit({width: 1440, height: 900}, async ({context, page, map, rests}) => {
  await context.grantPermissions(['clipboard-read', 'clipboard-write']).catch(() => {});
  await map.focus();
  const cell = page.locator('#map-cell');
  await page.keyboard.press('ArrowRight');
  assert.match(await cell.textContent(), /^Chunk 0, 0, /, 'the first step picks the middle');
  await page.keyboard.press('ArrowRight');
  await page.keyboard.press('ArrowUp');
  assert.match(await cell.textContent(), /^Chunk 1, -1, /);
  await page.keyboard.press('Shift+ArrowRight');
  await page.waitForTimeout(500);
  const moved = await rests({z: 0, r: 8}, 'moved');
  assert.ok(moved.x > 0, `Shift and an arrow move the map, x is ${moved.x}`);
  await page.keyboard.press('Home');
  await rests({x: 0, z: 0, r: 8}, 'back at the spawn');
  await page.keyboard.press('+');
  await rests({r: 4}, 'closer');
  await page.keyboard.press('-');
  await page.keyboard.press('-');
  await rests({r: 16}, 'wider');
  await page.keyboard.press('Enter');
  await page.getByText(/copied/i).first().waitFor();
});

const pinching = () => visit({width: 390, height: 844, coarse: true}, async ({context, page, middle: [x, y], place, rests, inPixels}) => {
  await inPixels('on a phone');
  const line = await context.newCDPSession(page);
  const touch = (type, ...points) => line.send('Input.dispatchTouchEvent', {type, touchPoints: points.map(([px, py], id) => ({x: px, y: py, id}))});
  const {r} = await place();
  const apart = 50;
  await touch('touchStart', [x - apart, y], [x + apart, y]);
  for (let step = 1; step <= 10; step++) await touch('touchMove', [x - apart - step * 5, y], [x + apart + step * 5, y]);
  await touch('touchEnd');
  const close = await rests({r: r / 2}, 'two fingers apart');
  assert.equal(await page.evaluate(() => visualViewport.scale), 1, 'the page keeps its size');
  assert.equal(await page.locator('#map-cell').count(), 0, 'two fingers pick nothing');
  await touch('touchStart', [x, y]);
  for (let step = 1; step <= 10; step++) await touch('touchMove', [x, y - step * 12]);
  await touch('touchEnd');
  await page.waitForTimeout(600);
  const moved = await place();
  assert.ok(moved.z > close.z, `one finger moves the map, z is ${moved.z}`);
  await page.touchscreen.tap(x, y);
  assert.match(await page.locator('#map-cell').textContent(), /^Chunk /, 'a tap picks a cell');
  await page.getByRole('main').getByRole('tab', {name: /^Chunk /}).click();
  await page.getByRole('button', {name: 'Copy position'}).waitFor();
});

const picture = async () => {
  const {browser, page, problems} = await open({at: '/server/s1/profiler?tab=snapshots', locale: 'en-US'});
  page.setDefaultTimeout(wait.timeout);
  try {
    await page.getByRole('main').getByRole('link', {name: /^Heatmap, /}).click();
    await page.locator('#map canvas').waitFor();
    await page.getByRole('main').getByRole('button', {name: 'More actions'}).click();
    const [file] = await Promise.all([
      page.waitForEvent('download'),
      page.getByRole('menuitem', {name: 'Save as a picture'}).click(),
    ]);
    assert.match(file.suggestedFilename(), /\.png$/);
    const bytes = fs.readFileSync(await file.path());
    assert.equal(bytes.subarray(1, 4).toString(), 'PNG');
    const [wide, high] = [bytes.readUInt32BE(16), bytes.readUInt32BE(20)];
    near(wide, 768, 60, 'the width of the picture');
    near(high, wide + 36, 60, 'its height');
    assert.deepEqual(problems, []);
  } finally {
    await browser.close();
  }
};

const asking = async () => {
  const servers = sampleServers();
  let running = 0;
  let most = 0;
  const {browser, page} = await open({
    ...servers.options, hosted: true, at: start, width: 1440, height: 900, locale: 'en-US',
    api: async (url, request) => {
      const grid = /\/heatmaps?\/./.test(url.pathname);
      if (grid) most = Math.max(most, ++running);
      try {
        return await servers.options.api(url, request);
      } finally {
        if (grid) running--;
      }
    },
  });
  try {
    await page.locator('#map canvas').waitFor(wait);
    await page.waitForTimeout(1500);
    const {x, y, width, height} = await page.locator('#map').boundingBox();
    const grids = () => servers.calls.filter(call => /\/heatmaps?\/./.test(call)).length;
    const before = grids();
    const began = Date.now();
    await page.mouse.move(x + width * .8, y + height / 2);
    await page.mouse.down();
    for (let step = 1; step <= 40; step++) {
      await page.mouse.move(x + width * .8 - step * 12, y + height / 2);
      await page.waitForTimeout(40);
    }
    await page.mouse.up();
    await page.waitForTimeout(500);
    const asked = grids() - before;
    const least = Math.ceil((Date.now() - began) / 250) + 1;
    assert.ok(asked > 1, `${asked} requests: the map fills up while it moves`);
    assert.ok(asked <= least, `${asked} requests in ${Date.now() - began} ms`);
    assert.equal(most, 1, 'never two requests at once');
  } finally {
    await browser.close();
  }
};

(async () => {
  for (const each of [canvas, dragging, turning, keys, pinching, picture, asking]) {
    await each();
    console.log(`${each.name}: fine`);
  }
})().catch(error => {
  console.error(error);
  process.exitCode = 1;
});
