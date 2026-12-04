# Gateway Landing Service Status Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Show each internal service's live UP/DOWN/NOT_RUNNING state on the gateway landing page from a single, USER-level fetch per page load.

**Architecture:** Extract the gateway admin page's route → Consul-instance logic into a shared `GatewayRouteService`, expose it through a lean `GET /api/gateway/service-status` endpoint, and thread the resulting status map from a one-shot `useServiceStatus` hook through `WidgetBoard` → `AppCardGrid` → `AppCard` to render DOWN and NOT RUNNING states.

**Tech Stack:** Spring WebFlux, Spring Cloud Gateway, Spring Cloud Consul, JUnit 5 + Mockito + AssertJ, React 18, TypeScript, axios, Vitest + Testing Library, i18next, SCSS.

**Spec:** docs/superpowers/specs/2026-12-04-gateway-landing-service-status-design.md

## Global Constraints

- Reuse the gateway admin page's discovery mechanism (`RouteLocator` + Consul health checks); one shared status computation, no duplicated rule.
- Landing fetches status exactly once on mount. No polling, no refresh button, no react-query.
- UP cards keep their current markup and styling exactly.
- Only internal cards (those with a `serviceKey`) receive a status; external cards are untouched.
- On fetch error, render every card as today. Never derive NOT_RUNNING from a missing/null status map.
- Every UI string comes from an i18n key; the only locale file is `gateway/src/main/webapp/i18n/en/landing.json`.
- Gateway app only. No entity, JDL, or Liquibase changes; no behavior change to `GET /api/gateway/routes` or the admin page.
- `/api/gateway/routes` stays ADMIN-only; `/api/gateway/service-status` is USER and ADMIN.
- Status must be conveyed by a text pill, not colour alone.
- Use the per-app Gradle wrapper (`cd gateway; .\gradlew.bat ...`), never a system Gradle. Frontend tests use Vitest.

## Review Focus

1. A signed-in USER (not ADMIN) calls `GET /api/gateway/service-status`; expect 200 with the status list, never 403 — pinned by the `@Secured` reflection test in Task 1.
2. The status request rejects; expect every card exactly as before, with no modifier and no pill — pinned by the hook error test in Task 2.
3. An external card without `serviceKey` renders while statuses are present; expect no modifier and no pill — pinned by the external-card assertion in Task 4.
4. A routed service is registered with zero instances; expect `DOWN` (not `UP`, and not omitted, which would become NOT_RUNNING) — pinned by the zero-instance test in Task 1.
5. One Consul check is WARNING or CRITICAL among passing checks; expect `DOWN` — pinned by the mixed-health test in Task 1.

---

### Task 1: Backend shared route/status service, DTO, and endpoint

**Files:**
- Create: `gateway/src/main/java/com/okta/developer/gateway/service/GatewayRouteService.java`
- Create: `gateway/src/main/java/com/okta/developer/gateway/web/rest/vm/ServiceStatusVM.java`
- Modify: `gateway/src/main/java/com/okta/developer/gateway/web/rest/GatewayResource.java`
- Test: `gateway/src/test/java/com/okta/developer/gateway/service/GatewayRouteServiceTest.java`
- Test: `gateway/src/test/java/com/okta/developer/gateway/web/rest/GatewayResourceTest.java`

**Interfaces:**
- Consumes: `org.springframework.cloud.gateway.route.RouteLocator#getRoutes()`, `org.springframework.cloud.client.discovery.DiscoveryClient#getInstances(String)`, `com.okta.developer.gateway.web.rest.vm.RouteVM`, and the existing `RouteVM` getters/setters.
- Produces:
  - `GatewayRouteService(RouteLocator routeLocator, DiscoveryClient discoveryClient, @Value("${spring.application.name}") String appName)`
  - `Mono<List<RouteVM>> activeRoutes()`
  - `Mono<List<ServiceStatusVM>> serviceStatuses()`
  - `ServiceStatusVM` with `String getServiceId()`, `void setServiceId(String)`, `Status getStatus()`, `void setStatus(Status)`, and nested `public enum Status { UP, DOWN }`.
  - `GatewayResource(GatewayRouteService gatewayRouteService)`, `Mono<ResponseEntity<List<RouteVM>>> activeRoutes()`, `Mono<ResponseEntity<List<ServiceStatusVM>>> serviceStatuses()`.

