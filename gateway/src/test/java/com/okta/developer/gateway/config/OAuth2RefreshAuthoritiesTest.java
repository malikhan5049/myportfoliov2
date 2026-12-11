package com.okta.developer.gateway.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.authority.mapping.GrantedAuthoritiesMapper;
import org.springframework.security.oauth2.client.AuthorizationCodeReactiveOAuth2AuthorizedClientProvider;
import org.springframework.security.oauth2.client.ReactiveOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.RefreshOidcUserReactiveOAuth2AuthorizationSuccessHandler;
import org.springframework.security.oauth2.client.RefreshTokenReactiveOAuth2AuthorizedClientProvider;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.registration.ReactiveClientRegistrationRepository;
import org.springframework.security.oauth2.client.userinfo.ReactiveOAuth2UserService;
import org.springframework.security.oauth2.client.web.server.ServerOAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import reactor.core.publisher.Mono;
import tech.jhipster.config.JHipsterProperties;

/**
 * Unit test for the application {@code ReactiveOAuth2AuthorizedClientManager} bean.
 *
 * <p>Spring Security 7.1 refreshes the {@code OidcUser} after a refresh token grant, and by default the fresh
 * {@code OidcUser} is loaded with {@code OidcReactiveOAuth2UserService} and a no-op authorities mapper. That drops
 * the application's {@code ROLE_USER} authority on every token refresh, so this test asserts the manager's refresh
 * success handler uses the application's user service and does not strip the mapped authorities.
 *
 * <p>No Spring context, Keycloak or Docker/Testcontainers is required.
 */
class OAuth2RefreshAuthoritiesTest {

    @Test
    void refreshSuccessHandlerUsesApplicationOidcUserService() {
        SecurityConfiguration configuration = new SecurityConfiguration(
            mock(ReactiveClientRegistrationRepository.class),
            new JHipsterProperties()
        );
        ReactiveOAuth2UserService<OidcUserRequest, OidcUser> oidcUserService = userRequest -> Mono.empty();

        ReactiveOAuth2AuthorizedClientManager clientManager = configuration.reactiveOAuth2AuthorizedClientManager(
            mock(ReactiveClientRegistrationRepository.class),
            mock(ServerOAuth2AuthorizedClientRepository.class),
            oidcUserService
        );

        RefreshOidcUserReactiveOAuth2AuthorizationSuccessHandler refreshSuccessHandler = findInstance(
            clientManager,
            RefreshOidcUserReactiveOAuth2AuthorizationSuccessHandler.class
        );
        assertThat(refreshSuccessHandler).as("refresh success handler wired into the manager").isNotNull();
        assertThat(readField(refreshSuccessHandler, "userService"))
            .as("refresh path must reload the OidcUser with the application's authority mapping")
            .isSameAs(oidcUserService);
    }

    @Test
    void refreshSuccessHandlerKeepsMappedAuthorities() {
        SecurityConfiguration configuration = new SecurityConfiguration(
            mock(ReactiveClientRegistrationRepository.class),
            new JHipsterProperties()
        );

        ReactiveOAuth2AuthorizedClientManager clientManager = configuration.reactiveOAuth2AuthorizedClientManager(
            mock(ReactiveClientRegistrationRepository.class),
            mock(ServerOAuth2AuthorizedClientRepository.class),
            userRequest -> Mono.empty()
        );

        RefreshOidcUserReactiveOAuth2AuthorizationSuccessHandler refreshSuccessHandler = findInstance(
            clientManager,
            RefreshOidcUserReactiveOAuth2AuthorizationSuccessHandler.class
        );
        assertThat(refreshSuccessHandler).isNotNull();

        GrantedAuthoritiesMapper authoritiesMapper = (GrantedAuthoritiesMapper) readField(refreshSuccessHandler, "authoritiesMapper");
        assertThat(authoritiesMapper).as("authorities mapper must not be null").isNotNull();
        assertThat(authoritiesMapper.mapAuthorities(List.of(new SimpleGrantedAuthority("ROLE_USER"))))
            .extracting(GrantedAuthority::getAuthority)
            .containsExactly("ROLE_USER");
    }

    @Test
    void managerSupportsAuthorizationCodeAndRefreshTokenGrants() {
        SecurityConfiguration configuration = new SecurityConfiguration(
            mock(ReactiveClientRegistrationRepository.class),
            new JHipsterProperties()
        );

        ReactiveOAuth2AuthorizedClientManager clientManager = configuration.reactiveOAuth2AuthorizedClientManager(
            mock(ReactiveClientRegistrationRepository.class),
            mock(ServerOAuth2AuthorizedClientRepository.class),
            userRequest -> Mono.empty()
        );

        assertThat(findInstance(clientManager, AuthorizationCodeReactiveOAuth2AuthorizedClientProvider.class)).isNotNull();
        assertThat(findInstance(clientManager, RefreshTokenReactiveOAuth2AuthorizedClientProvider.class)).isNotNull();
    }

    private static Object readField(Object target, String fieldName) {
        Class<?> type = target.getClass();
        while (type != null && type != Object.class) {
            try {
                Field field = type.getDeclaredField(fieldName);
                field.setAccessible(true);
                return field.get(target);
            } catch (NoSuchFieldException e) {
                type = type.getSuperclass();
            } catch (IllegalAccessException e) {
                throw new IllegalStateException("Unable to read field " + fieldName, e);
            }
        }
        throw new IllegalStateException("Field " + fieldName + " not found on " + target.getClass().getName());
    }

    private static <T> T findInstance(Object root, Class<T> expectedType) {
        Set<Object> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        Deque<Object> queue = new ArrayDeque<>();
        queue.add(root);
        while (!queue.isEmpty()) {
            Object current = queue.poll();
            if (current == null || !visited.add(current)) {
                continue;
            }
            if (expectedType.isInstance(current)) {
                return expectedType.cast(current);
            }
            if (current instanceof java.util.Collection<?> collection) {
                collection.stream().filter(java.util.Objects::nonNull).forEach(queue::add);
                continue;
            }
            if (current instanceof java.util.Map<?, ?> map) {
                map.values().stream().filter(java.util.Objects::nonNull).forEach(queue::add);
                continue;
            }
            // Only descend into application/library objects; JDK internals are not accessible.
            if (current.getClass().getName().startsWith("java.")) {
                continue;
            }
            Class<?> type = current.getClass();
            while (type != null && type != Object.class && !type.getName().startsWith("java.")) {
                for (Field field : type.getDeclaredFields()) {
                    if (Modifier.isStatic(field.getModifiers())) {
                        continue;
                    }
                    field.setAccessible(true);
                    try {
                        Object value = field.get(current);
                        if (value != null) {
                            queue.add(value);
                        }
                    } catch (IllegalAccessException e) {
                        throw new IllegalStateException("Unable to read field " + field.getName(), e);
                    }
                }
                type = type.getSuperclass();
            }
        }
        return null;
    }
}
