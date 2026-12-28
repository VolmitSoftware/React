// Colors the page and names its language before the program is there. The
// program sets the same values again when it starts.
(() => {
  const stored = key => {
    try { return localStorage.getItem(key); } catch (_) { return null; }
  };
  const root = document.documentElement;

  const choice = stored('reactor.theme');
  const dark = choice === 'dark' || choice !== 'light' &&
    matchMedia('(prefers-color-scheme: dark)').matches;
  root.classList.add(dark ? 'dark' : 'light');
  document.querySelector('meta[name=theme-color]').content = dark ? '#1b1c1f' : '#ffffff';

  // The names a browser may ask with: language tag, right to left, own name.
  const languages = {
    'en': ['en-US', false, 'en_US'],
    'de': ['de-DE', false, 'de_DE'],
    'es': ['es-ES', false, 'es_ES'],
    'fi': ['fi-FI', false, 'fi_FI'],
    'fr': ['fr-FR', false, 'fr_FR'],
    'he': ['he-IL', true, 'he_IL'],
    'it': ['it-IT', false, 'it_IT'],
    'ja': ['ja-JP', false, 'ja-JP'],
    'ko': ['ko-KR', false, 'ko_KR'],
    'lt': ['lt-LT', false, 'lt_LT'],
    'nl': ['nl-NL', false, 'nl_NL'],
    'pl': ['pl-PL', false, 'pl_PL'],
    'pt': ['pt-PT', false, 'pt_PT'],
    'ru': ['ru-RU', false, 'ru_RU'],
    'tr': ['tr-TR', false, 'tr_TR'],
    'vi': ['vi-VN', false, 'vi_VI'],
    'zh': ['zh-CN', false, 'zh_CN'],
    'zh-cn': ['zh-CN', false, 'zh_CN'],
    'zh-sg': ['zh-CN', false, 'zh_CN'],
    'zh-hans': ['zh-CN', false, 'zh_CN'],
    'zh-tw': ['zh-TW', false, 'zh_TW'],
    'zh-hk': ['zh-TW', false, 'zh_TW'],
    'zh-mo': ['zh-TW', false, 'zh_TW'],
    'zh-hant': ['zh-TW', false, 'zh_TW'],
  };
  const known = name => {
    const wanted = (name || '').replace('_', '-').toLowerCase();
    const parts = wanted.split('-');
    const traditional = parts[0] === 'zh' &&
      parts.some(part => ['tw', 'hk', 'mo', 'hant'].includes(part));
    return languages[wanted] || (traditional ? languages['zh-tw'] : languages[parts[0]]);
  };
  const [tag, rightToLeft, code] = [stored('reactor.locale'), ...navigator.languages]
    .map(known).find(Boolean) || languages.en;
  root.lang = tag;
  root.dir = rightToLeft ? 'rtl' : 'ltr';
  // A page on disk cannot be installed, and a browser reports the manifest
  // there as an error.
  if (location.protocol !== 'file:') {
    document.getElementById('reactor-manifest').href = 'manifests/' + code + '.webmanifest';
  }

  // The program takes `start` away with its first picture. An error before
  // that, or a program that does not arrive, leaves a page that says so.
  const failed = event => {
    const start = document.getElementById('start');
    const lost = event.target !== window && !event.target.defer;
    if (!start || lost) return;
    start.remove();
    const box = document.getElementById('failed');
    box.hidden = false;
    box.querySelector('button').onclick = () => location.reload();
  };
  addEventListener('error', failed, true);
  addEventListener('unhandledrejection', failed);
})();
