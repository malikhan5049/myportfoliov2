package com.okta.developer.mfg.service.search.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import reactor.core.publisher.Mono;

class McpServerServiceTest {

    private OfferSearchMcpTool tool;
    private McpServerService server;

    @BeforeEach
    void setUp() {
        tool = mock(OfferSearchMcpTool.class);
        when(tool.name()).thenReturn("search_offers");
        server = new McpServerService(tool);
    }

    @Test
    @SuppressWarnings("unchecked")
    void initializeReturnsProtocolAndCapabilities() {
        Map<String, Object> response = server.handle(Map.of("jsonrpc", "2.0", "id", 1, "method", "initialize")).block();

        assertThat(response.get("jsonrpc")).isEqualTo("2.0");
        assertThat(response.get("id")).isEqualTo(1);
        Map<String, Object> result = (Map<String, Object>) response.get("result");
        assertThat(result.get("protocolVersion")).isEqualTo("2025-06-18");
        assertThat((Map<String, Object>) result.get("capabilities")).containsKey("tools");
        assertThat((Map<String, Object>) result.get("serverInfo")).containsKey("name");
    }

    @Test
    void pingReturnsEmptyResult() {
        Map<String, Object> response = server.handle(Map.of("jsonrpc", "2.0", "id", 2, "method", "ping")).block();

        assertThat(response.get("id")).isEqualTo(2);
        assertThat((Map<?, ?>) response.get("result")).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void toolsListIncludesSearchOffers() {
        when(tool.definition()).thenReturn(Map.of("name", "search_offers", "description", "desc", "inputSchema", Map.of("type", "object")));

        Map<String, Object> response = server.handle(Map.of("jsonrpc", "2.0", "id", 3, "method", "tools/list")).block();

        Map<String, Object> result = (Map<String, Object>) response.get("result");
        List<?> tools = (List<?>) result.get("tools");
        assertThat(tools).hasSize(1);
        assertThat((Map<String, Object>) tools.get(0)).containsEntry("name", "search_offers");
    }

    @Test
    @SuppressWarnings("unchecked")
    void toolsCallDispatchesToTool() {
        when(tool.call(anyMap())).thenReturn(Mono.just(Map.of("content", List.of(), "isError", false)));

        Map<String, Object> response = server
            .handle(
                Map.of(
                    "jsonrpc",
                    "2.0",
                    "id",
                    4,
                    "method",
                    "tools/call",
                    "params",
                    Map.of("name", "search_offers", "arguments", Map.of("query", "coffee in Riyadh"))
                )
            )
            .block();

        assertThat(response.get("id")).isEqualTo(4);
        Map<?, ?> result = (Map<?, ?>) response.get("result");
        assertThat(result.get("isError")).isEqualTo(false);

        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
        verify(tool).call(captor.capture());
        assertThat(captor.getValue()).containsEntry("query", "coffee in Riyadh");
    }

    @Test
    void notificationReturnsEmpty() {
        Map<String, Object> response = server.handle(Map.of("jsonrpc", "2.0", "method", "notifications/initialized")).block();

        assertThat(response).isNull();
    }

    @Test
    void unknownMethodReturnsMethodNotFound() {
        Map<String, Object> response = server.handle(Map.of("jsonrpc", "2.0", "id", 5, "method", "nope")).block();

        Map<?, ?> error = (Map<?, ?>) response.get("error");
        assertThat(error.get("code")).isEqualTo(-32601);
        assertThat(response.get("id")).isEqualTo(5);
    }

    @Test
    void unknownToolReturnsInvalidParams() {
        Map<String, Object> response = server
            .handle(
                Map.of("jsonrpc", "2.0", "id", 6, "method", "tools/call", "params", Map.of("name", "unknown_tool", "arguments", Map.of()))
            )
            .block();

        Map<?, ?> error = (Map<?, ?>) response.get("error");
        assertThat(error.get("code")).isEqualTo(-32602);
    }
}
