package com.beginsecure.ap_ga.service;

import com.beginsecure.ap_ga.model.FAQ;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Reads and writes FAQ entries to data/faq.csv (pipe-delimited).
 */
public class FaqFileService {

    private static final String DATA_FILE = "data/faq.csv";

    public FaqFileService() {
        new File("data").mkdirs();
        seedDefaultFaqsIfEmpty();
    }

    // -------------------------------------------------------------------------
    // CRUD
    // -------------------------------------------------------------------------

    public FAQ add(String question, String answer) {
        FAQ faq = new FAQ(UUID.randomUUID().toString().substring(0, 8), question, answer);
        List<FAQ> all = loadAll();
        all.add(faq);
        saveAll(all);
        return faq;
    }

    public void delete(String id) {
        List<FAQ> all = loadAll().stream()
                .filter(f -> !f.getId().equals(id))
                .collect(Collectors.toList());
        saveAll(all);
    }

    public List<FAQ> loadAll() {
        File f = new File(DATA_FILE);
        if (!f.exists()) return new ArrayList<>();
        try {
            return Files.readAllLines(f.toPath(), StandardCharsets.UTF_8).stream()
                    .filter(line -> !line.isBlank() && !line.startsWith("#"))
                    .map(line -> {
                        try { return FAQ.fromCsvRow(line); }
                        catch (Exception e) {
                            System.err.println("Skipping malformed FAQ row: " + line);
                            return null;
                        }
                    })
                    .filter(faq -> faq != null)
                    .collect(Collectors.toList());
        } catch (IOException e) {
            throw new RuntimeException("Could not read " + DATA_FILE, e);
        }
    }

    public List<FAQ> search(String keyword) {
        if (keyword == null || keyword.isBlank()) return loadAll();
        String lower = keyword.toLowerCase();
        return loadAll().stream()
                .filter(f -> f.getQuestion().toLowerCase().contains(lower)
                        || f.getAnswer().toLowerCase().contains(lower))
                .collect(Collectors.toList());
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private synchronized void saveAll(List<FAQ> faqs) {
        try (BufferedWriter w = new BufferedWriter(
                new FileWriter(DATA_FILE, StandardCharsets.UTF_8, false))) {
            for (FAQ f : faqs) {
                w.write(f.toCsvRow());
                w.newLine();
            }
        } catch (IOException e) {
            throw new RuntimeException("Could not write " + DATA_FILE, e);
        }
    }

    private void seedDefaultFaqsIfEmpty() {
        File f = new File(DATA_FILE);
        if (f.exists() && f.length() > 0) return;
        add("How far in advance can I book a discussion room?",
                "You can book a discussion room up to 7 days in advance.");
        add("What is the maximum booking duration?",
                "Each booking slot is a maximum of 2 hours.");
        add("How do I cancel a booking?",
                "Go to Booking History, select your booking, and click Cancel.");
        add("What is the room capacity?",
                "Rooms vary from 4 to 10 seats. Check the room details when booking.");
        add("Can I bring food into discussion rooms?",
                "Light snacks are allowed but no hot food or drinks near equipment.");
    }
}
