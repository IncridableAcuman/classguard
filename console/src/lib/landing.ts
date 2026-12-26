/**
 * The public landing page. On the console's own server it is /welcome/ (classguard.landing.directory); a build for a
 * landing page on another address sets VITE_LANDING_URL, e.g. https://classguard.uz/.
 */
export const LANDING_URL: string = import.meta.env.VITE_LANDING_URL || '/welcome/';

/** A full page load: the landing page is not part of the console. Replaced so Back does not reopen the console. */
export function goToLanding(): void {
  window.location.replace(LANDING_URL);
}
