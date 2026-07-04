package com.beginsecure.ap_ga.service;

import com.beginsecure.ap_ga.model.Room;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Reads and writes room records to data/rooms.csv.
 * Agents use this to add or remove available rooms.
 */
public class RoomFileService {

    private static final String DATA_FILE = "data/rooms.csv";

    public RoomFileService() {
        new File("data").mkdirs();
        seedDefaultRoomsIfEmpty();
    }

    // -------------------------------------------------------------------------
    // CRUD
    // -------------------------------------------------------------------------

    public void add(Room room) {
        List<Room> all = loadAll();
        boolean idTaken = all.stream()
                .anyMatch(r -> r.getRoomId().equalsIgnoreCase(room.getRoomId()));
        if (idTaken) throw new IllegalArgumentException("Room ID already exists: " + room.getRoomId());
        all.add(room);
        saveAll(all);
    }

    public void delete(String roomId) {
        List<Room> all = loadAll().stream()
                .filter(r -> !r.getRoomId().equalsIgnoreCase(roomId))
                .collect(Collectors.toList());
        saveAll(all);
    }

    public List<Room> loadAll() {
        File f = new File(DATA_FILE);
        if (!f.exists()) return new ArrayList<>();
        try {
            return Files.readAllLines(f.toPath(), StandardCharsets.UTF_8).stream()
                    .filter(line -> !line.isBlank() && !line.startsWith("#"))
                    .map(line -> {
                        try { return Room.fromCsvRow(line); }
                        catch (Exception e) {
                            System.err.println("Skipping malformed room row: " + line);
                            return null;
                        }
                    })
                    .filter(r -> r != null)
                    .collect(Collectors.toList());
        } catch (IOException e) {
            throw new RuntimeException("Could not read " + DATA_FILE, e);
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private synchronized void saveAll(List<Room> rooms) {
        try (BufferedWriter w = new BufferedWriter(
                new FileWriter(DATA_FILE, StandardCharsets.UTF_8, false))) {
            for (Room r : rooms) {
                w.write(r.toCsvRow());
                w.newLine();
            }
        } catch (IOException e) {
            throw new RuntimeException("Could not write " + DATA_FILE, e);
        }
    }

    /** Seeds a handful of sample rooms so the app is usable out of the box. */
    private void seedDefaultRoomsIfEmpty() {
        File f = new File(DATA_FILE);
        if (f.exists() && f.length() > 0) return;
        List<Room> defaults = List.of(
                new Room("DR-01", "Library Block A", 6,  "Whiteboard; Projector"),
                new Room("DR-02", "Library Block A", 8,  "Whiteboard; TV Screen"),
                new Room("DR-03", "Library Block B", 4,  "Whiteboard"),
                new Room("DR-04", "Library Block B", 10, "Whiteboard; Projector; HDMI"),
                new Room("DR-05", "Library Block C", 6,  "Whiteboard; TV Screen")
        );
        saveAll(defaults);
    }
}
