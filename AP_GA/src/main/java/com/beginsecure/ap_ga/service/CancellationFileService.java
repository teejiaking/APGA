package com.beginsecure.ap_ga.service;

import com.beginsecure.ap_ga.model.CancellationRecord;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class CancellationFileService {

    private static final String DATA_FILE = "data/cancellations.csv";
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    public CancellationFileService() {
        new File("data").mkdirs();
    }

    public void save(com.beginsecure.ap_ga.model.Booking booking, String cancelledBy, String reason) {
        CancellationRecord rec = new CancellationRecord(
                booking.getBookingRef(), booking.getStudentId(), booking.getRoomId(),
                booking.getDate(), booking.getStartTime(), booking.getEndTime(),
                cancelledBy, reason.isBlank() ? "No reason provided" : reason,
                LocalDateTime.now().format(DT_FMT));
        try (BufferedWriter w = new BufferedWriter(
                new FileWriter(DATA_FILE, StandardCharsets.UTF_8, true))) {
            w.write(rec.toCsvRow());
            w.newLine();
        } catch (IOException e) {
            throw new RuntimeException("Could not save cancellation record", e);
        }
    }

    public List<CancellationRecord> findByStudentId(String studentId) {
        return loadAll().stream()
                .filter(r -> r.getStudentId().equalsIgnoreCase(studentId))
                .collect(Collectors.toList());
    }

    public synchronized void delete(String bookingRef) {
        List<CancellationRecord> remaining = loadAll().stream()
                .filter(r -> !r.getBookingRef().equals(bookingRef))
                .collect(java.util.stream.Collectors.toList());
        try (BufferedWriter w = new BufferedWriter(
                new FileWriter(DATA_FILE, StandardCharsets.UTF_8, false))) {
            for (CancellationRecord r : remaining) { w.write(r.toCsvRow()); w.newLine(); }
        } catch (IOException e) {
            throw new RuntimeException("Could not update " + DATA_FILE, e);
        }
    }

    public List<CancellationRecord> loadAll() {
        File f = new File(DATA_FILE);
        if (!f.exists()) return new ArrayList<>();
        try {
            return Files.readAllLines(f.toPath(), StandardCharsets.UTF_8).stream()
                    .filter(line -> !line.isBlank())
                    .map(line -> {
                        try { return CancellationRecord.fromCsvRow(line); }
                        catch (Exception e) { return null; }
                    })
                    .filter(r -> r != null)
                    .collect(Collectors.toList());
        } catch (IOException e) {
            throw new RuntimeException("Could not read " + DATA_FILE, e);
        }
    }
}
