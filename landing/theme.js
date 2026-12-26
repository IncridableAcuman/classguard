// ClassGuard landing page: light, dark or the system's theme. Loaded in <head> before the page is drawn, so the page
// never flashes in the wrong theme. The choice is saved in the browser (key classguard.theme); "system" follows the
// operating system and changes with it.
(function () {
  'use strict';
  const KEY = 'classguard.theme';
  const MODES = ['light', 'dark', 'system'];
  const media = window.matchMedia ? window.matchMedia('(prefers-color-scheme: dark)') : null;
  let mode = 'system';
  try {
    const saved = localStorage.getItem(KEY);
    if (MODES.includes(saved)) mode = saved;
  } catch (e) { /* storage may be blocked */ }

  function apply() {
    const dark = mode === 'dark' || (mode === 'system' && !!media && media.matches);
    const root = document.documentElement;
    root.dataset.theme = dark ? 'dark' : 'light';
    root.style.colorScheme = dark ? 'dark' : 'light';
    const meta = document.querySelector('meta[name="theme-color"]');
    if (meta) meta.setAttribute('content', '#0b1020');
    document.querySelectorAll('[data-theme-mode]').forEach((b) => b.setAttribute('aria-pressed', String(b.dataset.themeMode === mode)));
  }

  if (media) {
    const onChange = () => { if (mode === 'system') apply(); };
    if (media.addEventListener) media.addEventListener('change', onChange); else if (media.addListener) media.addListener(onChange);
  }

  window.CLASSGUARD_THEME = {
    get: () => mode,
    set(next) {
      if (!MODES.includes(next)) return;
      mode = next;
      try { localStorage.setItem(KEY, mode); } catch (e) { /* ignore */ }
      apply();
    },
    apply,
  };
  apply();
})();