- [ ] **Step 1: Write the failing shared-service test**

Create `GatewayRouteServiceTest` in package `com.okta.developer.gateway.service`. Copy the existing `route(String id, String predicateString)` helper and its imports verbatim from `GatewayResourceTest`, and move the four existing route tests there (they now call the service methods); construct the subject as `new GatewayRouteService(routeLocator, discoveryClient, "gateway")` with Mockito fields `routeLocator` and `discoveryClient`. The two `activeRoutes*` tests below are the moved-style examples; keep the original four assertions (happy path, own-app exclusion, unparseable predicate, discovery failure) even if you rename them — do not duplicate coverage. The new status tests assume `service` is that field and import `ServiceStatusVM`, `ConsulServiceInstance`, `HealthService`, and `Check`.

```java
private ConsulServiceInstance instanceWith(Check.CheckStatus... statuses) {
    ConsulServiceInstance instance = mock(ConsulServiceInstance.class);
    HealthService healthService = mock(HealthService.class);
    List<Check> checks = Arrays.stream(statuses)
        .map(status -> {
            Check check = mock(Check.class);
            when(check.getStatus()).thenReturn(status);
            return check;
        })
        .toList();
    when(instance.getHealthService()).thenReturn(healthService);
    when(healthService.getChecks()).thenReturn(checks);
    return instance;
}

@Test
void activeRoutesReturnsPathServiceIdAndInstances() {
    when(routeLocator.getRoutes()).thenReturn(Flux.just(route("route_blog", "/blog/**")));
    when(discoveryClient.getInstances("blog")).thenReturn(List.of(mock(ServiceInstance.class)));

    List<RouteVM> routes = service.activeRoutes().block();

    assertThat(routes).hasSize(1);
    assertThat(routes.get(0).getPath()).isEqualTo("/blog/**");
    assertThat(routes.get(0).getServiceId()).isEqualTo("blog");
    assertThat(routes.get(0).getServiceInstances()).hasSize(1);
}

@Test
void activeRoutesSkipsOwnApplicationAndUnparseableRoutes() {
    when(routeLocator.getRoutes()).thenReturn(Flux.just(
        route("route_gateway", "/gateway/**"),
        route("route_broken", "no-bracketed-path")));

    assertThat(service.activeRoutes().block()).isEmpty();
}

@Test
void serviceStatusesMarksServiceUpWhenAllChecksPass() {
    when(routeLocator.getRoutes()).thenReturn(Flux.just(route("route_blog", "/blog/**")));
    when(discoveryClient.getInstances("blog")).thenReturn(
        List.of(instanceWith(Check.CheckStatus.PASSING, Check.CheckStatus.PASSING)));

    List<ServiceStatusVM> statuses = service.serviceStatuses().block();

    assertThat(statuses).hasSize(1);
    assertThat(statuses.get(0).getServiceId()).isEqualTo("blog");
    assertThat(statuses.get(0).getStatus()).isEqualTo(ServiceStatusVM.Status.UP);
}

@Test
void serviceStatusesMarksServiceDownWhenAnyCheckIsNotPassing() {
    when(routeLocator.getRoutes()).thenReturn(Flux.just(
        route("route_blog", "/blog/**"),
        route("route_store", "/store/**")));
    when(discoveryClient.getInstances("blog")).thenReturn(
        List.of(instanceWith(Check.CheckStatus.PASSING, Check.CheckStatus.CRITICAL)));
    when(discoveryClient.getInstances("store")).thenReturn(
        List.of(instanceWith(Check.CheckStatus.WARNING)));

    List<ServiceStatusVM> statuses = service.serviceStatuses().block();

    assertThat(statuses).hasSize(2);
    assertThat(statuses.get(0).getStatus()).isEqualTo(ServiceStatusVM.Status.DOWN);
    assertThat(statuses.get(1).getStatus()).isEqualTo(ServiceStatusVM.Status.DOWN);
}

@Test
void serviceStatusesMarksServiceDownWhenThereAreZeroInstances() {
    when(routeLocator.getRoutes()).thenReturn(Flux.just(route("route_blog", "/blog/**")));
    when(discoveryClient.getInstances("blog")).thenReturn(List.of());

    List<ServiceStatusVM> statuses = service.serviceStatuses().block();

    assertThat(statuses).hasSize(1);
    assertThat(statuses.get(0).getStatus()).isEqualTo(ServiceStatusVM.Status.DOWN);
}

@Test
void serviceStatusesMarksServiceDownWhenHealthServiceIsMissingOrChecksAreEmpty() {
    when(routeLocator.getRoutes()).thenReturn(Flux.just(
        route("route_blog", "/blog/**"),
        route("route_store", "/store/**")));
    when(discoveryClient.getInstances("blog")).thenReturn(List.of(mock(ConsulServiceInstance.class)));
    ConsulServiceInstance emptyChecks = mock(ConsulServiceInstance.class);
    HealthService healthService = mock(HealthService.class);
    when(emptyChecks.getHealthService()).thenReturn(healthService);
    when(healthService.getChecks()).thenReturn(List.of());
    when(discoveryClient.getInstances("store")).thenReturn(List.of(emptyChecks));

    List<ServiceStatusVM> statuses = service.serviceStatuses().block();

    assertThat(statuses).extracting(ServiceStatusVM::getStatus)
        .containsExactly(ServiceStatusVM.Status.DOWN, ServiceStatusVM.Status.DOWN);
}
```

