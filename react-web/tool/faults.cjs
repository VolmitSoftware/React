// What must be true of every place in every window: nothing scrolls sideways,
// no control is cut off, every control has a name and room for a finger, text
// stands out from its ground, rows of one list are equally high, and no box
// stands in a box. Runs in the page, and gives one line for each fault.
module.exports = coarse => {
  const found = new Set();
  const view = document.documentElement;
  const shown = element => {
    const box = element.getBoundingClientRect();
    const style = getComputedStyle(element);
    return box.width > 0 && box.height > 0 && box.bottom > 0 && style.visibility !== 'hidden' && Number(style.opacity) > 0
      && !element.closest('[inert], [aria-hidden=true]');
  };
  const nameOf = element => (element.getAttribute('aria-label')
    || (element.getAttribute('aria-labelledby') || '').split(' ').map(id => document.getElementById(id)?.textContent).join(' ').trim()
    || [...element.labels || []].map(label => label.textContent).join(' ').trim()
    || element.textContent.trim() || element.title || '').replace(/\s+/g, ' ').slice(0, 60);
  // The box with a border that belongs to a field or to one of several choices.
  const frameOf = element => {
    if (!element.matches('input, [role=radio]')) return 0;
    for (let around = element.parentElement, steps = 0; around && steps < 4; around = around.parentElement, steps++) {
      if (parseFloat(getComputedStyle(around).borderTopWidth) > 0) return around.getBoundingClientRect().height;
    }
    return 0;
  };
  const tell = (element, words) => found.add(`${element.getAttribute('role') || element.localName} "${nameOf(element)}" ${words}`);

  if (view.scrollWidth > view.clientWidth) found.add(`the page is ${view.scrollWidth - view.clientWidth} px too wide`);
  // What cannot be scrolled by hand must not be scrolled by the focus either.
  for (const element of [view, ...document.querySelectorAll('body, body *')]) {
    if (element.scrollTop > 0 && (element === view || /hidden|clip/.test(getComputedStyle(element).overflowY))) {
      tell(element, `is scrolled by ${element.scrollTop} px and shows no bar`);
    }
  }
  for (const element of document.querySelectorAll('main, main *')) {
    const over = element.scrollWidth - element.clientWidth;
    if (over < 2 || element.clientHeight < 200 || element.matches('textarea, pre, [role=log]')) continue;
    if (getComputedStyle(element).overflowX !== 'visible' && shown(element)) tell(element, `holds ${over} px more than its width`);
  }
  const controls = [...document.querySelectorAll('a[href], button, input, select, textarea, [tabindex], [role=button], [role=tab], [role=slider], [role=switch], [role=option], [role=menuitem]')]
    .filter(element => element.type !== 'hidden' && shown(element));
  for (const element of controls) {
    const box = element.getBoundingClientRect();
    if (element.tabIndex >= 0 && !nameOf(element) && !element.placeholder) tell(element, 'has no name');
    // What scrolls sideways may hold more than it shows.
    let [left, right] = [-Infinity, Infinity];
    let around = element.parentElement;
    for (; around; around = around.parentElement) {
      const {overflowX} = getComputedStyle(around);
      if (/auto|scroll/.test(overflowX) && around.scrollWidth > around.clientWidth + 1) break;
      if (overflowX === 'visible') continue;
      const area = around.getBoundingClientRect();
      [left, right] = [Math.max(left, area.left), Math.min(right, area.right)];
    }
    if (!around) [left, right] = [Math.max(left, 0), Math.min(right, view.clientWidth)];
    const cut = Math.round(Math.max(left - box.left, box.right - right));
    if (cut > 1) tell(element, `is cut off by ${cut} px`);
    if (coarse && element.tabIndex >= 0 && element.matches('a, button, input, select, [role=button], [role=tab], [role=switch]')) {
      // A label or a box around a small control takes the touch as well.
      const reach = ['::before', '::after'].map(part => getComputedStyle(element, part))
        .filter(style => style.content !== 'none' && style.position === 'absolute').map(style => parseFloat(style.height));
      const around = Math.max(element.closest('label, [data-caret]')?.getBoundingClientRect().height ?? 0, frameOf(element));
      const height = Math.max(box.height, around, ...reach.filter(Number.isFinite));
      if (height < 43.5) tell(element, `is ${Math.round(height)} px high for a finger`);
    }
  }

  const scroller = element => {
    for (let around = element.parentElement; around; around = around.parentElement) {
      if (/auto|scroll/.test(getComputedStyle(around).overflowX) && around.scrollWidth > around.clientWidth + 1) return around;
    }
    return null;
  };
  for (const element of document.querySelectorAll('body *')) {
    if (element.children.length || !shown(element)) continue;
    const text = element.textContent.trim().slice(0, 60);
    const box = element.getBoundingClientRect();
    const out = Math.round(Math.max(-box.left, box.right - view.clientWidth));
    if (out > 1 && element.closest('main') && !scroller(element)) found.add(`${element.localName} "${text}" reaches ${out} px out of the window`);
    const style = getComputedStyle(element);
    if (text && element.clientWidth > 1 && element.scrollWidth > element.clientWidth + 1 && style.overflowX === 'hidden' && style.textOverflow !== 'ellipsis') {
      found.add(`"${text}" is cut without a mark`);
    }
  }

  // WCAG 1.4.3, except for what cannot be used now.
  const rgb = color => (/rgba?\(([^)]+)\)/.exec(color)?.[1] ?? '0,0,0,0').split(/[ ,/]+/).filter(Boolean).map(Number);
  const light = ([red, green, blue]) => [red, green, blue].map(part => part / 255)
    .map(part => part <= .03928 ? part / 12.92 : ((part + .055) / 1.055) ** 2.4)
    .reduce((sum, part, index) => sum + part * [.2126, .7152, .0722][index], 0);
  const over = ([red, green, blue, alpha = 1], [r, g, b]) => [red * alpha + r * (1 - alpha), green * alpha + g * (1 - alpha), blue * alpha + b * (1 - alpha)];
  const groundOf = element => {
    const layers = [];
    for (let around = element; around; around = around.parentElement) {
      const style = getComputedStyle(around);
      if (style.backgroundImage !== 'none') return null;
      const color = rgb(style.backgroundColor);
      layers.push(color);
      if ((color[3] ?? 1) === 1) break;
    }
    return layers.reduceRight((ground, color) => over(color, ground), [255, 255, 255]);
  };
  for (const element of document.querySelectorAll('body *')) {
    if (![...element.childNodes].some(node => node.nodeType === 3 && node.textContent.trim()) || !shown(element)) continue;
    if (element.closest('[disabled], [aria-disabled=true], canvas, svg')) continue;
    let faded = 1;
    for (let around = element; around; around = around.parentElement) faded *= Number(getComputedStyle(around).opacity);
    const ground = groundOf(element);
    if (!ground || faded < 1) continue;
    const [one, other] = [light(over(rgb(getComputedStyle(element).color), ground)), light(ground)];
    const contrast = (Math.max(one, other) + .05) / (Math.min(one, other) + .05);
    if (contrast < 4.5) found.add(`"${element.textContent.trim().slice(0, 40)}" stands out by only ${contrast.toFixed(2)}`);
  }

  const linesOf = row => {
    const range = document.createRange();
    range.selectNodeContents(row);
    const middles = [...range.getClientRects()].filter(({width}) => width > 0).map(({top, bottom}) => (top + bottom) / 2).sort((a, b) => a - b);
    return middles.filter((middle, index) => index === 0 || middle - middles[index - 1] > 9).length;
  };
  for (const list of document.querySelectorAll('[role=group], [role=listbox]')) {
    const heights = {};
    for (const row of list.querySelectorAll('[data-group="work-row"]')) {
      if (row.parentElement.closest('[role=group], [role=listbox]') !== list || !shown(row)) continue;
      (heights[linesOf(row)] ??= new Set()).add(Math.round(row.getBoundingClientRect().height));
    }
    for (const some of Object.values(heights)) {
      if (some.size > 1) found.add(`rows of "${nameOf(list)}" are ${[...some].join(' and ')} px high`);
    }
  }

  // A list of servers that goes on ends in the middle of a row.
  const servers = document.getElementById('side-servers');
  if (servers && shown(servers) && servers.scrollHeight > servers.clientHeight + 1 && servers.scrollTop === 0) {
    const end = servers.getBoundingClientRect().bottom;
    const cut = [...servers.querySelectorAll('[data-group="work-row"]')].map(row => row.getBoundingClientRect())
      .some(row => row.top < end - row.height / 4 && row.bottom > end + row.height / 4);
    if (!cut) tell(servers, 'hides servers without a sign');
  }
  const isBox = element => {
    if (element.matches('button, a, input, select, textarea, [role=button], [role=switch], [role=tab]') || !shown(element)) return false;
    const style = getComputedStyle(element);
    const area = element.getBoundingClientRect();
    const sides = ['Top', 'Right', 'Bottom', 'Left'].filter(side => parseFloat(style[`border${side}Width`]) > 0
      && style[`border${side}Style`] !== 'none' && !/^rgba\(.*, 0\)$/.test(style[`border${side}Color`]));
    return sides.length === 4 && area.width > 160 && area.height > 60;
  };
  for (const main of document.querySelectorAll('main')) {
    for (const element of [...main.querySelectorAll('*')].filter(isBox)) {
      for (let around = element.parentElement; around && around !== main; around = around.parentElement) {
        if (isBox(around)) { tell(element, 'is a box in a box'); break; }
      }
    }
  }
  return [...found];
};
