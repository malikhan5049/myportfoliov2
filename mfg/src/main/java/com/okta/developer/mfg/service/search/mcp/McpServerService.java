package com.okta.developer.mfg.service.search.mcp;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Minimal, dependency-free MCP JSON-RPC 2.0 dispatcher over HTTP. Supports {@code initialize}, notifications
 * (answered with an empty Mono so the HTTP layer returns 202), {@code ping}, {@code tools/list} and
 * {@code tools/call}. Responses always carry {@code jsonrpc:"2.0"} and echo the request {@code id}.
 */
@Service
public class McpServerService {

    public static final String PROTOCOL_VERSION = "2025-06-18";

    private final OfferSearchMcpTool searchTool;

    public McpServerService(OfferSearchMcpTool searchTool) {
        this.searchTool = searchTool;
    }

    public Mono<Map<String, Object>> handle(Map<String, Object> request) {
        if (request == null) {
            return Mono.just(errorResponse(null, -32600, "Invalid Request"));
        }
        Object id = request.get("id");
        Object methodObj = request.get("method");
        if (!(methodObj instanceof String method) || method.isBlank()) {
            return Mono.just(errorResponse(id, -32600, "Invalid Request"));
        }

        if (method.startsWith("notifications/")) {
            return Mono.empty();
        }

        return switch (method) {
            case "initialize" -> Mono.just(response(id, initializeResult()));
            case "ping" -> Mono.just(response(id, Map.of()));
            case "tools/list" -> Mono.just(response(id, Map.of("tools", List.of(searchTool.definition()))));
            case "tools/call" -> handleToolsCall(id, request.get("params"));
            default -> Mono.just(errorResponse(id, -32601, "Method not found: " + method));
        };
    }

    private Mono<Map<String, Object>> handleToolsCall(Object id, Object paramsObj) {
        if (!(paramsObj instanceof Map<?, ?> paramsRaw)) {
            return Mono.just(errorResponse(id, -32602, "Invalid params"));
        }
        Object nameObj = paramsRaw.get("name");
        if (!(nameObj instanceof String name) || name.isBlank()) {
            return Mono.just(errorResponse(id, -32602, "Invalid params: tool name required"));
        }
        if (!searchTool.name().equals(name)) {
            return Mono.just(errorResponse(id, -32602, "Unknown tool: " + name));
        }
        Object argumentsObj = paramsRaw.get("arguments");
        Map<String, Object> arguments = mapArguments(argumentsObj);
        return searchTool.call(arguments).map(result -> response(id, result));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> mapArguments(Object argumentsObj) {
        if (argumentsObj instanceof Map<?, ?> map) {
            Map<String, Object> arguments = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (entry.getKey() != null) {
                    arguments.put(String.valueOf(entry.getKey()), entry.getValue());
                }
            }
            return arguments;
        }
        return Map.of();
    }

    private static Map<String, Object> initializeResult() {
        Map<String, Object> capabilities = new LinkedHashMap<>();
        capabilities.put("tools", Map.of());
        Map<String, Object> serverInfo = new LinkedHashMap<>();
        serverInfo.put("name", "mfg-mcp");
        serverInfo.put("version", "1.0.0");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("protocolVersion", PROTOCOL_VERSION);
        result.put("capabilities", capabilities);
        result.put("serverInfo", serverInfo);
        return result;
    }

    private static Map<String, Object> response(Object id, Map<String, Object> result) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("jsonrpc", "2.0");
        response.put("id", id);
        response.put("result", result);
        return response;
    }

    private static Map<String, Object> errorResponse(Object id, int code, String message) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("code", code);
        error.put("message", message);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("jsonrpc", "2.0");
        response.put("id", id);
        response.put("error", error);
        return response;
    }
}