Mock type note: the first `mock(ConsulServiceInstance.class)` leaves `getHealthService()` returning `null`, covering the missing-health-service branch.

- [ ] **Step 2: Run the service test to verify it fails**

Run: `cd gateway; .\gradlew.bat test --tests "com.okta.developer.gateway.service.GatewayRouteServiceTest"`
Expected: compilation failure, `cannot find symbol: class GatewayRouteService` (and `ServiceStatusVM`).

- [ ] **Step 3: Write the failing resource test**

Rewrite `GatewayResourceTest` to mock the service. Keep only delegation and authority assertions; the route/status logic now lives in `GatewayRouteServiceTest`.

```java
class GatewayResourceTest {

    private final GatewayRouteService gatewayRouteService = mock(GatewayRouteService.class);
    private final GatewayResource resource = new GatewayResource(gatewayRouteService);

    @Test
    void routesDelegatesToActiveRoutes() {
        List<RouteVM> body = List.of(new RouteVM());
        when(gatewayRouteService.activeRoutes()).thenReturn(Mono.just(body));

        ResponseEntity<List<RouteVM>> response = resource.activeRoutes().block();

        assertThat(response.getBody()).isSameAs(body);
        verify(gatewayRouteService).activeRoutes();
    }

    @Test
    void serviceStatusDelegatesToServiceStatuses() {
        ServiceStatusVM vm = new ServiceStatusVM();
        vm.setServiceId("blog");
        vm.setStatus(ServiceStatusVM.Status.UP);
        List<ServiceStatusVM> body = List.of(vm);
        when(gatewayRouteService.serviceStatuses()).thenReturn(Mono.just(body));

        ResponseEntity<List<ServiceStatusVM>> response = resource.serviceStatuses().block();

        assertThat(response.getBody()).isSameAs(body);
        verify(gatewayRouteService).serviceStatuses();
    }

    @Test
    void routesRemainAdminOnly() throws Exception {
        Secured secured = GatewayResource.class.getMethod("activeRoutes").getAnnotation(Secured.class);

        assertThat(secured.value()).containsExactly(AuthoritiesConstants.ADMIN);
    }

    @Test
    void serviceStatusIsAvailableToUserAndAdmin() throws Exception {
        Secured secured = GatewayResource.class.getMethod("serviceStatuses").getAnnotation(Secured.class);

        assertThat(secured.value())
            .containsExactlyInAnyOrder(AuthoritiesConstants.USER, AuthoritiesConstants.ADMIN);
    }
}
```

- [ ] **Step 4: Run the resource test to verify it fails**

Run: `cd gateway; .\gradlew.bat test --tests "com.okta.developer.gateway.web.rest.GatewayResourceTest"`
Expected: compilation failure, `cannot find symbol: class ServiceStatusVM` and the new constructor.

- [ ] **Step 5: Create `ServiceStatusVM`**

Match the no-arg-constructor + getters/setters style of `RouteVM`:

```java
package com.okta.developer.gateway.web.rest.vm;

public class ServiceStatusVM {

    public enum Status {
        UP,
        DOWN,
    }

    private String serviceId;
    private Status status;

    public String getServiceId() { return serviceId; }
    public void setServiceId(String serviceId) { this.serviceId = serviceId; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
}
```

