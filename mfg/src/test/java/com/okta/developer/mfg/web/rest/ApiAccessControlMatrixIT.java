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
    private static final Set<String> CUSTOM_RESOURCES = Set.of("OfferNearbyResource", "AdminOfferImportResource");

    private static final String ADMIN_IMPORT_URI = "/api/admin/offers/import";

    @Autowired
    WebTestClient webTestClient;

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

        WebTestClient userClient = webTestClient.mutateWith(
            mockJwt().authorities(new SimpleGrantedAuthority(AuthoritiesConstants.USER))
        );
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

        WebTestClient userClient = webTestClient.mutateWith(
            mockJwt().authorities(new SimpleGrantedAuthority(AuthoritiesConstants.USER))
        );
        userClient.post().uri(ADMIN_IMPORT_URI).exchange().expectStatus().isForbidden();

        WebTestClient adminClient = webTestClient.mutateWith(
            mockJwt().authorities(new SimpleGrantedAuthority(AuthoritiesConstants.ADMIN))
        );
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
            String base = classBasePath(resource);
            for (Method method : resource.getDeclaredMethods()) {
                RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
                if (mapping == null) {
                    continue;
                }
                Set<HttpMethod> verbs = Arrays.stream(mapping.method())
                    .map(RequestMethod::name)
                    .map(HttpMethod::valueOf)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
                if (verbs.isEmpty()) {
                    verbs.add(HttpMethod.GET);
                }
                for (String subPath : mappingPaths(mapping)) {
                    String probePath = joinPath(base, subPath).replaceAll("\\{[^/}]+}", "1");
                    for (HttpMethod verb : verbs) {
                        probes.add(new Probe(verb, probePath));
                    }
                }
            }
        }
        return probes;
    }

    private static List<Class<?>> generatedResources() {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        return scanner
            .findCandidateComponents(REST_PACKAGE)
            .stream()
            .map(BeanDefinition::getBeanClassName)
            .map(ApiAccessControlMatrixIT::loadClass)
            .filter(type -> type.getSimpleName().endsWith("Resource"))
            .filter(type -> !CUSTOM_RESOURCES.contains(type.getSimpleName()))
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
