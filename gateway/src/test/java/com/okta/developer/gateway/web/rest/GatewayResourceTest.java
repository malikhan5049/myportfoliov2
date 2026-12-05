package com.okta.developer.gateway.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.okta.developer.gateway.security.AuthoritiesConstants;
import com.okta.developer.gateway.service.GatewayRouteService;
import com.okta.developer.gateway.web.rest.vm.RouteVM;
import com.okta.developer.gateway.web.rest.vm.ServiceStatusVM;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.annotation.Secured;
import reactor.core.publisher.Mono;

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

        assertThat(secured.value()).containsExactlyInAnyOrder(AuthoritiesConstants.USER, AuthoritiesConstants.ADMIN);
    }
}
