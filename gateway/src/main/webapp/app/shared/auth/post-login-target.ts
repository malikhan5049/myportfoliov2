/**
 * sessionStorage key holding the route to return to after authentication. sessionStorage keeps the
 * target scoped to the current tab, so signing out in one tab never redirects another one.
 */
export const POST_LOGIN_TARGET_KEY = 'postLoginTarget';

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
