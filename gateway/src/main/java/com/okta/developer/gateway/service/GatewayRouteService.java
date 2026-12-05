package com.okta.developer.gateway.service;

import com.okta.developer.gateway.web.rest.vm.RouteVM;
import com.okta.developer.gateway.web.rest.vm.ServiceStatusVM;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.cloud.consul.discovery.ConsulServiceInstance;
import org.springframework.cloud.consul.model.http.health.Check;
import org.springframework.cloud.consul.model.http.health.HealthService;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Computes the state of the routes and services exposed by the Gateway.
 */
@Service
public class GatewayRouteService {

    private static final Logger log = LoggerFactory.getLogger(GatewayRouteService.class);

    private final RouteLocator routeLocator;

    private final DiscoveryClient discoveryClient;

    private final String appName;

    public GatewayRouteService(
        RouteLocator routeLocator,
        DiscoveryClient discoveryClient,
        @Value("${spring.application.name}") String appName
    ) {
        this.routeLocator = routeLocator;
        this.discoveryClient = discoveryClient;
        this.appName = appName;
    }

    public Mono<List<RouteVM>> activeRoutes() {
        return routeLocator.getRoutes().concatMap(this::toRouteVM).collectList();
    }

    public Mono<List<ServiceStatusVM>> serviceStatuses() {
        return routeLocator.getRoutes().concatMap(this::toServiceStatusVM).collectList();
    }

    private Mono<RouteVM> toRouteVM(Route route) {
        return resolve(route).map(resolution -> {
            RouteVM routeVM = new RouteVM();
            routeVM.setPath(resolution.path());
            routeVM.setServiceId(resolution.serviceId());
            routeVM.setServiceInstances(resolution.instances());
            return routeVM;
        });
    }

    private Mono<ServiceStatusVM> toServiceStatusVM(Route route) {
        return resolve(route).map(resolution -> {
            ServiceStatusVM statusVM = new ServiceStatusVM();
            statusVM.setServiceId(resolution.serviceId());
            statusVM.setStatus(isHealthy(resolution.instances()) ? ServiceStatusVM.Status.UP : ServiceStatusVM.Status.DOWN);
            return statusVM;
        });
    }

    private record RouteResolution(String path, String serviceId, List<ServiceInstance> instances) {}

    private Mono<RouteResolution> resolve(Route route) {
        String path;
        String serviceId;
        try {
            // Manipulate strings to make Gateway routes look like Zuul's
            String predicate = route.getPredicate().toString();
            int start = predicate.indexOf('[');
            int end = predicate.indexOf(']');
            if (start < 0 || end <= start) {
                log.warn("Unable to parse the path from predicate '{}' of route '{}', skipping it", predicate, route.getId());
                return Mono.empty();
            }
            path = predicate.substring(start + 1, end);
            serviceId = route
                .getId()
                .substring(route.getId().indexOf('_') + 1)
                .toLowerCase(Locale.ROOT);
        } catch (RuntimeException e) {
            log.warn("Unable to parse route '{}', skipping it", route.getId(), e);
            return Mono.empty();
        }

        // Exclude gateway app from routes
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

    private static boolean isHealthy(List<ServiceInstance> instances) {
        return !instances.isEmpty() && instances.stream().allMatch(GatewayRouteService::isHealthy);
    }

    private static boolean isHealthy(ServiceInstance instance) {
        if (!(instance instanceof ConsulServiceInstance consulServiceInstance)) {
            return false;
        }
        HealthService healthService = consulServiceInstance.getHealthService();
        if (healthService == null) {
            return false;
        }
        List<Check> checks = healthService.getChecks();
        return checks != null && !checks.isEmpty() && checks.stream().allMatch(check -> check.getStatus() == Check.CheckStatus.PASSING);
    }
}
