package com.beginsecure.ap_ga.model;

public class CancellationRecord {
    private final String bookingRef;
    private final String studentId;
    private final String roomId;
    private final String date;
    private final String startTime;
    private final String endTime;
    private final String cancelledBy; // "AGENT" or "ADMIN"
    private final String reason;
    private final String cancelledAt;

    public CancellationRecord(String bookingRef, String studentId, String roomId,
                              String date, String startTime, String endTime,
                              String cancelledBy, String reason, String cancelledAt) {
        this.bookingRef  = bookingRef;
        this.studentId   = studentId;
        this.roomId      = roomId;
        this.date        = date;
        this.startTime   = startTime;
        this.endTime     = endTime;
        this.cancelledBy = cancelledBy;
        this.reason      = reason;
        this.cancelledAt = cancelledAt;
    }

    public String getBookingRef()  { return bookingRef; }
    public String getStudentId()   { return studentId; }
    public String getRoomId()      { return roomId; }
    public String getDate()        { return date; }
    public String getStartTime()   { return startTime; }
    public String getEndTime()     { return endTime; }
    public String getCancelledBy() { return cancelledBy; }
    public String getReason()      { return reason; }
    public String getCancelledAt() { return cancelledAt; }

    public String toCsvRow() {
        return String.join(",",
                bookingRef, studentId, roomId, date, startTime, endTime,
                cancelledBy, reason.replace(",", ";"), cancelledAt);
    }

    public static CancellationRecord fromCsvRow(String row) {
        String[] p = row.split(",", 9);
        return new CancellationRecord(p[0], p[1], p[2], p[3], p[4], p[5], p[6],
                p[7].replace(";", ","), p[8]);
    }
}
