package com.okta.developer.mfg.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;

import com.okta.developer.mfg.IntegrationTest;
import com.okta.developer.mfg.config.SecurityConfiguration;
import com.okta.developer.mfg.security.AuthoritiesConstants;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

/**
 * Derived access-control matrix for the generated entity endpoints.
 *
 * <p>The matrix is not a frozen list: it scans {@code com.okta.developer.mfg.web.rest} for every
 * {@code *Resource} controller that is not in the explicit custom set, reads the class-level
 * {@code @RequestMapping} and every method-level mapping annotation, and probes each resulting path
 * (path variables replaced with {@code 1}). The security chain must reject the probe before the
 * controller runs, so no database fixture is needed.
 */
@IntegrationTest
@AutoConfigureWebTestClient(timeout = IntegrationTest.DEFAULT_ENTITY_TIMEOUT)
class ApiAccessControlMatrixIT {

    private static final String REST_PACKAGE = "com.okta.developer.mfg.web.rest";

    /** Controllers that are hand-written product endpoints, not generated entity resources. */
    private static final Set<String> CUSTOM_RESOURCES = Set.of(
        "OfferNearbyResource",
        "AdminOfferImportResource",
        "AdminSaleSeasonImportResource",
        "OfferDetailResource",
        "CardProductCatalogueResource",
        "SaleSeasonPublicResource",
        "IdentityResource",
        "MeCardResource",
        "MeUsageResource",
        "MePreferenceResource",
        "MeEnvelopeResource",
        "MeCommitmentResource",
        "MeCommitmentItemResource",
        "MeLedgerResource",
        "SocialProofResource",
        "OfferTimingResource",
        "MeOccasionResource",
        "MeCalendarResource",
        "TaxonomyResource",
        "OfferInsightsResource"
    );

    /** Custom POST endpoints explicitly permitted without authentication. */
    private static final Set<String> ALLOWED_ANONYMOUS_POST_PATHS = Set.of("/api/identity/anonymous");

    /**
     * Custom endpoints whose controller validates the request body before resolving the caller's identity, so a
     * bodyless anonymous probe is a 400 rather than 401. They are asserted explicitly with a valid body instead.
     */
    private static final Set<String> CONTROLLER_VALIDATED_PATHS = Set.of("/api/me/usage");

    /** Signed-in-or-anonymous `/api/me/**` endpoints whose controllers enforce identity themselves. */
    private static final List<String> ME_PROFILE_PATHS = List.of(
        "/api/me/cards",
        "/api/me/preferences",
        "/api/me/envelopes",
        "/api/me/commitments"
    );

    private static final String ADMIN_IMPORT_URI = "/api/admin/offers/import";

    private static final List<HttpMethod> NON_GET_VERBS = List.of(HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE);

    private static final List<String> ADMIN_ONLY_GET_PATHS = List.of(
        "/api/commitments",
        "/api/commitments/1",
        "/api/commitment-items/1",
        "/api/savings-events",
        "/api/savings-events/1",
        "/api/budget-envelopes/1",
        "/api/user-cards",
        "/api/merchants",
        "/api/branches",
        "/api/eligibility-rules",
        "/api/offer-windows"
    );

    @Autowired
    WebTestClient webTestClient;

