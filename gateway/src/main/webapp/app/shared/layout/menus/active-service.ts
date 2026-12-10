export type MicroserviceName = 'blog' | 'store' | 'orders' | 'payments';
export type ActiveService = 'gateway' | MicroserviceName;

/**
 * Routes owned by the microfrontend remotes. They are mounted as top-level children of the gateway
 * shell (see `app/routes.tsx`), so the first path segment identifies the active service.
 */
// The Swagger UI page (`src/main/webapp/swagger-ui/index.html`) keeps a copy of this list as
// `SCOPED_SERVICES`; keep both in sync.
export const MICROSERVICE_ROUTES: readonly MicroserviceName[] = ['blog', 'store', 'orders', 'payments'];

/**
 * Resolve which application owns the current route. Only an exact first-segment match counts, so
 * `/paymentsx` and `/blogger` stay on the gateway. Anything not owned by a remote defaults to the gateway.
 */
export const getActiveService = (pathname: string): ActiveService => {
  const [firstSegment] = pathname.split('/').filter(segment => segment.length > 0);
  const activeService = MICROSERVICE_ROUTES.find(service => service === firstSegment);
  return activeService ?? 'gateway';
};

/** True only for the four remote-owned route prefixes, for values that can also be absent or user-supplied. */
export const isMicroserviceName = (value: string | null | undefined): value is MicroserviceName =>
  typeof value === 'string' && (MICROSERVICE_ROUTES as readonly string[]).includes(value);
