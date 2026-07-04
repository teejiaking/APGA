package com.beginsecure.ap_ga.model;

/**
 * A bookable campus room returned by the MCP check_room_availability tool.
 * Fields map directly to the availability table columns shown to students.
 */
public class RoomInfo {

    private String roomId;
    private String type;
    private int    capacity;
    private String location;
    private String openTime;
    private String closeTime;
    private String status;    // "Free" or "Booked"

    public RoomInfo() {}

    public RoomInfo(String roomId, String type, int capacity,
                    String location, String openTime, String closeTime, String status) {
        this.roomId    = roomId;
        this.type      = type;
        this.capacity  = capacity;
        this.location  = location;
        this.openTime  = openTime;
        this.closeTime = closeTime;
        this.status    = status;
    }

    public String getRoomId()       { return roomId; }
    public void   setRoomId(String v)    { roomId = v; }

    public String getType()         { return type; }
    public void   setType(String v)      { type = v; }

    public int    getCapacity()     { return capacity; }
    public void   setCapacity(int v)     { capacity = v; }

    public String getLocation()     { return location; }
    public void   setLocation(String v)  { location = v; }

    public String getOpenTime()     { return openTime; }
    public void   setOpenTime(String v)  { openTime = v; }

    public String getCloseTime()    { return closeTime; }
    public void   setCloseTime(String v) { closeTime = v; }

    public String getStatus()       { return status; }
    public void   setStatus(String v)    { status = v; }
}
