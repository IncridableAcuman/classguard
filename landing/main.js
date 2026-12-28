// ClassGuard landing page: fills the page from content.js, switches language, runs the FAQ and the contact form.
(function () {
  'use strict';
  const { SITE, FOUNDER_PHOTOS, TEXT } = window.CLASSGUARD;
  const LANGS = ['uz', 'ru', 'en'];

  const ICONS = {
    calendar: '<rect x="3" y="5" width="18" height="16" rx="2"/><path d="M3 10h18M8 3v4M16 3v4"/><path d="m9 15 2 2 4-4"/>',
    globe: '<circle cx="12" cy="12" r="9"/><path d="M3 12h18M12 3c2.5 2.7 3.8 5.7 3.8 9s-1.3 6.3-3.8 9c-2.5-2.7-3.8-5.7-3.8-9S9.5 5.7 12 3Z"/>',
    list: '<path d="M9 6h11M9 12h11M9 18h11"/><path d="m3.5 6 1 1 2-2M3.5 12l1 1 2-2M3.5 18l1 1 2-2"/>',
    power: '<path d="M12 3v8"/><path d="M6.3 7.2a8 8 0 1 0 11.4 0"/>',
    pulse: '<path d="M3 12h4l2.5-6 4 12 2.5-6H21"/>',
    chip: '<rect x="6" y="6" width="12" height="12" rx="2"/><path d="M9 2v4M15 2v4M9 18v4M15 18v4M2 9h4M2 15h4M18 9h4M18 15h4"/>',
    shield: '<path d="M12 3 4 6.5v5.5c0 4.8 3.4 8.4 8 9.5 4.6-1.1 8-4.7 8-9.5V6.5L12 3Z"/><path d="m9 12 2 2 4-4"/>',
    doc: '<path d="M7 3h7l5 5v13H7z"/><path d="M14 3v5h5M10 13h6M10 17h6"/>',
    building: '<path d="M4 21V5l8-2v18M12 21h8V9l-8-2"/><path d="M7 8h2M7 12h2M7 16h2M15 12h2M15 16h2"/>',
    console: '<rect x="3" y="4" width="18" height="13" rx="2"/><path d="M8 21h8M12 17v4M7 9l2 2-2 2M11 13h4"/>',
    server: '<rect x="4" y="3" width="16" height="7" rx="1.5"/><rect x="4" y="14" width="16" height="7" rx="1.5"/><path d="M8 6.5h.01M8 17.5h.01"/>',
    agent: '<rect x="3" y="4" width="18" height="12" rx="2"/><path d="M2 20h20"/><path d="m9 10 2 2 4-4"/>',
  };
  const svg = (name, cls) =>
    `<svg class="${cls || 'ico'}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${ICONS[name] || ''}</svg>`;

  const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const get = (obj, path) => path.split('.').reduce((o, k) => (o == null ? o : o[k]), obj);
  const $ = (sel) => document.querySelector(sel);

  let lang = pickLanguage();
  let T = TEXT[lang];

  function pickLanguage() {
    const fromHash = new URLSearchParams(location.search).get('lang');
    if (LANGS.includes(fromHash)) return fromHash;
    try {
      const saved = localStorage.getItem('classguard.lang');
      if (LANGS.includes(saved)) return saved;
    } catch (e) { /* storage may be blocked */ }
    const nav = (navigator.language || '').slice(0, 2).toLowerCase();
    return nav === 'ru' ? 'ru' : nav === 'en' ? 'en' : 'uz';
  }

  function render() {
    T = TEXT[lang];
    document.documentElement.lang = lang;
    document.title = T.meta.title;
    $('meta[name="description"]').setAttribute('content', T.meta.description);

    document.querySelectorAll('[data-t]').forEach((el) => { el.textContent = get(T, el.dataset.t) ?? ''; });
    document.querySelectorAll('[data-t-aria]').forEach((el) => el.setAttribute('aria-label', get(T, el.dataset.tAria) ?? ''));
    document.querySelectorAll('[data-t-title]').forEach((el) => el.setAttribute('title', get(T, el.dataset.tTitle) ?? ''));
    document.querySelectorAll('[data-list]').forEach((el) => {
      const tag = el.dataset.item || 'li';
      el.innerHTML = (get(T, el.dataset.list) || []).map((x) => `<${tag}>${esc(x)}</${tag}>`).join('');
    });
    document.querySelectorAll('[data-lang]').forEach((b) => b.setAttribute('aria-pressed', String(b.dataset.lang === lang)));

    renderDemo();
    $('#problems-list').innerHTML = T.problems.items.map((it, i) => `
      <article class="problem reveal">
        <span class="problem__n">${String(i + 1).padStart(2, '0')}</span>
        <p class="problem__p">${esc(it.p)}</p>
        <p class="problem__s"><span class="arrow" aria-hidden="true">→</span>${esc(it.s)}</p>
      </article>`).join('');

    $('#features-list').innerHTML = T.features.items.map((it) => `
      <article class="feature reveal">
        <span class="feature__icon">${svg(it.icon)}</span>
        <h3>${esc(it.t)}</h3>
        <p>${esc(it.d)}</p>
      </article>`).join('');

    const nodeIcons = ['console', 'server', 'agent'];
    $('#flow').innerHTML = T.how.nodes.map((n, i) => `
      ${i ? '<div class="flow__link" aria-hidden="true"><span></span></div>' : ''}
      <div class="flow__node reveal">
        <span class="flow__icon">${svg(nodeIcons[i])}</span>
        <h3>${esc(n.t)}</h3>
        <p>${esc(n.d)}</p>
      </div>`).join('');

    $('#steps').innerHTML = T.setup.steps.map((s, i) => `
      <li class="step reveal"><span class="step__n">${i + 1}</span><div><h3>${esc(s.t)}</h3><p>${esc(s.d)}</p></div></li>`).join('');

    $('#plans').innerHTML = T.pricing.plans.map((p, i) => `
      <article class="plan reveal${i === 1 ? ' plan--hot' : ''}">
        ${i === 1 ? `<span class="plan__badge">${esc(T.pricing.popular)}</span>` : ''}
        <h3>${esc(p.n)}</h3>
        <p class="plan__d">${esc(p.d)}</p>
        <p class="plan__price">${esc(i === 0 ? T.pricing.free : T.pricing.contact)}</p>
        <ul>${p.f.map((f) => `<li>${esc(f)}</li>`).join('')}</ul>
        <a class="btn ${i === 1 ? 'btn--accent' : 'btn--line'}" href="#contact" data-plan="${esc(p.n)}">${esc(p.cta)}</a>
      </article>`).join('');

    $('#faq-list').innerHTML = T.faq.items.map((f, i) => `
      <div class="qa">
        <h3><button type="button" aria-expanded="false" aria-controls="qa-${i}" id="qb-${i}">
          <span>${esc(f.q)}</span><i aria-hidden="true"></i></button></h3>
        <div class="qa__a" id="qa-${i}" role="region" aria-labelledby="qb-${i}" hidden><p>${esc(f.a)}</p></div>
      </div>`).join('');
    if (typeof renderDownloads === 'function') renderDownloads();

    const people = T.founders.people;
    $('#founders-list').innerHTML = people.map((p, i) => {
      const photo = FOUNDER_PHOTOS[i];
      const initials = p.n.split(/\s+/).map((w) => w[0]).join('').slice(0, 2);
      const img = photo
        ? `<picture><source srcset="${esc(photo)}.webp" type="image/webp"><img src="${esc(photo)}.jpg" alt="${esc(p.n)}" loading="lazy" width="640" height="827"></picture>`
        : `<span class="founder__initials" aria-hidden="true">${esc(initials)}</span>`;
      return `
      <article class="founder slider__slide" role="group" aria-roledescription="slide" aria-label="${esc(T.founders.slide)} ${i + 1} / ${people.length}">
        <div class="founder__photo">${img}</div>
        <div class="founder__body">
          <h3>${esc(p.n)}</h3>
          <p class="founder__role">${esc(p.r)}</p>
          ${p.b ? `<p class="founder__bio">${esc(p.b)}</p>` : ''}
          ${p.github ? `<a class="founder__gh" href="https://github.com/${encodeURIComponent(p.github)}" target="_blank" rel="noopener"><svg viewBox="0 0 16 16" width="16" height="16" aria-hidden="true"><path fill="currentColor" d="M8 0C3.58 0 0 3.58 0 8c0 3.54 2.29 6.53 5.47 7.59.4.07.55-.17.55-.38 0-.19-.01-.82-.01-1.49-2.01.37-2.53-.49-2.69-.94-.09-.23-.48-.94-.82-1.13-.28-.15-.68-.52-.01-.53.63-.01 1.08.58 1.23.82.72 1.21 1.87.87 2.33.66.07-.52.28-.87.51-1.07-1.78-.2-3.64-.89-3.64-3.95 0-.87.31-1.59.82-2.15-.08-.2-.36-1.02.08-2.12 0 0 .67-.21 2.2.82.64-.18 1.32-.27 2-.27.68 0 1.36.09 2 .27 1.53-1.04 2.2-.82 2.2-.82.44 1.1.16 1.92.08 2.12.51.56.82 1.27.82 2.15 0 3.07-1.87 3.75-3.65 3.95.29.25.54.73.54 1.48 0 1.07-.01 1.93-.01 2.2 0 .21.15.46.55.38A8.01 8.01 0 0 0 16 8c0-4.42-3.58-8-8-8Z"/></svg>github.com/${esc(p.github)}</a>` : ''}
        </div>
      </article>`;
    }).join('');

    const C = T.contact;
    const ch = [
      ['phone', C.phone, SITE.phone, SITE.phone && `tel:${SITE.phone.replace(/[^\d+]/g, '')}`],
      ['email', C.email, SITE.email, SITE.email && `mailto:${SITE.email}`],
      ['telegram', C.telegram, SITE.telegram && `@${SITE.telegram}`, SITE.telegram && `https://t.me/${encodeURIComponent(SITE.telegram)}`],
      ['address', C.address, typeof SITE.address === 'object' && SITE.address ? SITE.address[lang] : SITE.address, ''],
    ];
    $('#channels').innerHTML = ch.map(([k, label, value, href]) => `
      <li class="channel channel--${k}">
        <span class="channel__label">${esc(label)}</span>
        ${value
          ? (href ? `<a href="${esc(href)}"${k === 'telegram' ? ' target="_blank" rel="noopener"' : ''}>${esc(value)}</a>` : `<span>${esc(value)}</span>`)
          : `<span class="channel__missing">${esc(C.missing)}</span>`}
      </li>`).join('');

    slider.reset(people.length);
    $('#form-note').textContent = '';
    observeReveal();
  }

  // A small, still picture of a room: 16 computers, a few locked or offline.
  function renderDemo() {
    const states = ['ok', 'ok', 'ok', 'lock', 'ok', 'ok', 'ok', 'ok', 'ok', 'off', 'ok', 'ok', 'ok', 'ok', 'lock', 'ok'];
    $('#demo-grid').innerHTML = states.map((s, i) => `
      <div class="pc pc--${s}${i === 6 ? ' pc--alert' : ''}"><span class="pc__screen"></span><small>PC-${String(i + 1).padStart(2, '0')}</small></div>`).join('');
  }

  let io;
  function observeReveal() {
    const items = document.querySelectorAll('.reveal:not(.is-in)');
    if (!('IntersectionObserver' in window) || matchMedia('(prefers-reduced-motion: reduce)').matches) {
      items.forEach((el) => el.classList.add('is-in'));
      return;
    }
    io = io || new IntersectionObserver((entries) => entries.forEach((e) => {
      if (e.isIntersecting) { e.target.classList.add('is-in'); io.unobserve(e.target); }
    }), { rootMargin: '0px 0px -8% 0px' });
    items.forEach((el) => io.observe(el));
  }

  // Founders: one card at a time, sliding along the x axis. Turns by itself every 5 s, stops while the pointer or the
  // keyboard focus is on it, while the tab is hidden and when the system asks for reduced motion. Arrows, dots, the
  // arrow keys and a swipe turn it by hand.
  const slider = (function () {
    const root = $('#founders-slider');
    const track = $('#founders-list');
    const dots = $('#founders-dots');
    const controls = $('#founders-controls');
    const reduced = matchMedia('(prefers-reduced-motion: reduce)');
    const DELAY = 5000;
    let count = 0;
    let index = 0;
    let timer = null;
    let paused = false;

    function show(next, fromUser) {
      if (count === 0) return;
      index = (next + count) % count;
      track.style.transform = `translateX(${-index * 100}%)`;
      track.querySelectorAll('.slider__slide').forEach((el, i) => {
        el.setAttribute('aria-hidden', String(i !== index));
        el.querySelectorAll('a, button').forEach((a) => { a.tabIndex = i === index ? 0 : -1; });
      });
      dots.querySelectorAll('button').forEach((b, i) => b.setAttribute('aria-current', String(i === index)));
      if (fromUser) restart();
    }
    function stop() { clearInterval(timer); timer = null; }
    function restart() {
      stop();
      if (count > 1 && !paused && !reduced.matches && !document.hidden) timer = setInterval(() => show(index + 1), DELAY);
    }

    root.addEventListener('click', (e) => {
      const arrow = e.target.closest('[data-slide]');
      if (arrow) show(index + (arrow.dataset.slide === 'next' ? 1 : -1), true);
      const dot = e.target.closest('[data-dot]');
      if (dot) show(Number(dot.dataset.dot), true);
    });
    root.addEventListener('keydown', (e) => {
      if (e.key === 'ArrowRight') { show(index + 1, true); e.preventDefault(); }
      if (e.key === 'ArrowLeft') { show(index - 1, true); e.preventDefault(); }
    });
    root.addEventListener('mouseenter', () => { paused = true; stop(); });
    root.addEventListener('mouseleave', () => { paused = false; restart(); });
    root.addEventListener('focusin', () => { paused = true; stop(); });
    root.addEventListener('focusout', (e) => { if (!root.contains(e.relatedTarget)) { paused = false; restart(); } });
    document.addEventListener('visibilitychange', restart);

    let startX = null;
    root.addEventListener('pointerdown', (e) => { if (e.pointerType !== 'mouse') startX = e.clientX; });
    root.addEventListener('pointerup', (e) => {
      if (startX === null) return;
      const dx = e.clientX - startX;
      startX = null;
      if (Math.abs(dx) > 40) show(index + (dx < 0 ? 1 : -1), true);
    });
    root.addEventListener('pointercancel', () => { startX = null; });

    return {
      reset(n) {
        count = n;
        controls.hidden = n < 2;
        dots.innerHTML = Array.from({ length: n }, (_, i) =>
          `<button type="button" data-dot="${i}" aria-label="${esc(T.founders.slide)} ${i + 1}"></button>`).join('');
        show(Math.min(index, Math.max(n - 1, 0)));
        restart();
      },
    };
  })();

  // Download: the installers the Platform Operator uploaded to this server, open without a session (D-282).
  const apiBase = (SITE.api || '').replace(/\/$/, '');
  var installers = {};   // var: render() may run before this line
  function megabytes(n) { return (n / 1048576).toFixed(1) + ' MB'; }
  function renderDownloads() {
    document.querySelectorAll('.dl[data-system]').forEach((card) => {
      const info = installers && installers[card.dataset.system];
      const meta = card.querySelector('[data-meta]');
      const link = card.querySelector('[data-file]');
      if (info === undefined) {
        meta.textContent = T.download.checking;
      } else if (info === null) {
        meta.textContent = T.download.missing;
      } else {
        meta.textContent = `${T.download.version} ${info.version} · ${T.download.size} ${megabytes(info.size)} · SHA-256 ${info.sha256.slice(0, 12)}…`;
      }
      link.toggleAttribute('aria-disabled', info === null);
      link.classList.toggle('is-off', info === null);
    });
  }
  document.querySelectorAll('.dl[data-system]').forEach((card) => {
    const system = card.dataset.system;
    card.querySelector('[data-file]').href = `${apiBase}/api/v1/public/agent-installer/file?system=${system}`;
    card.querySelector('[data-file]').addEventListener('click', (e) => { if (installers[system] === null) e.preventDefault(); });
    fetch(`${apiBase}/api/v1/public/agent-installer?system=${system}`, { headers: { Accept: 'application/json' } })
      .then((r) => (r.ok ? r.json() : r.status === 404 ? null : Promise.reject(r.status)))
      .then((info) => { installers[system] = info; renderDownloads(); })
      .catch(() => { delete installers[system]; const m = card.querySelector('[data-meta]'); m.textContent = ''; });
  });

  // "Sign in": the ClassGuard console (SITE.console, else the server in SITE.api, else this page's own server).
  const consoleBase = (SITE.console || SITE.api || '').replace(/\/$/, '');
  $('#console-link').href = consoleBase + '/dashboard';

  // Theme buttons (theme.js keeps and applies the choice).
  document.querySelectorAll('[data-theme-mode]').forEach((b) => b.addEventListener('click', () => window.CLASSGUARD_THEME.set(b.dataset.themeMode)));
  window.CLASSGUARD_THEME.apply();

  // Language buttons.
  document.querySelectorAll('[data-lang]').forEach((b) => b.addEventListener('click', () => {
    lang = b.dataset.lang;
    try { localStorage.setItem('classguard.lang', lang); } catch (e) { /* ignore */ }
    render();
  }));

  // FAQ: one open at a time.
  $('#faq-list').addEventListener('click', (e) => {
    const btn = e.target.closest('button[aria-controls]');
    if (!btn) return;
    const open = btn.getAttribute('aria-expanded') === 'true';
    document.querySelectorAll('#faq-list button[aria-expanded="true"]').forEach((b) => {
      b.setAttribute('aria-expanded', 'false');
      document.getElementById(b.getAttribute('aria-controls')).hidden = true;
    });
    if (!open) {
      btn.setAttribute('aria-expanded', 'true');
      document.getElementById(btn.getAttribute('aria-controls')).hidden = false;
    }
  });

  // A plan button fills the message with the plan name.
  document.addEventListener('click', (e) => {
    const a = e.target.closest('[data-plan]');
    if (!a) return;
    const msg = $('#form textarea[name="message"]');
    if (!msg.value) msg.value = `${T.nav.pricing}: ${a.dataset.plan}`;
  });

  // Mobile menu.
  const burger = $('.burger');
  const nav = $('#nav');
  burger.addEventListener('click', () => {
    const open = burger.getAttribute('aria-expanded') === 'true';
    burger.setAttribute('aria-expanded', String(!open));
    nav.classList.toggle('is-open', !open);
  });
  nav.addEventListener('click', (e) => {
    if (e.target.closest('a')) { burger.setAttribute('aria-expanded', 'false'); nav.classList.remove('is-open'); }
  });

  // Header shadow after scrolling.
  const top = $('.top');
  const onScroll = () => top.classList.toggle('is-scrolled', scrollY > 8);
  addEventListener('scroll', onScroll, { passive: true });
  onScroll();

  // Contact form: sent to the ClassGuard server (POST /api/v1/inquiries); the operator sees it under Inquiries.
  const FIELD_NAMES = { name: 'name', organization: 'org', phone: 'phone', computers: 'pcs', message: 'message' };
  $('#form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const f = e.target;
    const note = $('#form-note');
    const button = f.querySelector('button[type="submit"]');
    const F = T.contact.form;
    const v = (n) => f.elements[n].value.trim();
    const say = (text, kind) => { note.textContent = text; note.className = 'form__note' + (kind ? ' is-' + kind : ''); };
    if (!v('name') || !v('phone')) {
      say(F.required, 'error');
      (v('name') ? f.elements.phone : f.elements.name).focus();
      return;
    }
    const pcs = v('pcs') ? Number(v('pcs')) : null;
    const body = {
      name: v('name'),
      organization: v('org') || null,
      phone: v('phone'),
      computers: Number.isInteger(pcs) ? pcs : null,
      message: v('message') || null,
      language: lang,
      website: f.elements.website.value,
    };
    button.disabled = true;
    say(F.sending);
    try {
      const response = await fetch((SITE.api || '').replace(/\/$/, '') + '/api/v1/inquiries', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(body),
      });
      if (response.status === 201) {
        f.reset();
        say(F.sent, 'ok');
      } else if (response.status === 429) {
        say(F.tooMany, 'error');
      } else if (response.status === 422) {
        const answer = await response.json().catch(() => ({}));
        const input = f.elements[FIELD_NAMES[answer.field]];
        const label = input && input.closest('label') ? input.closest('label').querySelector('span').textContent : '';
        say(`${F.invalid} ${label}`.trim(), 'error');
        if (input) input.focus();
      } else {
        say(F.failed, 'error');
      }
    } catch (err) {
      say(F.failed, 'error');
    } finally {
      button.disabled = false;
    }
  });

  $('#year').textContent = new Date().getFullYear();
  render();
})();
