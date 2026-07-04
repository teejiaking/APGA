package com.beginsecure.ap_ga.service;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Local Retrieval-Augmented Generation (RAG) service.
 *
 * Loads plain-text knowledge-base files from the data/knowledge/ directory
 * (falling back to classpath resources), splits them into paragraphs, and
 * retrieves the top-K most relevant chunks for a given query using
 * TF-style keyword overlap scoring.
 */
public class RagService {

    private static final int DEFAULT_TOP_K = 3;
    private static final String[] KNOWLEDGE_FILES =
            {"handbook.txt", "facilities.txt", "faq.txt"};

    /** directory searched first (relative to CWD / project root) */
    private static final String DATA_DIR = "data/knowledge";

    private final List<String> chunks = new ArrayList<>();

    public RagService() {
        loadKnowledgeBase();
    }

    // -------------------------------------------------------------------------
    // Public API
    // -------------------------------------------------------------------------

    /**
     * Returns the concatenated top-K passages most relevant to {@code query}.
     * Used as context in the LLM prompt.
     */
    public String retrieve(String query, int topK) {
        if (chunks.isEmpty()) return "";

        String[] queryTerms = tokenize(query);
        Set<String> querySet = new HashSet<>(Arrays.asList(queryTerms));

        List<ScoredChunk> scored = new ArrayList<>();
        for (String chunk : chunks) {
            double score = score(chunk, querySet);
            if (score > 0) scored.add(new ScoredChunk(chunk, score));
        }

        scored.sort(Comparator.comparingDouble(ScoredChunk::score).reversed());

        return scored.stream()
                .limit(topK)
                .map(ScoredChunk::chunk)
                .collect(Collectors.joining("\n\n---\n\n"));
    }

    public String retrieve(String query) {
        return retrieve(query, DEFAULT_TOP_K);
    }

    public int chunkCount() { return chunks.size(); }

    // -------------------------------------------------------------------------
    // Internal helpers
    // -------------------------------------------------------------------------

    private void loadKnowledgeBase() {
        for (String filename : KNOWLEDGE_FILES) {
            String text = readFile(filename);
            if (text != null && !text.isBlank()) {
                splitAndAdd(text);
            }
        }
    }

    /** Reads a knowledge file — filesystem first, then classpath fallback. */
    private String readFile(String filename) {
        // Try filesystem data/knowledge/<filename>
        File fsFile = new File(DATA_DIR, filename);
        if (fsFile.exists()) {
            try (BufferedReader r = new BufferedReader(new FileReader(fsFile, StandardCharsets.UTF_8))) {
                return r.lines().collect(Collectors.joining("\n"));
            } catch (IOException ignored) {}
        }

        // Fall back to classpath resource under /knowledge/
        try (InputStream is = RagService.class.getResourceAsStream("/knowledge/" + filename)) {
            if (is == null) return null;
            try (BufferedReader r = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                return r.lines().collect(Collectors.joining("\n"));
            }
        } catch (IOException e) {
            System.err.println("RagService: could not read " + filename + ": " + e.getMessage());
            return null;
        }
    }

    /** Splits text on blank lines and adds non-empty paragraphs to the chunk list. */
    private void splitAndAdd(String text) {
        for (String para : text.split("\\n\\s*\\n+")) {
            String trimmed = para.strip();
            if (!trimmed.isEmpty()) chunks.add(trimmed);
        }
    }

    /** Lowercases and splits on non-alphanumeric characters. */
    private String[] tokenize(String text) {
        return text.toLowerCase().split("[^a-z0-9]+");
    }

    /** Keyword overlap score: |query ∩ doc terms| / |query terms| */
    private double score(String chunk, Set<String> queryTerms) {
        Set<String> docTerms = new HashSet<>(Arrays.asList(tokenize(chunk)));
        Set<String> intersection = new HashSet<>(queryTerms);
        intersection.retainAll(docTerms);
        return queryTerms.isEmpty() ? 0 : (double) intersection.size() / queryTerms.size();
    }

    private record ScoredChunk(String chunk, double score) {}
}