    @Test
    void public_allowlist_is_exact_and_custom_endpoints_walked() {
        assertThat(SecurityConfiguration.PUBLIC_GET_PATTERNS)
            .as("the public GET allowlist must be exactly the enumerated paths")
            .containsExactly(
                "/api/offers/nearby",
                "/api/offers/insights",
                "/api/public/offers/{id}",
                "/api/public/offers/{id}/out",
                "/api/public/offers/{id}/social-proof",
                "/api/public/offers/{id}/timing",
                "/api/public/offers/taxonomy",
                "/api/public/card-products",
                "/api/public/card-products/{id}",
                "/api/public/sale-seasons",
                "/api/public/sale-seasons/{id}"
            );

        List<String> concretePublicPaths = Arrays.stream(SecurityConfiguration.PUBLIC_GET_PATTERNS)
            .map(ApiAccessControlMatrixIT::concretePath)
            .toList();

        for (String path : concretePublicPaths) {
            webTestClient
                .get()
                .uri(path)
                .exchange()
                .expectStatus()
                .value(status ->
                    assertThat(status)
                        .as("anonymous GET %s must be permitted (any non-401/403 outcome is fine)", path)
                        .isNotIn(HttpStatus.UNAUTHORIZED.value(), HttpStatus.FORBIDDEN.value())
                );
        }

        for (String path : concretePublicPaths) {
            for (HttpMethod verb : NON_GET_VERBS) {
                webTestClient
                    .method(verb)
                    .uri(path)
                    .exchange()
                    .expectStatus()
                    .value(status ->
                        assertThat(status).as("anonymous %s %s must be 401", verb, path).isEqualTo(HttpStatus.UNAUTHORIZED.value())
                    );
            }
        }

        webTestClient
            .post()
            .uri("/api/identity/anonymous")
            .exchange()
            .expectStatus()
            .value(status ->
                assertThat(status)
                    .as("anonymous POST /api/identity/anonymous must not be rejected")
                    .isNotIn(HttpStatus.UNAUTHORIZED.value(), HttpStatus.FORBIDDEN.value())
            );
        webTestClient
            .post()
            .uri("/api/identity/merge")
            .exchange()
            .expectStatus()
            .value(status ->
                assertThat(status).as("anonymous POST /api/identity/merge must be 401").isEqualTo(HttpStatus.UNAUTHORIZED.value())
            );

        for (String path : ME_PROFILE_PATHS) {
            webTestClient
                .get()
                .uri(path)
                .exchange()
                .expectStatus()
                .value(status ->
                    assertThat(status)
                        .as("anonymous GET %s without identity must be 401 from the controller", path)
                        .isEqualTo(HttpStatus.UNAUTHORIZED.value())
                );
            webTestClient
                .post()
                .uri(path)
                .exchange()
                .expectStatus()
                .value(status ->
                    assertThat(status)
                        .as("anonymous POST %s without identity must be 401 from the controller", path)
                        .isEqualTo(HttpStatus.UNAUTHORIZED.value())
                );
        }

        webTestClient
            .get()
            .uri("/api/me/ledger")
            .exchange()
            .expectStatus()
            .value(status ->
                assertThat(status)
                    .as("anonymous GET /api/me/ledger without identity must be 401 from the controller")
                    .isEqualTo(HttpStatus.UNAUTHORIZED.value())
            );
        webTestClient
            .post()
            .uri("/api/me/commitment-items/1/confirm")
            .exchange()
            .expectStatus()
            .value(status ->
                assertThat(status)
                    .as("anonymous POST /api/me/commitment-items/1/confirm without identity must be 401 from the controller")
                    .isEqualTo(HttpStatus.UNAUTHORIZED.value())
            );
        webTestClient
            .post()
            .uri("/api/me/usage")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue("{\"feature\":\"map_session\"}")
            .exchange()
            .expectStatus()
            .value(status ->
                assertThat(status)
                    .as("anonymous POST /api/me/usage with a valid body without identity must be 401 from the controller")
                    .isEqualTo(HttpStatus.UNAUTHORIZED.value())
            );

        for (String path : ADMIN_ONLY_GET_PATHS) {
            webTestClient
                .get()
                .uri(path)
                .exchange()
                .expectStatus()
                .value(status -> assertThat(status).as("anonymous GET %s must stay 401", path).isEqualTo(HttpStatus.UNAUTHORIZED.value()));
        }

        WebTestClient userClient = webTestClient.mutateWith(
            mockJwt()
                .jwt(jwt -> jwt.subject("matrix-user"))
                .authorities(new SimpleGrantedAuthority(AuthoritiesConstants.USER))
        );
        userClient
            .get()
            .uri("/api/public/offers/1")
            .exchange()
            .expectStatus()
            .value(status ->
                assertThat(status)
                    .as("ROLE_USER GET /api/public/offers/1 must not be rejected")
                    .isNotIn(HttpStatus.UNAUTHORIZED.value(), HttpStatus.FORBIDDEN.value())
            );
        userClient
            .get()
            .uri("/api/savings-events")
            .exchange()
            .expectStatus()
            .value(status ->
                assertThat(status).as("ROLE_USER GET /api/savings-events must stay 403").isEqualTo(HttpStatus.FORBIDDEN.value())
            );
        for (String path : ME_PROFILE_PATHS) {
            userClient
                .get()
                .uri(path)
                .exchange()
                .expectStatus()
                .value(status ->
                    assertThat(status)
                        .as("ROLE_USER GET %s must be permitted (any non-401/403 outcome is fine)", path)
                        .isNotIn(HttpStatus.UNAUTHORIZED.value(), HttpStatus.FORBIDDEN.value())
                );
            userClient
                .post()
                .uri(path)
                .exchange()
                .expectStatus()
                .value(status ->
                    assertThat(status)
                        .as("ROLE_USER POST %s must reach the controller (any non-401/403 outcome is fine)", path)
                        .isNotIn(HttpStatus.UNAUTHORIZED.value(), HttpStatus.FORBIDDEN.value())
                );
        }

        userClient
            .get()
            .uri("/api/me/ledger")
            .exchange()
            .expectStatus()
            .value(status ->
                assertThat(status)
                    .as("ROLE_USER GET /api/me/ledger must be permitted (any non-401/403 outcome is fine)")
                    .isNotIn(HttpStatus.UNAUTHORIZED.value(), HttpStatus.FORBIDDEN.value())
            );
        userClient
            .post()
            .uri("/api/me/commitment-items/1/confirm")
            .exchange()
            .expectStatus()
            .value(status ->
                assertThat(status)
                    .as("ROLE_USER POST /api/me/commitment-items/1/confirm must reach the controller (any non-401/403 outcome is fine)")
                    .isNotIn(HttpStatus.UNAUTHORIZED.value(), HttpStatus.FORBIDDEN.value())
            );

        List<Probe> customProbes = customProbes(concretePublicPaths);
        assertThat(customProbes).as("non-public custom controller endpoints discovered by scanning").isNotEmpty();
        for (Probe probe : customProbes) {
            webTestClient
                .method(probe.method())
                .uri(probe.path())
                .exchange()
                .expectStatus()
                .value(status ->
                    assertThat(status)
                        .as("anonymous %s %s must be 401", probe.method(), probe.path())
                        .isEqualTo(HttpStatus.UNAUTHORIZED.value())
                );
        }
    }

