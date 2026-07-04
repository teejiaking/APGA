package com.beginsecure.ap_ga.service;

import com.beginsecure.ap_ga.model.Booking;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Reads and writes booking records to a plain CSV file.
 *
 * File location: data/bookings.csv (relative to the working directory).
 * CSV format (no header row):
 *   bookingRef,studentId,roomId,date,startTime,endTime,createdAt
 *
 * No database is used — as required by the assignment.
 */
public class BookingFileService {

    private static final String DATA_FILE = "data/bookings.csv";
    private static final DateTimeFormatter DT_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    public BookingFileService() {
        ensureDataDirExists();
    }

    // -------------------------------------------------------------------------
    // Public API
    // -------------------------------------------------------------------------

    /** Appends a new booking to the CSV file and returns the saved booking. */
    public Booking save(String studentId, String roomId, String date,
                        String startTime, String endTime, String serverRef) {
        String ref = serverRef != null && !serverRef.isBlank()
                ? serverRef
                : generateRef(roomId, date, startTime);

        Booking b = new Booking(ref, studentId, roomId, date,
                startTime, endTime, LocalDateTime.now().format(DT_FMT));

        try (BufferedWriter w = new BufferedWriter(
                new FileWriter(DATA_FILE, StandardCharsets.UTF_8, true))) {
            w.write(b.toCsvRow());
            w.newLine();
        } catch (IOException e) {
            throw new RuntimeException("Could not save booking to " + DATA_FILE, e);
        }

        return b;
    }

    /**
     * Returns all bookings whose studentId matches (case-insensitive).
     * Returns all bookings if studentId is null or blank.
     */
    public List<Booking> findByStudentId(String studentId) {
        return loadAll().stream()
                .filter(b -> studentId == null || studentId.isBlank()
                        || b.getStudentId().equalsIgnoreCase(studentId))
                .collect(Collectors.toList());
    }

    /** Removes the booking with the given reference. No-op if not found. */
    public synchronized void delete(String bookingRef) {
        List<Booking> remaining = loadAll().stream()
                .filter(b -> !b.getBookingRef().equals(bookingRef))
                .collect(java.util.stream.Collectors.toList());
        try (java.io.BufferedWriter w = new java.io.BufferedWriter(
                new java.io.FileWriter(DATA_FILE, java.nio.charset.StandardCharsets.UTF_8, false))) {
            for (Booking b : remaining) { w.write(b.toCsvRow()); w.newLine(); }
        } catch (java.io.IOException e) {
            throw new RuntimeException("Could not update " + DATA_FILE, e);
        }
    }

    /** Returns every booking stored in the file. */
    public List<Booking> loadAll() {
        File f = new File(DATA_FILE);
        if (!f.exists()) return new ArrayList<>();

        try {
            return Files.readAllLines(f.toPath(), StandardCharsets.UTF_8).stream()
                    .filter(line -> !line.isBlank())
                    .map(line -> {
                        try { return Booking.fromCsvRow(line); }
                        catch (Exception e) {
                            System.err.println("Skipping malformed CSV row: " + line);
                            return null;
                        }
                    })
                    .filter(b -> b != null)
                    .collect(Collectors.toList());
        } catch (IOException e) {
            throw new RuntimeException("Could not read " + DATA_FILE, e);
        }
    }

    // -------------------------------------------------------------------------
    // Internal helpers
    // -------------------------------------------------------------------------

    private void ensureDataDirExists() {
        new File("data").mkdirs();
    }

    private String generateRef(String roomId, String date, String startTime) {
        return "BK-" + roomId + "-" + date.replace("-", "") + "-"
                + startTime.replace(":", "") + "-"
                + System.currentTimeMillis() % 10000;
    }
}
