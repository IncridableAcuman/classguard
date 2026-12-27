/** A full page load of another site, such as a payment service (map 17.7); a function so tests can replace it. */
export function openExternal(url: string): void {
  window.location.assign(url);
}
