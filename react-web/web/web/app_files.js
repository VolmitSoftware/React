// A page on disk may not fetch. Script tags load its files instead: site.py
// writes each one a second time as a script under files/.
(() => {
  const missing = path =>
    Object.assign(new Error('Missing file: ' + path), { name: 'MissingFile' });
  const fromDisk = path => new Promise((resolve, reject) => {
    const script = document.createElement('script');
    let text;
    script.receive = value => { text = value; };
    script.onload = () => { script.remove(); resolve(text); };
    script.onerror = () => { script.remove(); reject(missing(path)); };
    script.src = 'files/' + path + '.js';
    document.head.append(script);
  });
  window.appFile = async path => {
    if (location.protocol === 'file:') {
      const binary = atob(await fromDisk(path));
      return Uint8Array.from(binary, part => part.charCodeAt(0));
    }
    const answer = await fetch(path);
    // The host answers an unknown address with the page itself.
    const page = (answer.headers.get('content-type') || '').startsWith('text/html');
    if (answer.status === 404 || page && !path.endsWith('.html')) throw missing(path);
    if (!answer.ok) throw new Error('HTTP ' + answer.status + ': ' + path);
    return new Uint8Array(await answer.arrayBuffer());
  };
})();
