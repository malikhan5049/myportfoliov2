package com.okta.developer.gateway.web.rest;

import com.okta.developer.gateway.security.AuthoritiesConstants;
import com.okta.developer.gateway.service.GatewayRouteService;
import com.okta.developer.gateway.web.rest.vm.RouteVM;
import com.okta.developer.gateway.web.rest.vm.ServiceStatusVM;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.annotation.Secured;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * REST controller for managing Gateway configuration.
 */
@RestController
@RequestMapping("/api/gateway")
public class GatewayResource {

    private final GatewayRouteService gatewayRouteService;

    public GatewayResource(GatewayRouteService gatewayRouteService) {
        this.gatewayRouteService = gatewayRouteService;
    }

    /**
     * {@code GET  /routes} : get the active routes.
     *
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the list of routes.
     */
    @GetMapping("/routes")
    @Secured(AuthoritiesConstants.ADMIN)
    public Mono<ResponseEntity<List<RouteVM>>> activeRoutes() {
        return gatewayRouteService.activeRoutes().map(ResponseEntity::ok);
    }

    /**
     * {@code GET  /service-status} : get the status of the services exposed by the Gateway.
     *
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the list of service statuses.
     */
    @GetMapping("/service-status")
    @Secured({ AuthoritiesConstants.USER, AuthoritiesConstants.ADMIN })
    public Mono<ResponseEntity<List<ServiceStatusVM>>> serviceStatuses() {
        return gatewayRouteService.serviceStatuses().map(ResponseEntity::ok);
    }
}
