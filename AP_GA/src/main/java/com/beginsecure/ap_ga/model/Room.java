package com.beginsecure.ap_ga.model;

/**
 * Represents a bookable discussion room, persisted as a CSV row in rooms.csv.
 * CSV format: roomId,building,capacity,facilities
 */
public class Room {

    private String roomId;
    private String building;
    private int    capacity;
    private String facilities;

    public Room() {}

    public Room(String roomId, String building, int capacity, String facilities) {
        this.roomId     = roomId;
        this.building   = building;
        this.capacity   = capacity;
        this.facilities = facilities;
    }

    public String toCsvRow() {
        return String.join(",", escape(roomId), escape(building),
                String.valueOf(capacity), escape(facilities));
    }

    public static Room fromCsvRow(String row) {
        String[] p = row.split(",", -1);
        if (p.length < 4) throw new IllegalArgumentException("Invalid room CSV row: " + row);
        int cap = 0;
        try { cap = Integer.parseInt(p[2].trim()); } catch (NumberFormatException ignored) {}
        return new Room(p[0], p[1], cap, p[3]);
    }

    private static String escape(String s) {
        return s == null ? "" : s.replace(",", ";");
    }

    public String getRoomId()           { return roomId; }
    public void setRoomId(String v)     { roomId = v; }

    public String getBuilding()         { return building; }
    public void setBuilding(String v)   { building = v; }

    public int getCapacity()            { return capacity; }
    public void setCapacity(int v)      { capacity = v; }

    public String getFacilities()       { return facilities; }
    public void setFacilities(String v) { facilities = v; }
}
