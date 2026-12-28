package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.service.identity.IdentityService;
import com.okta.developer.mfg.service.metering.MeteringService;
import com.okta.developer.mfg.service.metering.MeteringViews.EntitlementsResponse;
import com.okta.developer.mfg.service.metering.MeteringViews.UsageRequest;
import com.okta.developer.mfg.service.metering.MeteringViews.UsageResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/** Entitlement lookup and metered usage recording for the resolved identity (signed-in subject or anonymous key). */
@RestController
@RequestMapping("/api/me")
public class MeUsageResource {

    private final IdentityService identityService;
    private final MeteringService meteringService;

    public MeUsageResource(IdentityService identityService, MeteringService meteringService) {
        this.identityService = identityService;
        this.meteringService = meteringService;
    }

    @GetMapping("/entitlements")
    public Mono<EntitlementsResponse> entitlements(ServerWebExchange exchange) {
        return identityService.resolveUserKey(exchange).flatMap(meteringService::entitlements);
    }

    @PostMapping("/usage")
    public Mono<UsageResponse> recordUsage(ServerWebExchange exchange, @RequestBody(required = false) UsageRequest body) {
        if (body == null || body.feature() == null || body.feature().isBlank()) {
            return Mono.error(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Feature is required"));
        }
        String feature = body.feature().trim();
        return identityService.resolveUserKey(exchange).flatMap(userKey -> meteringService.record(userKey, feature));
    }
}
