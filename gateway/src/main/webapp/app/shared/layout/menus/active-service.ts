export type MicroserviceName = 'blog' | 'store' | 'orders' | 'payments' | 'mfg';
export type ActiveService = 'gateway' | MicroserviceName;

/**
 * Routes owned by the microfrontend remotes. They are mounted as top-level children of the gateway
 * shell (see `app/routes.tsx`), so the first path segment identifies the active service.
 */
// The Swagger UI page (`src/main/webapp/swagger-ui/index.html`) keeps a copy of this list as
// `SCOPED_SERVICES`; keep both in sync.
export const MICROSERVICE_ROUTES: readonly MicroserviceName[] = ['blog', 'store', 'orders', 'payments', 'mfg'];

/**
 * Resolve which application owns the current route. An exact first-segment match wins, so `/paymentsx`
 * and `/blogger` stay on the gateway. The API docs page is a single gateway route that keeps the
 * owning remote in its query string (`/admin/docs?service=blog`), so the `service` search param is the
 * fallback. Anything else defaults to the gateway.
 */
export const getActiveService = (pathname: string, search?: string | null): ActiveService => {
  const [firstSegment] = pathname.split('/').filter(segment => segment.length > 0);
  const activeService = MICROSERVICE_ROUTES.find(service => service === firstSegment);
  return activeService ?? getServiceFromSearch(search) ?? 'gateway';
};

/**
 * Read the `service` query param from a router search string (`?service=blog`) and accept it only when
 * it names one of the remote-owned routes. Malformed, empty and unknown values resolve to `undefined`.
 */
export const getServiceFromSearch = (search?: string | null): MicroserviceName | undefined => {
  const match = /[?&]service=([^&]*)/.exec(search ?? '');
  if (!match) {
    return undefined;
  }
  let service: string;
  try {
    service = decodeURIComponent(match[1]);
  } catch {
    return undefined;
  }
  return isMicroserviceName(service) ? service : undefined;
};

/** True only for the four remote-owned route prefixes, for values that can also be absent or user-supplied. */
export const isMicroserviceName = (value: string | null | undefined): value is MicroserviceName =>
  typeof value === 'string' && (MICROSERVICE_ROUTES as readonly string[]).includes(value);
