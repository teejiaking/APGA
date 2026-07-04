package com.beginsecure.ap_ga.service;

import com.beginsecure.ap_ga.model.User;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Reads and writes user accounts to data/users.csv.
 * Passwords are stored as SHA-256 hex hashes — never plaintext.
 */
public class UserFileService {

    private static final String DATA_FILE = "data/users.csv";

    public UserFileService() {
        new File("data").mkdirs();
        seedDefaultAdminIfEmpty();
    }

    /** Creates a default admin account if no users exist yet. */
    private void seedDefaultAdminIfEmpty() {
        File f = new File(DATA_FILE);
        if (f.exists() && f.length() > 0) return;
        register("Administrator", "admin@taylors.edu.my", "admin123", User.Role.ADMIN);
    }

    // -------------------------------------------------------------------------
    // Authentication
    // -------------------------------------------------------------------------

    /**
     * Returns the user whose email and password match, or empty if credentials are wrong.
     * Comparison is case-insensitive for email.
     */
    public Optional<User> authenticate(String email, String password) {
        String hash = sha256(password);
        return loadAll().stream()
                .filter(u -> u.getEmail().equalsIgnoreCase(email)
                        && u.getPasswordHash().equals(hash))
                .findFirst();
    }

    // -------------------------------------------------------------------------
    // CRUD
    // -------------------------------------------------------------------------

    /**
     * Registers a new user. Throws if the email is already taken.
     */
    public User register(String name, String email, String password, User.Role role) {
        List<User> all = loadAll();
        boolean emailTaken = all.stream()
                .anyMatch(u -> u.getEmail().equalsIgnoreCase(email));
        if (emailTaken) throw new IllegalArgumentException("Email already registered: " + email);

        User u = new User(generateId(role, all), name, email, sha256(password), role, password);
        all.add(u);
        saveAll(all);
        return u;
    }

    /** Updates name, email, and (if non-blank) password for an existing user. */
    public void update(String userId, String newName, String newEmail, String newPassword) {
        List<User> all = loadAll();
        boolean emailConflict = all.stream()
                .anyMatch(u -> u.getEmail().equalsIgnoreCase(newEmail)
                        && !u.getId().equals(userId));
        if (emailConflict) throw new IllegalArgumentException("Email already in use: " + newEmail);

        for (User u : all) {
            if (u.getId().equals(userId)) {
                u.setName(newName);
                u.setEmail(newEmail);
                if (newPassword != null && !newPassword.isBlank()) {
                    u.setPasswordHash(sha256(newPassword));
                }
                break;
            }
        }
        saveAll(all);
    }

    /** Deletes the user with the given id. No-op if not found. */
    public void delete(String userId) {
        List<User> all = loadAll().stream()
                .filter(u -> !u.getId().equals(userId))
                .collect(Collectors.toList());
        saveAll(all);
    }

    public List<User> loadAll() {
        File f = new File(DATA_FILE);
        if (!f.exists()) return new ArrayList<>();
        try {
            return Files.readAllLines(f.toPath(), StandardCharsets.UTF_8).stream()
                    .filter(line -> !line.isBlank())
                    .map(line -> {
                        try { return User.fromCsvRow(line); }
                        catch (Exception e) {
                            System.err.println("Skipping malformed user row: " + line);
                            return null;
                        }
                    })
                    .filter(u -> u != null)
                    .collect(Collectors.toList());
        } catch (IOException e) {
            throw new RuntimeException("Could not read " + DATA_FILE, e);
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private synchronized void saveAll(List<User> users) {
        try (BufferedWriter w = new BufferedWriter(
                new FileWriter(DATA_FILE, StandardCharsets.UTF_8, false))) {
            for (User u : users) {
                w.write(u.toCsvRow());
                w.newLine();
            }
        } catch (IOException e) {
            throw new RuntimeException("Could not write " + DATA_FILE, e);
        }
    }

    private String generateId(User.Role role, List<User> existing) {
        String prefix = switch (role) {
            case STUDENT -> "STU";
            case AGENT   -> "AGT";
            case ADMIN   -> "ADM";
        };
        int max = existing.stream()
                .filter(u -> u.getId().startsWith(prefix))
                .mapToInt(u -> {
                    try { return Integer.parseInt(u.getId().substring(prefix.length())); }
                    catch (NumberFormatException e) { return 0; }
                })
                .max().orElse(0);
        return String.format("%s%03d", prefix, max + 1);
    }

    public static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] bytes = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : bytes) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException("SHA-256 not available", e);
        }
    }
}
