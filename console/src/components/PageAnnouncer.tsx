import { useEffect, useRef, useState, type RefObject } from 'react';
import { useLocation } from 'react-router';

const PRODUCT = 'ClassGuard';

/** The page's top heading: inside main when the console layout is shown, else the first h1 (sign-in pages). */
function topHeading(): HTMLHeadingElement | null {
  return document.querySelector<HTMLHeadingElement>('main h1') ?? document.querySelector<HTMLHeadingElement>('h1');
}

export function titleFor(heading: string | null | undefined): string {
  const text = heading?.replace(/\s+/g, ' ').trim();
  return text ? `${text} · ${PRODUCT}` : PRODUCT;
}

/**
 * Map 20.15 (WCAG 2.4.2 Page Titled): the browser tab, and the screen reader on every page change, name the page by its
 * top heading in the chosen language. Watching the document follows headings that appear after loading or change
 * with the data, without each page setting a title itself.
 */
export function PageTitle() {
  useEffect(() => {
    const update = () => {
      const next = titleFor(topHeading()?.textContent);
      if (document.title !== next) document.title = next;
    };
    update();
    const observer = new MutationObserver(update);
    observer.observe(document.body, { childList: true, subtree: true, characterData: true });
    return () => observer.disconnect();
  }, []);
  return null;
}

/**
 * Map 20.15 (WCAG 2.4.3 Focus Order): after a move to another page inside the console, focus goes to the new page's
 * top heading, so a screen reader reads where the user now is and the next Tab starts in the page, not in the menu.
 * Not on the first page shown (the screen reader reads it from the top), not when only the filters in the address
 * change, and not when the page already put focus inside itself.
 */
export function useFocusOnPageChange(main: RefObject<HTMLElement | null>) {
  const { pathname } = useLocation();
  const first = useRef(true);
  useEffect(() => {
    if (first.current) {
      first.current = false;
      return;
    }
    const area = main.current;
    if (!area) return;
    const place = () => {
      if (area.contains(document.activeElement) && document.activeElement !== area) return true;
      const heading = area.querySelector<HTMLHeadingElement>('h1');
      if (!heading) return false;
      if (!heading.hasAttribute('tabindex')) heading.setAttribute('tabindex', '-1');
      heading.focus({ preventScroll: true });
      return true;
    };
    if (place()) return;
    // The heading may come with the page's first answer: wait for it a short while, then use the main area.
    const observer = new MutationObserver(() => {
      if (place()) stop();
    });
    const timer = window.setTimeout(() => {
      stop();
      if (!area.contains(document.activeElement)) area.focus({ preventScroll: true });
    }, 3000);
    const stop = () => {
      observer.disconnect();
      window.clearTimeout(timer);
    };
    observer.observe(area, { childList: true, subtree: true });
    return stop;
  }, [pathname, main]);
}

/** Whether the screen is at least the width where the menu stays open beside the page (Tailwind lg). */
export function useWideScreen(query = '(min-width: 1024px)') {
  // Without matchMedia (old browsers, tests) the menu is treated as always shown, as before.
  const read = () => typeof window === 'undefined' || !window.matchMedia || window.matchMedia(query).matches;
  const [wide, setWide] = useState(read);
  useEffect(() => {
    const list = window.matchMedia?.(query);
    if (!list) return;
    const change = () => setWide(list.matches);
    change();
    list.addEventListener('change', change);
    return () => list.removeEventListener('change', change);
  }, [query]);
  return wide;
}
