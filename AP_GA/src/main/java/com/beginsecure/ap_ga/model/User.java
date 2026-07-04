package com.beginsecure.ap_ga.model;

/**
 * Represents an application user persisted as a CSV row in users.csv.
 * CSV format: id,name,email,passwordHash,role
 */
public class User {

    public enum Role { STUDENT, AGENT, ADMIN }

    private String id;
    private String name;
    private String email;
    private String passwordHash;
    private Role   role;
    private String plainPassword; // stored for demo display only

    public User() {}

    public User(String id, String name, String email, String passwordHash, Role role, String plainPassword) {
        this.id            = id;
        this.name          = name;
        this.email         = email;
        this.passwordHash  = passwordHash;
        this.role          = role;
        this.plainPassword = plainPassword;
    }

    public String toCsvRow() {
        return String.join(",", escape(id), escape(name), escape(email),
                escape(passwordHash), role.name(), escape(plainPassword != null ? plainPassword : ""));
    }

    public static User fromCsvRow(String row) {
        String[] p = row.split(",", -1);
        if (p.length < 5) throw new IllegalArgumentException("Invalid user CSV row: " + row);
        String plain = p.length >= 6 ? p[5] : "";
        return new User(p[0], p[1], p[2], p[3], Role.valueOf(p[4].toUpperCase()), plain);
    }

    private static String escape(String s) {
        return s == null ? "" : s.replace(",", ";");
    }

    public String getId()           { return id; }
    public void setId(String v)     { id = v; }

    public String getName()         { return name; }
    public void setName(String v)   { name = v; }

    public String getEmail()        { return email; }
    public void setEmail(String v)  { email = v; }

    public String getPasswordHash()           { return passwordHash; }
    public void setPasswordHash(String v)     { passwordHash = v; }

    public String getPlainPassword()          { return plainPassword; }
    public void setPlainPassword(String v)    { plainPassword = v; }

    public Role getRole()           { return role; }
    public void setRole(Role v)     { role = v; }
}
