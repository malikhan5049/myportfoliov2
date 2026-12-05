package com.okta.developer.gateway.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.okta.developer.gateway.web.rest.vm.RouteVM;
import com.okta.developer.gateway.web.rest.vm.ServiceStatusVM;
import java.net.URI;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.reactivestreams.Publisher;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.cloud.consul.discovery.ConsulServiceInstance;
import org.springframework.cloud.consul.model.http.health.Check;
import org.springframework.cloud.consul.model.http.health.HealthService;
import org.springframework.cloud.gateway.handler.AsyncPredicate;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@ExtendWith(MockitoExtension.class)
class GatewayRouteServiceTest {

    @Mock
    private RouteLocator routeLocator;

    @Mock
    private DiscoveryClient discoveryClient;

    private GatewayRouteService service;

    @BeforeEach
    void setUp() {
        service = new GatewayRouteService(routeLocator, discoveryClient, "gateway");
    }

    @Test
    void activeRoutesReturnsPathServiceIdAndInstances() {
        when(routeLocator.getRoutes()).thenReturn(
            Flux.just(
                route("ReactiveCompositeDiscoveryClient_blog", "[/services/blog/**]"),
                route("ReactiveCompositeDiscoveryClient_store", "[/services/store/**]")
            )
        );
        when(discoveryClient.getInstances("blog")).thenReturn(
            List.of(new DefaultServiceInstance("blog-1", "blog", "localhost", 8081, false))
        );
        when(discoveryClient.getInstances("store")).thenReturn(
            List.of(new DefaultServiceInstance("store-1", "store", "localhost", 8082, false))
        );

        List<RouteVM> routes = service.activeRoutes().block();

        assertThat(routes).isNotNull().hasSize(2);
        assertThat(routes).extracting(RouteVM::getPath).containsExactly("/services/blog/**", "/services/store/**");
        assertThat(routes).extracting(RouteVM::getServiceId).containsExactly("blog", "store");
        assertThat(routes).allSatisfy(route -> assertThat(route.getServiceInstances()).hasSize(1));
    }

    @Test
    void activeRoutesSkipsOwnApplication() {
        when(routeLocator.getRoutes()).thenReturn(
            Flux.just(
                route("gateway_gateway", "[/services/gateway/**]"),
                route("ReactiveCompositeDiscoveryClient_blog", "[/services/blog/**]")
            )
        );
        when(discoveryClient.getInstances("blog")).thenReturn(Collections.emptyList());

        List<RouteVM> routes = service.activeRoutes().block();

        assertThat(routes).isNotNull().hasSize(1);
        assertThat(routes.get(0).getServiceId()).isEqualTo("blog");
        verify(discoveryClient, never()).getInstances("gateway");
    }

    @Test
    void activeRoutesSkipsUnparseablePredicatesWithoutFailingOthers() {
        when(routeLocator.getRoutes()).thenReturn(
            Flux.just(
                route("ReactiveCompositeDiscoveryClient_broken", "no path here"),
                route("ReactiveCompositeDiscoveryClient_blog", "[/services/blog/**]")
            )
        );
        when(discoveryClient.getInstances("blog")).thenReturn(Collections.emptyList());

        List<RouteVM> routes = service.activeRoutes().block();

        assertThat(routes).isNotNull().hasSize(1);
        assertThat(routes.get(0).getServiceId()).isEqualTo("blog");
        assertThat(routes.get(0).getPath()).isEqualTo("/services/blog/**");
    }

    @Test
    void activeRoutesKeepsOtherRoutesWhenDiscoveryFailsForOneService() {
        when(routeLocator.getRoutes()).thenReturn(
            Flux.just(
                route("ReactiveCompositeDiscoveryClient_blog", "[/services/blog/**]"),
                route("ReactiveCompositeDiscoveryClient_store", "[/services/store/**]")
            )
        );
        when(discoveryClient.getInstances("blog")).thenThrow(new RuntimeException("Discovery is unavailable"));
        List<ServiceInstance> storeInstances = List.of(new DefaultServiceInstance("store-1", "store", "localhost", 8082, false));
        when(discoveryClient.getInstances("store")).thenReturn(storeInstances);

        List<RouteVM> routes = service.activeRoutes().block();

        assertThat(routes).isNotNull().hasSize(2);

        RouteVM blogRoute = routeByServiceId(routes, "blog");
        assertThat(blogRoute.getPath()).isEqualTo("/services/blog/**");
        assertThat(blogRoute.getServiceInstances()).isNotNull().isEmpty();

        RouteVM storeRoute = routeByServiceId(routes, "store");
        assertThat(storeRoute.getPath()).isEqualTo("/services/store/**");
        assertThat(storeRoute.getServiceInstances()).containsExactlyElementsOf(storeInstances);
    }