    @Test
    void non_get_on_offer_nearby_is_not_public() {
        webTestClient
            .post()
            .uri("/api/offers/nearby")
            .exchange()
            .expectStatus()
            .value(status ->
                assertThat(status)
                    .as("anonymous POST /api/offers/nearby must fall through to the admin /api/offers/** pin")
                    .isEqualTo(HttpStatus.UNAUTHORIZED.value())
            );
    }

    @Test
    void is_public_get_matches_only_allowlisted_get_requests() {
        for (String pattern : SecurityConfiguration.PUBLIC_GET_PATTERNS) {
            String path = concretePath(pattern);
            assertThat(SecurityConfiguration.isPublicGet(MockServerWebExchange.from(MockServerHttpRequest.get(path).build())))
                .as("GET %s must be reported as a public GET", path)
                .isTrue();
            assertThat(SecurityConfiguration.isPublicGet(MockServerWebExchange.from(MockServerHttpRequest.post(path).build())))
                .as("POST %s must not be reported as a public GET", path)
                .isFalse();
        }

        assertThat(SecurityConfiguration.isPublicGet(MockServerWebExchange.from(MockServerHttpRequest.get("/api/commitments").build())))
            .as("GET /api/commitments is admin-only, not public")
            .isFalse();
        assertThat(
            SecurityConfiguration.isPublicGet(MockServerWebExchange.from(MockServerHttpRequest.get("/api/offers/nearby/extra").build()))
        )
            .as("a sub-path below a public GET endpoint is not public")
            .isFalse();
    }

    @Test
    void generated_entity_endpoints_require_admin_and_anonymous_gets_401() {
        List<Probe> probes = generatedProbes();
        assertThat(probes).as("generated entity endpoints discovered by scanning @RestController classes").isNotEmpty();

        for (Probe probe : probes) {
            webTestClient
                .method(probe.method())
                .uri(probe.path())
                .exchange()
                .expectStatus()
                .value(status ->
                    assertThat(status)
                        .as("anonymous %s %s must be 401", probe.method(), probe.path())
                        .isEqualTo(HttpStatus.UNAUTHORIZED.value())
                );
        }

        WebTestClient userClient = webTestClient.mutateWith(mockJwt().authorities(new SimpleGrantedAuthority(AuthoritiesConstants.USER)));
        for (Probe probe : probes) {
            userClient
                .method(probe.method())
                .uri(probe.path())
                .exchange()
                .expectStatus()
                .value(status ->
                    assertThat(status)
                        .as("ROLE_USER %s %s must be 403", probe.method(), probe.path())
                        .isEqualTo(HttpStatus.FORBIDDEN.value())
                );
        }
    }

    @Test
    void security_configuration_pins_every_generated_base_path() {
        Set<String> derived = derivedGeneratedBasePaths();
        assertThat(derived).as("generated entity base paths derived from @RestController classes").isNotEmpty();

        assertThat(SecurityConfiguration.GENERATED_ENTITY_PATTERNS)
            .as("every generated entity base path must be pinned to ROLE_ADMIN in SecurityConfiguration")
            .containsExactlyInAnyOrderElementsOf(derived);
    }

