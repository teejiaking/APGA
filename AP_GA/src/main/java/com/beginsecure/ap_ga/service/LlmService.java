package com.beginsecure.ap_ga.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Thin wrapper around the Anthropic Messages API (Claude).
 *
 * Requires ANTHROPIC_API_KEY environment variable.
 */
public class LlmService {

    private static final String API_URL   = "https://api.anthropic.com/v1/messages";
    private static final String MODEL     = "claude-haiku-4-5-20251001";
    private static final int    MAX_TOKENS = 1024;
    private static final String API_VER   = "2023-06-01";

    private final String apiKey;
    private final HttpClient http;
    private final ObjectMapper mapper = new ObjectMapper();

    public LlmService(String apiKey) {
        this.apiKey = apiKey;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
    }

    /**
     * Asks Claude a question grounded in the supplied RAG context.
     *
     * @param systemPrompt  Framing instruction (from MCP campus_assistant prompt).
     * @param ragContext    Relevant passages from the local knowledge base.
     * @param userQuestion  The student's question.
     * @return The assistant's answer, or an error message string.
     */
    public String ask(String systemPrompt, String ragContext, String userQuestion) {
        if (apiKey == null || apiKey.isBlank()) {
            return "⚠ ANTHROPIC_API_KEY is not set. Please add it in Run → Edit Configurations → Environment Variables.";
        }

        try {
            String body = buildRequestBody(systemPrompt, ragContext, userQuestion);

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(API_URL))
                    .header("Content-Type",      "application/json")
                    .header("x-api-key",         apiKey)
                    .header("anthropic-version", API_VER)
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .timeout(Duration.ofSeconds(60))
                    .build();

            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());

            if (resp.statusCode() != 200) {
                return "LLM API error " + resp.statusCode() + ": " + resp.body();
            }

            JsonNode root = mapper.readTree(resp.body());
            return root.path("content").get(0).path("text").asText("(no response)");

        } catch (Exception e) {
            return "Error calling LLM: " + e.getMessage();
        }
    }

    private String buildRequestBody(String systemPrompt, String ragContext, String question) throws Exception {
        String system = (systemPrompt != null && !systemPrompt.isBlank())
                ? systemPrompt
                : "You are a helpful campus assistant at Taylor's University. Answer student questions accurately based on the provided campus information. If the information is insufficient, say so honestly.";

        String userContent = (ragContext != null && !ragContext.isBlank())
                ? "Relevant campus information:\n\n" + ragContext + "\n\n---\n\nStudent question: " + question
                : question;

        ObjectNode root = mapper.createObjectNode();
        root.put("model",      MODEL);
        root.put("max_tokens", MAX_TOKENS);
        root.put("system",     system);

        ArrayNode messages = root.putArray("messages");
        ObjectNode msg = messages.addObject();
        msg.put("role", "user");
        msg.putArray("content").addObject()
                .put("type", "text")
                .put("text", userContent);

        return mapper.writeValueAsString(root);
    }
}
