package com.catc.queue.entity;

import jakarta.persistence.*;

/**
 * One table for students, professors and admins.
 * Role-specific fields (course, department, bio, photo...) live in the profile JSON,
 * because that is the shape the frontend already uses.
 * Table "accounts" is created and updated by Hibernate (spring.jpa.hibernate.ddl-auto=update).
 */
@Entity
@Table(name = "accounts")
public class Account {
  @Id public String id;
  @Column(unique = true, nullable = false) public String email;
  @Column(unique = true) public String sid;     // Student ID
  @Column(unique = true) public String empId;   // Employee ID
  public String role;                           // student | professor | admin
  public String pw;                             // BCrypt hash (null for social sign-in)
  public Long lastSeen;                         // epoch ms, written by POST /api/presence
  @Lob @Column(length = 3000000) public String profile;
}
