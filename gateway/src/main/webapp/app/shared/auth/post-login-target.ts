import { ActiveService, isMicroserviceName } from 'app/shared/layout/menus/active-service';

/**
 * sessionStorage key holding the route to return to after authentication. sessionStorage keeps the
 * target scoped to the current tab, so signing out in one tab never redirects another one.
 */
export const POST_LOGIN_TARGET_KEY = 'postLoginTarget';

/**
 * sessionStorage key holding the application scope the tab had when it signed out. The target URL
 * alone cannot carry it: `/orders/order` is gateway-scoped when reached from the aggregated Entities
 * menu and orders-scoped when reached from the orders landing page, and the full document reload
 * after login discards the in-memory latch. Storing the scope lets the landing page restore it.
 */
export const POST_LOGIN_SCOPE_KEY = 'postLoginScope';

/**
 * Resolve the post-login target for a location: the exact route the user left, deep path and query
 * string included (`/orders/order`, `/admin/docs?service=orders`). Returning the whole route is what
 * lets the shell boot at the destination and derive its service scope from the URL, instead of
 * inheriting the scope latched by the login landing page.
 */
export const resolvePostLoginTarget = ({ pathname, search = '' }: { pathname: string; search?: string }): string => `${pathname}${search}`;

/** Root-relative targets only: `//evil.example` and absolute URLs must never be navigated to. */
export const isSafePostLoginTarget = (target: string | null): boolean =>
  typeof target === 'string' && target.startsWith('/') && !target.startsWith('//');

const getSessionStorage = (): Storage | undefined => {
  try {
    return globalThis.sessionStorage;
  } catch {
    return undefined;
  }
};

/** Persist the target, tolerating browsers where sessionStorage is blocked or full. */
export const storePostLoginTarget = (target: string): void => {
  try {
    getSessionStorage()?.setItem(POST_LOGIN_TARGET_KEY, target);
  } catch {
    // A blocked storage area must never break the authentication flow.
  }
};

/** Read the stored target without clearing it. */
export const peekPostLoginTarget = (): string | null => {
  try {
    return getSessionStorage()?.getItem(POST_LOGIN_TARGET_KEY) ?? null;
  } catch {
    return null;
  }
};

/**
 * Read and clear the stored target. Unsafe values are cleared and reported as `null`, so a caller
 * can never navigate to them.
 */
export const consumePostLoginTarget = (): string | null => {
  const target = peekPostLoginTarget();
  try {
    getSessionStorage()?.removeItem(POST_LOGIN_TARGET_KEY);
  } catch {
    // A blocked storage area must never break the authentication flow.
  }
  return isSafePostLoginTarget(target) ? target : null;
};

/** Only the five real scopes are accepted, so a corrupted or hand-crafted value is ignored. */
export const isPostLoginScope = (value: string | null): value is ActiveService => value === 'gateway' || isMicroserviceName(value);

/**
 * Persist the scope the tab had at sign-out. The scope is derived from the in-memory gateway latch,
 * so it cannot be recovered from the target URL after the full document reload that follows login.
 */
export const storePostLoginScope = (scope: ActiveService): void => {
  try {
    getSessionStorage()?.setItem(POST_LOGIN_SCOPE_KEY, scope);
  } catch {
    // A blocked storage area must never break the authentication flow.
  }
};

/** Read the stored scope without clearing it. Invalid values are reported as `null`. */
export const peekPostLoginScope = (): ActiveService | null => {
  try {
    const scope = getSessionStorage()?.getItem(POST_LOGIN_SCOPE_KEY) ?? null;
    return isPostLoginScope(scope) ? scope : null;
  } catch {
    return null;
  }
};

/**
 * Read and clear the stored scope. Callers consume it on every load, restored or not, so it can
 * never leak into a later navigation or be inherited by a tab that copied the storage area.
 */
export const consumePostLoginScope = (): ActiveService | null => {
  const scope = peekPostLoginScope();
  try {
    getSessionStorage()?.removeItem(POST_LOGIN_SCOPE_KEY);
  } catch {
    // A blocked storage area must never break the authentication flow.
  }
  return scope;
};
