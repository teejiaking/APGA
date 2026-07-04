package com.beginsecure.ap_ga.model;

/**
 * Represents a confirmed room booking, persisted as a CSV row.
 * CSV format: bookingRef,studentId,roomId,date,startTime,endTime,createdAt
 */
public class Booking {

    private String bookingRef;
    private String studentId;
    private String roomId;
    private String date;        // yyyy-MM-dd
    private String startTime;   // HH:mm
    private String endTime;     // HH:mm
    private String createdAt;   // ISO datetime string

    public Booking() {}

    public Booking(String bookingRef, String studentId, String roomId,
                   String date, String startTime, String endTime, String createdAt) {
        this.bookingRef = bookingRef;
        this.studentId  = studentId;
        this.roomId     = roomId;
        this.date       = date;
        this.startTime  = startTime;
        this.endTime    = endTime;
        this.createdAt  = createdAt;
    }

    /** Serialises this booking to a CSV row (no header). */
    public String toCsvRow() {
        return String.join(",", escape(bookingRef), escape(studentId), escape(roomId),
                escape(date), escape(startTime), escape(endTime), escape(createdAt));
    }

    /** Parses a CSV row produced by {@link #toCsvRow()}. */
    public static Booking fromCsvRow(String row) {
        String[] parts = row.split(",", -1);
        if (parts.length < 7) throw new IllegalArgumentException("Invalid CSV row: " + row);
        return new Booking(parts[0], parts[1], parts[2], parts[3], parts[4], parts[5], parts[6]);
    }

    private static String escape(String s) {
        return s == null ? "" : s.replace(",", ";");
    }

    // Getters / setters
    public String getBookingRef() { return bookingRef; }
    public void setBookingRef(String v) { bookingRef = v; }

    public String getStudentId() { return studentId; }
    public void setStudentId(String v) { studentId = v; }

    public String getRoomId() { return roomId; }
    public void setRoomId(String v) { roomId = v; }

    public String getDate() { return date; }
    public void setDate(String v) { date = v; }

    public String getStartTime() { return startTime; }
    public void setStartTime(String v) { startTime = v; }

    public String getEndTime() { return endTime; }
    public void setEndTime(String v) { endTime = v; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String v) { createdAt = v; }
}
