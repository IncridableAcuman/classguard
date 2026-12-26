# ClassGuard landing page

A static site with no build step and nothing loaded from other servers. Open `index.html` directly, or put the folder on any web host.

- `content.js`: every text of the page in Uzbek, Russian and English, the contact details (`SITE`) and the founders' photos.
- `assets/`: founder photos (`founder-N.webp` and `.jpg`, 640 px wide) and the favicon.
- Language: the buttons at the top; the choice is saved in the browser. `?lang=ru` opens a given language.
- Contact form: sent to the ClassGuard server (`POST /api/v1/inquiries`, server address in `SITE.api`); the Platform Operator sees it under Inquiries. On another address than the server, that address must be listed in `classguard.inquiry.allowed-origins`.
- Served by the ClassGuard server itself at `/welcome/` when `classguard.landing.directory` points at this folder (`scripts/local/start.sh` does): the form, the "Sign in" button and the console's "Sign out" then all work on one address. A console built for a landing page elsewhere sets `VITE_LANDING_URL`.
- Theme: light, dark or the system's (`theme.js`, saved in the browser). "Sign in" opens the console (`SITE.console`, else `SITE.api`, else this server).
- Founders: a slider, one card at a time along the x axis; it turns every 5 s unless the system asks for reduced motion.
- No inline scripts, styles or `data:` addresses: the server's content policy allows only its own files.
