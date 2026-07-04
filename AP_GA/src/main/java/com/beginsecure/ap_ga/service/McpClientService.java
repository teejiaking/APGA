package com.beginsecure.ap_ga.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Hand-written MCP client using the HTTP/SSE transport (JSON-RPC 2.0).
 *
 * Protocol flow:
 *   1. GET  /sse             — open persistent SSE stream; server sends "endpoint" event with POST URL.
 *   2. POST /mcp/message     — send JSON-RPC requests (initialize, tools/call, resources/read, prompts/get).
 *   3. SSE "message" events  — JSON-RPC responses arrive back on the stream.
 *
 * Uses only java.net.http.HttpClient (Java 11+) and Jackson 2 — no extra dependencies.
 */
public class McpClientService {

    private static final int    TIMEOUT_SEC   = 30;
    private static final int    ENDPOINT_WAIT = 15;
    private static final String PROTOCOL      = "2024-11-05";

    private final String     serverBaseUrl;
    private final HttpClient http;
    private final ObjectMapper mapper  = new ObjectMapper();
    private final AtomicInteger idSeq  = new AtomicInteger(0);

    /** In-flight JSON-RPC requests waiting for their SSE response. */
    private final Map<Integer, CompletableFuture<JsonNode>> pending = new ConcurrentHashMap<>();

    /** Resolved once the SSE session endpoint URL is received. */
    private final CountDownLatch endpointLatch = new CountDownLatch(1);
    private volatile String  messageUrl;
    private volatile boolean connected = false;

    public McpClientService(String serverBaseUrl) {
        this.serverBaseUrl = serverBaseUrl;
        this.http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    // ── Public API ────────────────────────────────────────────────────────

    /** Opens the SSE stream and performs the JSON-RPC initialize handshake. */
    public void connect() throws Exception {
        startSseListener();
        if (!endpointLatch.await(ENDPOINT_WAIT, TimeUnit.SECONDS)) {
            throw new IllegalStateException(
                    "MCP server did not send endpoint event within " + ENDPOINT_WAIT + "s — " +
                    "is the server running at " + serverBaseUrl + "?");
        }
        doInitialize();
        connected = true;
    }

    public boolean isConnected() { return connected; }

    public void close() { connected = false; }

    /** Calls a named MCP tool. Returns { "content": [{ "text": "..." }] } */
    public JsonNode callTool(String name, Map<String, Object> arguments) throws Exception {
        ObjectNode params = mapper.createObjectNode();
        params.put("name", name);
        params.set("arguments", mapper.valueToTree(arguments));
        return rpc("tools/call", params);
    }

    /** Reads an MCP resource URI. Returns { "contents": [{ "text": "..." }] } */
    public JsonNode readResource(String uri) throws Exception {
        ObjectNode params = mapper.createObjectNode();
        params.put("uri", uri);
        return rpc("resources/read", params);
    }

    /** Gets an MCP prompt. Returns { "messages": [{ "content": { "text": "..." } }] } */
    public JsonNode getPrompt(String name, Map<String, String> arguments) throws Exception {
        ObjectNode params = mapper.createObjectNode();
        params.put("name", name);
        params.set("arguments", mapper.valueToTree(arguments));
        return rpc("prompts/get", params);
    }

    // ── SSE listener ──────────────────────────────────────────────────────

    private void startSseListener() {
        Thread t = new Thread(() -> {
            try {
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(serverBaseUrl + "/sse"))
                        .header("Accept", "text/event-stream")
                        .header("Cache-Control", "no-cache")
                        .GET()
                        .timeout(Duration.ofHours(2))
                        .build();
                HttpResponse<java.io.InputStream> resp =
                        http.send(req, HttpResponse.BodyHandlers.ofInputStream());
                try (BufferedReader br = new BufferedReader(new InputStreamReader(resp.body()))) {
                    parseSse(br);
                }
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                System.err.println("[MCP-SSE] listener error: " + e.getMessage());
            }
        }, "mcp-sse");
        t.setDaemon(true);
        t.start();
    }

    private void parseSse(BufferedReader br) throws Exception {
        String eventType = null;
        StringBuilder data = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) {
            if (line.startsWith("event:")) {
                eventType = line.substring(6).trim();
            } else if (line.startsWith("data:")) {
                data.append(line.substring(5).trim());
            } else if (line.isEmpty() && eventType != null) {
                onSseEvent(eventType, data.toString());
                eventType = null;
                data.setLength(0);
            }
        }
    }

    private void onSseEvent(String type, String data) {
        try {
            switch (type) {
                case "endpoint" -> {
                    String path = data.trim();
                    if (path.startsWith("{")) {
                        JsonNode n = mapper.readTree(path);
                        path = n.has("uri") ? n.get("uri").asText() : path;
                    }
                    messageUrl = path.startsWith("http") ? path : serverBaseUrl + path;
                    endpointLatch.countDown();
                }
                case "message" -> {
                    JsonNode node = mapper.readTree(data);
                    if (node.has("id")) {
                        int id = node.get("id").asInt();
                        CompletableFuture<JsonNode> f = pending.remove(id);
                        if (f != null) {
                            if (node.has("error")) {
                                f.completeExceptionally(
                                        new RuntimeException("MCP error: " + node.get("error")));
                            } else {
                                f.complete(node.path("result"));
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("[MCP-SSE] event parse error: " + e.getMessage());
        }
    }

    // ── JSON-RPC helpers ──────────────────────────────────────────────────

    private JsonNode rpc(String method, JsonNode params) throws Exception {
        int id = idSeq.incrementAndGet();
        CompletableFuture<JsonNode> future = new CompletableFuture<>();
        pending.put(id, future);

        ObjectNode req = mapper.createObjectNode();
        req.put("jsonrpc", "2.0");
        req.put("id",      id);
        req.put("method",  method);
        if (params != null) req.set("params", params);

        post(mapper.writeValueAsString(req));
        return future.get(TIMEOUT_SEC, TimeUnit.SECONDS);
    }

    private void notify(String method) throws Exception {
        ObjectNode req = mapper.createObjectNode();
        req.put("jsonrpc", "2.0");
        req.put("method",  method);
        post(mapper.writeValueAsString(req));
    }

    private void post(String body) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(messageUrl))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .timeout(Duration.ofSeconds(TIMEOUT_SEC))
                .build();
        http.sendAsync(req, HttpResponse.BodyHandlers.discarding());
    }

    private void doInitialize() throws Exception {
        ObjectNode params = mapper.createObjectNode();
        params.put("protocolVersion", PROTOCOL);
        params.set("capabilities", mapper.createObjectNode());
        ObjectNode info = mapper.createObjectNode();
        info.put("name",    "CampusRoomBookingApp");
        info.put("version", "1.0.0");
        params.set("clientInfo", info);
        rpc("initialize", params);
        notify("notifications/initialized");
    }
}