- [ ] **Step 6: Create `GatewayRouteService`**

Package `com.okta.developer.gateway.service`, annotated `@Service`. Move the predicate parsing, `serviceId` derivation, `appName` skip, and `Schedulers.boundedElastic()` instance lookup out of `GatewayResource`. Both public methods must share one private resolver and one private health predicate:

```java
public Mono<List<RouteVM>> activeRoutes() {
    return routeLocator.getRoutes()
        .concatMap(this::toRouteVM)
        .collectList();
}

public Mono<List<ServiceStatusVM>> serviceStatuses() {
    return routeLocator.getRoutes()
        .concatMap(this::toServiceStatusVM)
        .collectList();
}

private record RouteResolution(String path, String serviceId, List<ServiceInstance> instances) {}

private Mono<RouteResolution> resolve(Route route) {
    String path;
    String serviceId;
    try {
        String predicate = route.getPredicate().toString();
        int start = predicate.indexOf('[');
        int end = predicate.indexOf(']');
        if (start < 0 || end <= start) {
            log.warn("Unable to parse the path from predicate '{}' of route '{}', skipping it", predicate, route.getId());
            return Mono.empty();
        }
        path = predicate.substring(start + 1, end);
        serviceId = route.getId().substring(route.getId().indexOf('_') + 1).toLowerCase(Locale.ROOT);
    } catch (RuntimeException e) {
        log.warn("Unable to parse route '{}', skipping it", route.getId(), e);
        return Mono.empty();
    }
    if (serviceId.equalsIgnoreCase(appName)) {
        return Mono.empty();
    }
    return Mono.fromCallable(() -> discoveryClient.getInstances(serviceId))
        .subscribeOn(Schedulers.boundedElastic())
        .onErrorResume(throwable -> {
            log.warn("Unable to retrieve the instances of service '{}'", serviceId, throwable);
            return Mono.just(Collections.<ServiceInstance>emptyList());
        })
        .defaultIfEmpty(Collections.emptyList())
        .map(instances -> new RouteResolution(path, serviceId, instances));
}
```

Keep the class's `Logger` and the original warn messages. `resolve` must reproduce the original per-route error handling (`onErrorResume` → empty instance list, `defaultIfEmpty`) so one failing service cannot fail the whole route/status list. Add `import java.util.Locale;` and `import java.util.Collections;`.

`toRouteVM(Route)` maps the resolution to `RouteVM` (`path`, `serviceId`, `serviceInstances`) exactly as today. `toServiceStatusVM(Route)` maps it to `ServiceStatusVM` and sets `Status.UP` when:

- the instance list is non-empty, and
- every instance is a `ConsulServiceInstance`, and
- `getHealthService()` is non-null, and
- `getChecks()` is non-null and non-empty, and
- every check's `getStatus()` is `Check.CheckStatus.PASSING`.

Otherwise `Status.DOWN`. A routed service with zero instances is therefore DOWN. Empty/duplicate routes emit nothing, as today.

- [ ] **Step 7: Make `GatewayResource` thin**

Constructor-inject only `GatewayRouteService`. Keep `@GetMapping("/routes")` + `@Secured(AuthoritiesConstants.ADMIN)`, delegate to `activeRoutes()`, and add:

```java
@GetMapping("/service-status")
@Secured({ AuthoritiesConstants.USER, AuthoritiesConstants.ADMIN })
public Mono<ResponseEntity<List<ServiceStatusVM>>> serviceStatuses() {
    return gatewayRouteService.serviceStatuses().map(ResponseEntity::ok);
}
```

`activeRoutes()` uses the same `Mono<ResponseEntity<List<RouteVM>>>` shape. Remove `RouteLocator`, `DiscoveryClient`, `appName`, `toRouteVM`, and the now-unused imports.

- [ ] **Step 8: Run the targeted backend tests**

Run: `cd gateway; .\gradlew.bat test --tests "com.okta.developer.gateway.service.GatewayRouteServiceTest" --tests "com.okta.developer.gateway.web.rest.GatewayResourceTest"`
Expected: `BUILD SUCCESSFUL`; both test classes green.

- [ ] **Step 9: Run the gateway backend unit suite**

Run from the repo root: `npm run backend:unit:test --workspace gateway`
Expected: `BUILD SUCCESSFUL`, no failing tests.

- [ ] **Step 10: Commit**