    @Test
    void serviceStatusesMarksServiceUpWhenAllChecksPass() {
        when(routeLocator.getRoutes()).thenReturn(Flux.just(route("route_blog", "[/blog/**]")));
        ConsulServiceInstance blogInstance = instanceWith(Check.CheckStatus.PASSING, Check.CheckStatus.PASSING);
        when(discoveryClient.getInstances("blog")).thenReturn(List.of(blogInstance));

        List<ServiceStatusVM> statuses = service.serviceStatuses().block();

        assertThat(statuses).hasSize(1);
        assertThat(statuses.get(0).getServiceId()).isEqualTo("blog");
        assertThat(statuses.get(0).getStatus()).isEqualTo(ServiceStatusVM.Status.UP);
    }

    @Test
    void serviceStatusesMarksServiceDownWhenAnyCheckIsNotPassing() {
        when(routeLocator.getRoutes()).thenReturn(Flux.just(route("route_blog", "[/blog/**]"), route("route_store", "[/store/**]")));
        ConsulServiceInstance blogInstance = instanceWith(Check.CheckStatus.PASSING, Check.CheckStatus.CRITICAL);
        ConsulServiceInstance storeInstance = instanceWith(Check.CheckStatus.WARNING);
        when(discoveryClient.getInstances("blog")).thenReturn(List.of(blogInstance));
        when(discoveryClient.getInstances("store")).thenReturn(List.of(storeInstance));

        List<ServiceStatusVM> statuses = service.serviceStatuses().block();

        assertThat(statuses).hasSize(2);
        assertThat(statuses.get(0).getStatus()).isEqualTo(ServiceStatusVM.Status.DOWN);
        assertThat(statuses.get(1).getStatus()).isEqualTo(ServiceStatusVM.Status.DOWN);
    }

    @Test
    void serviceStatusesMarksServiceDownWhenThereAreZeroInstances() {
        when(routeLocator.getRoutes()).thenReturn(Flux.just(route("route_blog", "[/blog/**]")));
        when(discoveryClient.getInstances("blog")).thenReturn(List.of());

        List<ServiceStatusVM> statuses = service.serviceStatuses().block();

        assertThat(statuses).hasSize(1);
        assertThat(statuses.get(0).getStatus()).isEqualTo(ServiceStatusVM.Status.DOWN);
    }

    @Test
    void serviceStatusesMarksServiceDownWhenHealthServiceIsMissingOrChecksAreEmpty() {
        when(routeLocator.getRoutes()).thenReturn(Flux.just(route("route_blog", "[/blog/**]"), route("route_store", "[/store/**]")));
        when(discoveryClient.getInstances("blog")).thenReturn(List.of(mock(ConsulServiceInstance.class)));
        ConsulServiceInstance emptyChecks = mock(ConsulServiceInstance.class);
        HealthService healthService = mock(HealthService.class);
        when(emptyChecks.getHealthService()).thenReturn(healthService);
        when(healthService.getChecks()).thenReturn(List.of());
        when(discoveryClient.getInstances("store")).thenReturn(List.of(emptyChecks));

        List<ServiceStatusVM> statuses = service.serviceStatuses().block();

        assertThat(statuses)
            .extracting(ServiceStatusVM::getStatus)
            .containsExactly(ServiceStatusVM.Status.DOWN, ServiceStatusVM.Status.DOWN);
    }

    private static ConsulServiceInstance instanceWith(Check.CheckStatus... statuses) {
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

    private static RouteVM routeByServiceId(List<RouteVM> routes, String serviceId) {
        return routes
            .stream()
            .filter(route -> serviceId.equals(route.getServiceId()))
            .findFirst()
            .orElseThrow();
    }

    private static Route route(String id, String predicateString) {
        AsyncPredicate<ServerWebExchange> predicate = new AsyncPredicate<>() {
            @Override
            public Publisher<Boolean> apply(ServerWebExchange exchange) {
                return Mono.just(true);
            }

            @Override
            public String toString() {
                return predicateString;
            }
        };
        return Route.async()
            .id(id)
            .uri(URI.create("lb://" + id.substring(id.indexOf("_") + 1)))
            .asyncPredicate(predicate)
            .build();
    }
}
