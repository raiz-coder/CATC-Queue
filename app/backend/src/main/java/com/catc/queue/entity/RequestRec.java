package com.catc.queue.entity;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.*;
import java.time.Instant;

/**
 * One booking. The app keeps the full booking as JSON in "json". The plain columns below are readable copies
 * (subject, status, exam day and time...), refreshed automatically on every save (see sync()).
 */
@Entity @Table(name="requests")
public class RequestRec {
  @Id public String id;
  @Column(unique=true) public String ref;   // unique booking reference number
  public String studentId, professorId;
  @Lob @Column(length=100000) public String json;

  // ---- readable columns (filled by sync(), do not edit by hand) ----
  public String subject;
  public String status;                      // pending | confirmed | declined | cancelled | cancel_requested | rescheduled
  public String examDay;                     // e.g. 2026-12-10
  public String examTime;                    // e.g. 09:00
  @Column(length=1000) public String message;
  public Instant requestedAt;

  private static final ObjectMapper OM = new ObjectMapper();

  @PrePersist @PreUpdate void onSave() { sync(); }

  /** Copies fields out of the booking JSON into the readable columns. Never throws. */
  public void sync() {
    try {
      JsonNode p = OM.readTree(json == null || json.isBlank() ? "{}" : json);
      subject = text(p, "subject", 255);
      status = text(p, "status", 255);
      examDay = text(p, "day", 255);
      examTime = text(p, "time", 255);
      message = text(p, "msg", 1000);
      long at = p.path("at").asLong(0);
      requestedAt = at > 0 ? Instant.ofEpochMilli(at) : requestedAt;
    } catch (Exception ignored) { /* keep whatever was there */ }
  }

  private static String text(JsonNode p, String key, int max) {
    String v = p.path(key).asText("").trim();
    return v.isEmpty() ? null : (v.length() <= max ? v : v.substring(0, max));
  }
}