    @Test
    void admin_import_requires_admin() {
        webTestClient.post().uri(ADMIN_IMPORT_URI).exchange().expectStatus().isUnauthorized();

        WebTestClient userClient = webTestClient.mutateWith(mockJwt().authorities(new SimpleGrantedAuthority(AuthoritiesConstants.USER)));
        userClient.post().uri(ADMIN_IMPORT_URI).exchange().expectStatus().isForbidden();

        WebTestClient adminClient = webTestClient.mutateWith(mockJwt().authorities(new SimpleGrantedAuthority(AuthoritiesConstants.ADMIN)));
        adminClient
            .post()
            .uri(ADMIN_IMPORT_URI)
            .exchange()
            .expectStatus()
            .value(status ->
                assertThat(status)
                    .as("ROLE_ADMIN must reach the import controller (any non-401/403 outcome is fine)")
                    .isNotIn(HttpStatus.UNAUTHORIZED.value(), HttpStatus.FORBIDDEN.value())
            );
    }

    /** Derived set of {@code /api/<entity>/**} patterns, one per generated entity resource. */
    private static Set<String> derivedGeneratedBasePaths() {
        return generatedResources()
            .stream()
            .map(ApiAccessControlMatrixIT::classBasePath)
            .map(base -> base.replaceAll("/+$", "") + "/**")
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static List<Probe> generatedProbes() {
        List<Probe> probes = new ArrayList<>();
        for (Class<?> resource : generatedResources()) {
            probes.addAll(controllerProbes(resource));
        }
        return probes;
    }

    private static List<Probe> customProbes(List<String> concretePublicPaths) {
        List<Probe> probes = new ArrayList<>();
        for (Class<?> resource : customResources()) {
            for (Probe probe : controllerProbes(resource)) {
                boolean allowlistedGet = HttpMethod.GET.equals(probe.method()) && concretePublicPaths.contains(probe.path());
                boolean allowedAnonymousPost =
                    HttpMethod.POST.equals(probe.method()) && ALLOWED_ANONYMOUS_POST_PATHS.contains(probe.path());
                boolean controllerValidated = CONTROLLER_VALIDATED_PATHS.contains(probe.path());
                if (!allowlistedGet && !allowedAnonymousPost && !controllerValidated) {
                    probes.add(probe);
                }
            }
        }
        return probes;
    }

    private static List<Probe> controllerProbes(Class<?> resource) {
        List<Probe> probes = new ArrayList<>();
        String base = classBasePath(resource);
        for (Method method : resource.getDeclaredMethods()) {
            RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
            if (mapping == null) {
                continue;
            }
            Set<HttpMethod> verbs = verbs(mapping.method());
            for (String subPath : mappingPaths(mapping)) {
                String probePath = concretePath(joinPath(base, subPath));
                for (HttpMethod verb : verbs) {
                    probes.add(new Probe(verb, probePath));
                }
            }
        }
        return probes;
    }

    private static Set<HttpMethod> verbs(RequestMethod[] requestMethods) {
        Set<HttpMethod> verbs = Arrays.stream(requestMethods)
            .map(RequestMethod::name)
            .map(HttpMethod::valueOf)
            .collect(Collectors.toCollection(LinkedHashSet::new));
        if (verbs.isEmpty()) {
            verbs.add(HttpMethod.GET);
        }
        return verbs;
    }

    private static String concretePath(String pattern) {
        return pattern.replaceAll("\\{[^/}]+}", "1");
    }

    private static List<Class<?>> generatedResources() {
        return scannedResources()
            .stream()
            .filter(type -> !CUSTOM_RESOURCES.contains(type.getSimpleName()))
            .toList();
    }

    private static List<Class<?>> customResources() {
        return scannedResources()
            .stream()
            .filter(type -> CUSTOM_RESOURCES.contains(type.getSimpleName()))
            .toList();
    }

    private static List<Class<?>> scannedResources() {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        return scanner
            .findCandidateComponents(REST_PACKAGE)
            .stream()
            .map(BeanDefinition::getBeanClassName)
            .map(ApiAccessControlMatrixIT::loadClass)
            .filter(type -> type.getSimpleName().endsWith("Resource"))
            .sorted(Comparator.comparing(Class::getName))
            .toList();
    }

    private static String classBasePath(Class<?> resource) {
        RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(resource, RequestMapping.class);
        if (mapping == null) {
            return "";
        }
        String[] paths = mappingPaths(mapping);
        return paths[0];
    }

    private static String[] mappingPaths(RequestMapping mapping) {
        String[] paths = mapping.path();
        return paths.length == 0 ? new String[] { "" } : paths;
    }

    private static String joinPath(String base, String subPath) {
        if (base.isEmpty()) {
            return subPath.isEmpty() ? "/" : subPath;
        }
        String normalizedBase = base.replaceAll("/+$", "");
        if (subPath.isEmpty()) {
            return normalizedBase;
        }
        return normalizedBase + (subPath.startsWith("/") ? subPath : "/" + subPath);
    }

    private static Class<?> loadClass(String className) {
        try {
            return Class.forName(className);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("Cannot load scanned controller " + className, e);
        }
    }

    private record Probe(HttpMethod method, String path) {}
}
