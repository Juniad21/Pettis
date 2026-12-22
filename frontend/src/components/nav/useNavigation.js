'use client';

import { useMemo } from 'react';
import { usePathname, useSearchParams } from 'next/navigation';
import { useAuth } from '@/lib/AuthContext';
import { HOME, OWNER_MENU, menuFor } from '@/components/nav/menuConfig';

export const pathOf = (href) => href.split('?')[0];

const isInside = (pathname, path) => pathname === path || pathname.startsWith(`${path}/`);

/** How well a menu entry fits the address: 0 is no fit; a longer path or a matching filter fits better. */
function fit(entry, pathname, params) {
  const [path, filter] = entry.href.split('?');
  const covered = (entry.covers || []).filter((p) => isInside(pathname, p)).map((p) => p.length);
  const sameFilter = [...new URLSearchParams(filter)].every(([key, value]) => params.get(key) === value);
  const own = isInside(pathname, path) && sameFilter ? path.length + (filter ? 0.5 : 0) : 0;
  return Math.max(own, ...covered);
}

/** Where an address is in a menu: { feature, page, href }, or null. href is the tab that must be highlighted. */
export function locate(menu, pathname, params) {
  let best = null;
  let bestFit = 0;
  menu.forEach((feature) =>
    feature.pages.forEach((page) =>
      [page, ...(page.sub || [])].forEach((entry) => {
        const score = fit(entry, pathname, params);
        if (score <= bestFit) return;
        bestFit = score;
        best = { feature, page, href: entry.href };
      })
    )
  );
  return best;
}

// These have a page of their own to go back to; other things are edited straight from their list
const EDITED_FROM_DETAIL = /^(\/(?:adoption|lost-found|posts|sos)\/[^/]+)\/edit$/;

/** Where Back goes when there is no earlier page, for example after opening a shared link. */
export function parentOf(pathname, here) {
  const detail = pathname.match(EDITED_FROM_DETAIL)?.[1];
  if (detail) return detail;
  if (!here) return HOME;
  return [here.href, here.page.href, here.feature.pages[0].href].find((href) => pathOf(href) !== pathname) || HOME;
}

/** The menu of this account and the place of the current page in it. */
export default function useNavigation() {
  const { user } = useAuth();
  const pathname = usePathname();
  const params = useSearchParams();
  return useMemo(() => {
    const menu = menuFor(user);
    // A page outside this account's own menu (a vet reading a post) still gets the tabs of its feature
    const here = locate(menu, pathname, params) || locate(OWNER_MENU, pathname, params);
    return { menu, pathname, here, parent: parentOf(pathname, here) };
  }, [user, pathname, params]);
}
