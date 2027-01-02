package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.service.search.mcp.McpServerService;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Minimal MCP JSON-RPC 2.0 endpoint. {@code POST /api/mcp} is authenticated by the existing {@code /api/**} rule.
 * Notifications (for example {@code notifications/initialized}) return HTTP 202 with an empty body.
 */
@RestController
@RequestMapping("/api/mcp")
public class McpResource {

    private final McpServerService serverService;

    public McpResource(McpServerService serverService) {
        this.serverService = serverService;
    }

    @PostMapping
    public Mono<ResponseEntity<Map<String, Object>>> rpc(@RequestBody Map<String, Object> request) {
        return serverService
            .handle(request)
            .map(body -> ResponseEntity.ok(body))
            .switchIfEmpty(Mono.fromSupplier(() -> ResponseEntity.status(HttpStatus.ACCEPTED).build()));
    }
}
