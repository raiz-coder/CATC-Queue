package com.catc.queue.entity;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One table for students, professors and admins. The app keeps the full profile as JSON in "profile".
 * The plain columns below are readable copies of the most useful fields, refreshed automatically on every
 * save (see sync()), so the table can be browsed and queried in the H2 console / MySQL without reading JSON.
 */
@Entity @Table(name="accounts")
public class Account {
  @Id public String id;
  @Column(unique=true,nullable=false) public String email;
  @Column(unique=true) public String sid;    // Student ID
  @Column(unique=true) public String empId;  // Employee ID
  public String role;                         // student | professor | admin
  public String pw;                           // BCrypt hash (never readable)
  @Lob @Column(length=3000000) public String profile;

  // ---- readable columns (filled by sync(), do not edit by hand) ----
  public String fullName;
  public String course;                       // students: e.g. "BS in Information Technology"
  public String major;                        // students: e.g. "Marketing Management" (only some courses)
  public String yearLevel;                    // students: "1" to "5"
  public String department;                   // professors
  public String contact;                      // contact number
  @Column(length=1000) public String subjects; // comma separated
  public Instant createdAt;                   // when the account was created
  public Instant lastSeen;                    // last time the user logged in or was active

  private static final ObjectMapper OM = new ObjectMapper();
  private static final Pattern YEAR = Pattern.compile("^(.*?),\\s*Year\\s*(\\d)$");
  private static final Pattern DASH_YEAR = Pattern.compile("^(.+?)-(\\d)$");   // older format, e.g. "BSIT-3"
  private static final Pattern MAJOR = Pattern.compile("^(.*?)\\s*\\((.*)\\)$");

  @PrePersist void onCreate() { if (createdAt == null) { createdAt = Instant.now(); } sync(); }
  @PreUpdate void onUpdate() { sync(); }

  /** Copies fields out of the profile JSON into the readable columns. Never throws, so saving can't fail because of it. */
  public void sync() {
    try {
      JsonNode p = OM.readTree(profile == null || profile.isBlank() ? "{}" : profile);
      fullName = text(p, "name", 255);
      contact = text(p, "phone", 255);
      department = text(p, "dept", 255);
      String c = text(p, "course", 1000), prog = c, yr = null, mj = null;
      if (c != null) {
        Matcher m = YEAR.matcher(c);
        if (m.matches()) { prog = m.group(1).trim(); yr = m.group(2); }
        else { m = DASH_YEAR.matcher(c); if (m.matches()) { prog = m.group(1).trim(); yr = m.group(2); } }
        m = MAJOR.matcher(prog);
        if (m.matches()) { prog = m.group(1).trim(); mj = m.group(2).trim(); }
      }
      course = cut(prog, 255); major = cut(mj, 255); yearLevel = yr;
      StringBuilder sb = new StringBuilder();
      for (JsonNode s : p.path("subjects")) { if (sb.length() > 0) { sb.append(", "); } sb.append(s.asText()); }
      subjects = sb.length() == 0 ? null : cut(sb.toString(), 1000);
    } catch (Exception ignored) { /* keep whatever was there */ }
  }

  private static String text(JsonNode p, String key, int max) {
    String v = p.path(key).asText("").trim();
    return v.isEmpty() ? null : cut(v, max);
  }
  private static String cut(String v, int max) { return v == null || v.length() <= max ? v : v.substring(0, max); }
}
