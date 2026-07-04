package com.beginsecure.ap_ga.model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * A single message in the Campus AI chat panel.
 */
public class ChatMessage {

    public enum Role { USER, ASSISTANT }

    private final Role role;
    private final String content;
    private final LocalDateTime timestamp;

    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("HH:mm");

    public ChatMessage(Role role, String content) {
        this.role      = role;
        this.content   = content;
        this.timestamp = LocalDateTime.now();
    }

    public Role getRole()       { return role; }
    public String getContent()  { return content; }
    public LocalDateTime getTimestamp() { return timestamp; }

    /** Formatted for display in the chat list cell. */
    public String getDisplayPrefix() {
        String time = timestamp.format(TIME_FMT);
        return role == Role.USER
                ? "[" + time + "] You: "
                : "[" + time + "] Campus AI: ";
    }
}
