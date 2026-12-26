# ClassGuard landing page

A static site with no build step and nothing loaded from other servers. Open `index.html` directly, or put the folder on any web host.

- `content.js`: every text of the page in Uzbek, Russian and English, the contact details (`SITE`) and the founders' photos.
- `assets/`: founder photos (`founder-N.webp` and `.jpg`, 640 px wide) and the favicon.
- Language: the buttons at the top; the choice is saved in the browser. `?lang=ru` opens a given language.
- Contact form: there is no server behind it. It opens the visitor's mail app addressed to `SITE.email`. Until an e-mail address is filled in, the form asks the visitor to use the phone or Telegram.

Bahrom Reyimberganov's card shows Izzatbek's photo for now. Put his own photo in `assets/founder-2.webp` and `assets/founder-2.jpg`, then set the second entry of `FOUNDER_PHOTOS` to `'assets/founder-2'`.