```bash
git add gateway/src/main/java/com/okta/developer/gateway/service/GatewayRouteService.java gateway/src/main/java/com/okta/developer/gateway/web/rest/vm/ServiceStatusVM.java gateway/src/main/java/com/okta/developer/gateway/web/rest/GatewayResource.java gateway/src/test/java/com/okta/developer/gateway/service/GatewayRouteServiceTest.java gateway/src/test/java/com/okta/developer/gateway/web/rest/GatewayResourceTest.java
git commit -m "feat(gateway): share route status and add service-status endpoint"
```

---

### Task 2: Frontend status hook and pure lookup helper

**Files:**
- Create: `gateway/src/main/webapp/app/modules/landing/use-service-status.ts`
- Test: `gateway/src/main/webapp/app/modules/landing/use-service-status.spec.tsx`

**Interfaces:**
- Consumes: `axios`, `IAppCard` (existing type with optional `serviceKey`).
- Produces:
  - `export type ServiceAvailability = 'UP' | 'DOWN' | 'NOT_RUNNING';`
  - `export type ServiceStatusMap = Record<string, 'UP' | 'DOWN'>;`
  - `export function useServiceStatus(): ServiceStatusMap | null`
  - `export function serviceStatusFor(card: IAppCard, statuses: ServiceStatusMap | null): ServiceAvailability | undefined`

- [ ] **Step 1: Write the failing hook/helper test**

Mirror the axios mocking style from `landing.spec.tsx` (`vi.hoisted` + `vi.mock('axios', ...)`) and use `renderHook`/`waitFor` from `@testing-library/react`.

```tsx
const getMock = vi.hoisted(() => vi.fn());
vi.mock('axios', () => ({ default: { get: getMock } }));

describe('useServiceStatus', () => {
  beforeEach(() => getMock.mockReset());

  it('fetches api/gateway/service-status exactly once and lowercases ids', async () => {
    getMock.mockResolvedValue({
      data: [
        { serviceId: 'BLOG', status: 'UP' },
        { serviceId: 'Store', status: 'DOWN' },
      ],
    });

    const { result, rerender } = renderHook(() => useServiceStatus());

    await waitFor(() => expect(result.current).toEqual({ blog: 'UP', store: 'DOWN' }));
    rerender();
    expect(getMock).toHaveBeenCalledTimes(1);
    expect(getMock).toHaveBeenCalledWith('api/gateway/service-status');
  });

  it('returns null while loading and null after a rejected request', async () => {
    getMock.mockRejectedValue(new Error('offline'));

    const { result } = renderHook(() => useServiceStatus());

    expect(result.current).toBeNull();
    await waitFor(() => expect(getMock).toHaveBeenCalledTimes(1));
    expect(result.current).toBeNull();
  });
});

describe('serviceStatusFor', () => {
  const card = (serviceKey?: string) => ({ serviceKey }) as IAppCard;

  it('returns undefined for a card without serviceKey', () => {
    expect(serviceStatusFor(card(undefined), { blog: 'UP' })).toBeUndefined();
  });

  it('returns undefined when the status map is null', () => {
    expect(serviceStatusFor(card('blog'), null)).toBeUndefined();
  });

  it('returns NOT_RUNNING when the key is absent from the map', () => {
    expect(serviceStatusFor(card('store'), { blog: 'UP' })).toBe('NOT_RUNNING');
  });

  it('looks up the key case-insensitively', () => {
    expect(serviceStatusFor(card('Blog'), { blog: 'DOWN' })).toBe('DOWN');
  });
});
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `npm run webapp:test --workspace gateway -- use-service-status`
Expected: FAIL, unresolved import `./use-service-status`.

- [ ] **Step 3: Create `use-service-status.ts`**

Imports: `useEffect`/`useState` from `react`, `axios` from `axios`, and `IAppCard` from the same model module `app-card.tsx` imports it from.

```ts
export type ServiceAvailability = 'UP' | 'DOWN' | 'NOT_RUNNING';
export type ServiceStatusMap = Record<string, 'UP' | 'DOWN'>;

interface ServiceStatusDto {
  serviceId: string;
  status: 'UP' | 'DOWN';
}

