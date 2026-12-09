package com.catc.queue.entity;

import jakarta.persistence.*;

/**
 * A booking. "json" is the full record the frontend reads and writes.
 * status / examDay / examTime / rating are copies of values inside the JSON, kept in real columns
 * so the database can check slot conflicts and average ratings without parsing JSON.
 * (Column names avoid the H2 reserved words DAY and TIME.)
 */
@Entity
@Table(name = "requests")
public class RequestRec {
  @Id public String id;
  @Column(unique = true) public String ref;      // unique booking reference number
  public String studentId, professorId;
  public String status;                          // pending | confirmed | declined | cancelled | cancel_requested | rescheduled
  public String examDay;                         // yyyy-MM-dd
  public String examTime;                        // HH:mm
  public Integer rating;                         // 1..5 or null
  @Lob @Column(length = 100000) public String json;
}