export function useServiceStatus(): ServiceStatusMap | null {
  const [statuses, setStatuses] = useState<ServiceStatusMap | null>(null);

  useEffect(() => {
    let cancelled = false;
    axios
      .get<ServiceStatusDto[]>('api/gateway/service-status')
      .then(response => {
        if (cancelled) return;
        setStatuses(
          Object.fromEntries(response.data.map(item => [item.serviceId.toLowerCase(), item.status] as const)),
        );
      })
      .catch(() => {
        if (!cancelled) setStatuses(null);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  return statuses;
}

export function serviceStatusFor(card: IAppCard, statuses: ServiceStatusMap | null): ServiceAvailability | undefined {
  if (!card.serviceKey || statuses === null) return undefined;
  return statuses[card.serviceKey.toLowerCase()] ?? 'NOT_RUNNING';
}
```

One `useEffect` with `[]`, no interval, no retry, no refresh trigger.

- [ ] **Step 4: Run the targeted test to verify it passes**

Run: `npm run webapp:test --workspace gateway -- use-service-status`
Expected: PASS, both `describe` blocks green.

- [ ] **Step 5: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing/use-service-status.ts gateway/src/main/webapp/app/modules/landing/use-service-status.spec.tsx
git commit -m "feat(gateway): add one-shot landing service-status hook"
```

---

### Task 3: Card states, prop threading, i18n, and SCSS

**Files:**
- Modify: `gateway/src/main/webapp/app/modules/landing/app-card.tsx`
- Modify: `gateway/src/main/webapp/app/modules/landing/app-card-grid.tsx`
- Modify: `gateway/src/main/webapp/app/modules/landing/widget-mode.tsx`
- Modify: `gateway/src/main/webapp/i18n/en/landing.json`
- Modify: `gateway/src/main/webapp/app/modules/landing/app-card.scss`
- Test: `gateway/src/main/webapp/app/modules/landing/app-card.spec.tsx`

**Interfaces:**
- Consumes: `use-service-status.ts` exports from Task 2 — `ServiceAvailability`, `ServiceStatusMap`, `serviceStatusFor(card, statuses)`.
- Produces:
  - `AppCardProps` gains `serviceStatus?: ServiceAvailability`.
  - `AppCardGridProps` gains `serviceStatuses?: ServiceStatusMap | null`.
  - `WidgetBoardProps` gains `serviceStatuses?: ServiceStatusMap | null`.

- [ ] **Step 1: Write the failing `AppCard` state tests**

Reuse the existing `card` fixture in `app-card.spec.tsx` (add `serviceKey: 'blog'` only where the fixture needs it). Query the pill via `container.querySelector('[data-cy="appCard-status"]')` and the anchors via `container.querySelectorAll('a')`.

```tsx
it('keeps the card unchanged for UP', () => {
  const { container } = render(<AppCard card={card} serviceStatus="UP" />);

  expect(container.querySelector('article')).not.toHaveClass('app-card--down');
  expect(container.querySelector('article')).not.toHaveClass('app-card--not-running');
  expect(container.querySelector('[data-cy="appCard-status"]')).toBeNull();
});

it('adds the down modifier and pill while keeping links enabled', () => {
  const { container } = render(<AppCard card={card} serviceStatus="DOWN" />);

  expect(container.querySelector('article')).toHaveClass('app-card--down');
  expect(container.querySelector('[data-cy="appCard-status"]')).toHaveClass('app-card-status--down');
  expect(container.querySelector('[data-cy="appCard-status"]')).toHaveTextContent('Down');
  container.querySelectorAll('a').forEach(link => expect(link).toHaveAttribute('href'));
});

it('disables the card links and shows the not-running pill', () => {
  const { container } = render(<AppCard card={card} serviceStatus="NOT_RUNNING" />);

  expect(container.querySelector('article')).toHaveClass('app-card--not-running');
  expect(container.querySelector('[data-cy="appCard-status"]')).toHaveClass('app-card-status--not-running');
  expect(container.querySelector('[data-cy="appCard-status"]')).toHaveTextContent('Not running');
  container.querySelectorAll('a').forEach(link => {
    expect(link).not.toHaveAttribute('href');
    expect(link).toHaveAttribute('aria-disabled', 'true');
  });
});

it('renders no status when serviceStatus is undefined', () => {
  const { container } = render(<AppCard card={card} />);

  expect(container.querySelector('article')).not.toHaveClass('app-card--down');
  expect(container.querySelector('article')).not.toHaveClass('app-card--not-running');
  expect(container.querySelector('[data-cy="appCard-status"]')).toBeNull();
});
```

- [ ] **Step 2: Run the card tests to verify they fail**

Run: `npm run webapp:test --workspace gateway -- app-card`
Expected: FAIL; `serviceStatus` is not a known prop and no modifier/pill is rendered.

- [ ] **Step 3: Add the i18n keys**

In `gateway/src/main/webapp/i18n/en/landing.json`, merge under the existing `landing.card` object:

```json
"status": {
  "down": "Down",
  "notRunning": "Not running"
}
```

- [ ] **Step 4: Extend `AppCard`**

Add `serviceStatus?: ServiceAvailability` to `AppCardProps`. Append to the existing `articleClass` computation:

```ts
const statusClass =
  serviceStatus === 'DOWN' ? 'app-card--down' : serviceStatus === 'NOT_RUNNING' ? 'app-card--not-running' : '';
const articleClass = [/* existing classes */, statusClass].filter(Boolean).join(' ');
```

Render the pill inside the existing `.app-card-title-band`, immediately before the `<h3 className="app-card-title">`, using the file's existing translation approach (`Translate` from `react-jhipster` is the house pattern):

```tsx
{(serviceStatus === 'DOWN' || serviceStatus === 'NOT_RUNNING') && (
  <span
    className={`app-card-status app-card-status--${serviceStatus === 'DOWN' ? 'down' : 'not-running'}`}
    data-cy="appCard-status"
  >
    <Translate contentKey={serviceStatus === 'DOWN' ? 'landing.card.status.down' : 'landing.card.status.notRunning'}>
      {serviceStatus === 'DOWN' ? 'Down' : 'Not running'}
    </Translate>
  </span>
)}
```

Compute the anchor props once and spread them into both existing links, keeping each link's class name, `data-cy`, and child markup unchanged:

```tsx
const linkProps =
  serviceStatus === 'NOT_RUNNING'
    ? { 'aria-disabled': 'true' as const }
    : { href, target: '_blank', rel };
```

For UP, DOWN, and undefined, `href`, `target`, and `rel` stay exactly as today. Only NOT_RUNNING drops `href`.

- [ ] **Step 5: Thread the map through the grid and board**

- `app-card-grid.tsx`: add `serviceStatuses?: ServiceStatusMap | null` to `AppCardGridProps`; forward it through `CardSlot` to `AppCardGridItem` (add the same optional prop to both private components). Inside `AppCardGridItem`, compute `const serviceStatus = serviceStatusFor(card, serviceStatuses ?? null);` and pass `serviceStatus={serviceStatus}` to `<AppCard ... />`.
- `widget-mode.tsx`: add `serviceStatuses?: ServiceStatusMap | null` to `WidgetBoardProps`, accept it in the component signature, and pass `serviceStatuses={serviceStatuses}` to `<AppCardGrid ... />`.

- [ ] **Step 6: Add the SCSS**

In `app-card.scss`, append:

```scss
.app-card--down {
  border-color: #dc3545;
  border-style: solid;
}

.app-card--not-running {
  opacity: 0.6;
  border-style: dashed;
  filter: grayscale(1);
}

.app-card-status {
  display: inline-flex;
  align-items: center;
  align-self: flex-start;
  margin-right: 0.5rem;
  padding: 0.125rem 0.5rem;
  border-radius: 999px;
  font-size: 0.75rem;
  font-weight: 600;
  line-height: 1.2;
}

.app-card-status--down {
  color: #b02a37;
  background: rgba(220, 53, 69, 0.12);
}

.app-card-status--not-running {
  color: #6c757d;
  background: rgba(108, 117, 125, 0.12);
}

.app-card--not-running .app-card-open,
.app-card--not-running .app-card-title-link {
  pointer-events: none;
  cursor: not-allowed;
}
```

- [ ] **Step 7: Run the targeted card tests**

Run: `npm run webapp:test --workspace gateway -- app-card`
Expected: PASS, all four state cases green.

- [ ] **Step 8: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing/app-card.tsx gateway/src/main/webapp/app/modules/landing/app-card-grid.tsx gateway/src/main/webapp/app/modules/landing/widget-mode.tsx gateway/src/main/webapp/i18n/en/landing.json gateway/src/main/webapp/app/modules/landing/app-card.scss gateway/src/main/webapp/app/modules/landing/app-card.spec.tsx
git commit -m "feat(gateway): render down and not-running app card states"
```

---

### Task 4: Landing integration and URL-aware axios mock

**Files:**
- Modify: `gateway/src/main/webapp/app/modules/landing/landing.tsx`
- Test: `gateway/src/main/webapp/app/modules/landing/landing.spec.tsx`

**Interfaces:**
- Consumes: `useServiceStatus()` from Task 2; `WidgetBoard`'s `serviceStatuses` prop from Task 3.
- Produces: no new exports. `landing.tsx` performs the page's only status fetch and forwards the map.

- [ ] **Step 1: Update the axios mock and add the failing integration test**

Replace the existing `beforeEach` implementation (`landing.spec.tsx` L135-145) with a URL-aware `getMock`. It must return Promises: `useServiceStatus` chains `.then`, while the old mock returned a plain object. The app-card branch keeps the existing array page shape and headers:

```tsx
getMock.mockImplementation((url: string) => {
  if (url === 'api/gateway/service-status') return Promise.resolve({ data: [] });
  if (url.startsWith('api/app-cards')) {
    const page = Number(new URL(url, 'http://localhost').searchParams.get('page') ?? '0');
    return Promise.resolve({
      data: pages[page] ?? [],
      headers:
        page === 0
          ? { link: '<http://localhost/api/app-cards?page=1&size=12>; rel="next"', 'x-total-count': '24' }
          : { 'x-total-count': '24' },
    });
  }
  return Promise.reject(new Error(`unexpected url: ${url}`));
});
```

Add one integration test that renders the landing page with three cards. Use the file's existing render setup and the existing card fixtures; add two internal fixtures and one external fixture without `serviceKey`:

```tsx
it('applies DOWN, NOT_RUNNING, and no status to the matching cards', async () => {
  getMock.mockImplementation((url: string) => {
    if (url === 'api/gateway/service-status') {
      return Promise.resolve({ data: [{ serviceId: 'blog', status: 'DOWN' }] });
    }
    if (url.startsWith('api/app-cards')) {
      return Promise.resolve({
        data: [
          { /* existing card fields */ title: 'Blog', serviceKey: 'blog' },
          { /* existing card fields */ title: 'Store', serviceKey: 'store' },
          { /* existing card fields */ title: 'External' },
        ],
        headers: { 'x-total-count': '3' },
      });
    }
    return Promise.reject(new Error(`unexpected url: ${url}`));
  });

  // Render with the file's existing landing render setup/providers.

  const blog = (await screen.findByText('Blog')).closest('article')!;
  const store = (await screen.findByText('Store')).closest('article')!;
  const external = (await screen.findByText('External')).closest('article')!;

  expect(blog).toHaveClass('app-card--down');
  expect(store).toHaveClass('app-card--not-running');
  expect(external).not.toHaveClass('app-card--down');
  expect(external).not.toHaveClass('app-card--not-running');
  expect(external.querySelector('[data-cy="appCard-status"]')).toBeNull();
});
```

The app-card response shape must match what the existing fixtures/landing data flow already consume; reuse the file's existing page object rather than inventing a new shape.

- [ ] **Step 2: Run the landing tests to verify the new test fails**

Run: `npm run webapp:test --workspace gateway -- landing`
Expected: FAIL, `app-card--down`/`app-card--not-running` absent because `landing.tsx` never calls the hook.

- [ ] **Step 3: Wire the hook into `landing.tsx`**

Add `const serviceStatuses = useServiceStatus();` in the component body and pass `serviceStatuses={serviceStatuses}` to the existing `<WidgetBoard ... />`. Do not add any interval, retry, or refresh logic.

- [ ] **Step 4: Run the landing tests to verify they pass**

Run: `npm run webapp:test --workspace gateway -- landing`
Expected: PASS, including the new integration test and the pre-existing landing tests.

- [ ] **Step 5: Run the full gateway webapp suite**

Run: `npm run webapp:test --workspace gateway`
Expected: PASS, no regressions in other gateway frontend specs.

- [ ] **Step 6: Commit**

```bash
git add gateway/src/main/webapp/app/modules/landing/landing.tsx gateway/src/main/webapp/app/modules/landing/landing.spec.tsx docs/superpowers/specs/2026-12-04-gateway-landing-service-status-design.md docs/superpowers/plans/2026-12-04-gateway-landing-service-status.md
git commit -m "feat(gateway): show live service status on the landing page"
```
