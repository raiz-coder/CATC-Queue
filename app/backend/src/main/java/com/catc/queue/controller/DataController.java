package com.catc.queue.controller;

import com.catc.queue.entity.Account;
import com.catc.queue.entity.RequestRec;
import com.catc.queue.repository.AccountRepository;
import com.catc.queue.repository.RequestRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * The API the frontend (js/services/api.js) talks to.
 *
 *   POST   /api/auth/register          create a student or professor account (public)
 *   GET    /api/data                   everything the signed-in user may see (this is also "log in")
 *   PUT    /api/users/me               save my profile
 *   PUT    /api/users/me/password      change my password
 *   DELETE /api/users/me               delete my account
 *   POST   /api/presence               "I am online" heartbeat (admin sees online users)
 *   PUT    /api/admin/users/{id}       admin edits a student / professor
 *   DELETE /api/users/{id}             admin deletes an account
 *   PUT    /api/requests/{id}          create a booking or change one (rules below)
 *   DELETE /api/requests/{id}          admin deletes a booking record
 */
@RestController
@RequestMapping("/api")
public class DataController {

  private static final Set<String> ACTIVE = Set.of("pending", "confirmed", "cancel_requested");
  private static final Set<String> STATUSES = Set.of("pending", "confirmed", "declined", "cancelled", "cancel_requested", "rescheduled");
  private static final String[] PROF_FIELDS = {"acceptRef", "declineRef", "room", "campus", "reply"};
  private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
  private static final Pattern DAY = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");
  private static final Pattern TIME = Pattern.compile("^([01]\\d|2[0-3]):[0-5]\\d$");
  private static final Pattern REQ_ID = Pattern.compile("^[A-Za-z0-9_-]{1,40}$");
  private static final DateTimeFormatter REF_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmm");
  private static final int MAX_PROFILE_CHARS = 2_900_000;   // the profile column holds 3,000,000 characters

  private final AccountRepository accounts;
  private final RequestRepository requests;
  private final PasswordEncoder enc;
  private final ObjectMapper om;

  public DataController(AccountRepository a, RequestRepository r, PasswordEncoder e, ObjectMapper o) {
    accounts = a; requests = r; enc = e; om = o;
  }

  // ------------------------------------------------------------------ errors

  private static ResponseStatusException err(HttpStatus s, String m) {
    return new ResponseStatusException(s, m);
  }

  /** The frontend shows {"message": "..."} to the user, so every error is returned in that shape. */
  @ExceptionHandler(ResponseStatusException.class)
  ResponseEntity<Map<String, String>> status(ResponseStatusException e) {
    String m = e.getReason() == null ? "Request failed" : e.getReason();
    return ResponseEntity.status(e.getStatusCode()).body(Map.of("message", m));
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  ResponseEntity<Map<String, String>> conflict() {
    return ResponseEntity.status(409).body(Map.of("message", "That email or ID already belongs to another account"));
  }

  // ------------------------------------------------------------------ helpers

  private ObjectNode json(String s) {
    try {
      if (s == null || s.isBlank()) return om.createObjectNode();
      return (ObjectNode) om.readTree(s);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  /** Trimmed text of a field, or "" when it is missing or null. */
  private static String txt(JsonNode n, String key) {
    return n.hasNonNull(key) ? n.get(key).asText().trim() : "";
  }

  private static String cap(String s, int max) {
    return s.length() > max ? s.substring(0, max) : s;
  }

  private Account me(Authentication au) {
    return accounts.findById(au.getName()).orElseThrow(() -> err(HttpStatus.UNAUTHORIZED, "Unknown account"));
  }

  private void requireAdmin(Authentication au) {
    if (!"admin".equals(me(au).role)) throw err(HttpStatus.FORBIDDEN, "Admins only");
  }

  /** The full profile (own account, or what an admin sees). */
  private ObjectNode profile(Account a) {
    ObjectNode n = json(a.profile);
    n.put("id", a.id);
    n.put("role", a.role);
    if (a.lastSeen != null) n.put("lastSeen", a.lastSeen); else n.remove("lastSeen");
    return n;
  }

  /**
   * What somebody else is allowed to see. Login e-mail, activity log and presence are never shared.
   * Phone and contact e-mail are shared only after a confirmed booking AND only if the owner allows it.
   */
  private ObjectNode publicView(Account a, boolean hasConfirmedBooking) {
    ObjectNode n = profile(a);
    JsonNode priv = n.path("priv");
    boolean share = hasConfirmedBooking && priv.path("shareContact").asBoolean(true);
    n.remove("email"); n.remove("log"); n.remove("notifSeen"); n.remove("lastSeen");
    if (!share) { n.remove("phone"); n.remove("cemail"); }
    if (!priv.path("showPhoto").asBoolean(true)) n.remove("photo");
    if (!priv.path("showResume").asBoolean(true)) n.remove("resume");
    return n;
  }

  /** Fails with 409 if the e-mail / Student ID / Employee ID is used by an account other than selfId. */
  private void ensureFree(String ident, String selfId, String message) {
    for (Account x : accounts.findAllByIdent(ident)) {
      if (!x.id.equals(selfId)) throw err(HttpStatus.CONFLICT, message);
    }
  }

  private static String checkEmail(String email) {
    if (email.length() > 160 || !EMAIL.matcher(email).matches()) throw err(HttpStatus.BAD_REQUEST, "Enter a valid email address");
    return email;
  }

  // ------------------------------------------------------------------ accounts

  /** Two sign-up types: role "student" (needs sid + course) or "professor" (needs empId). Only known fields are stored. */
  @PostMapping("/auth/register")
  public Map<String, String> register(@RequestBody ObjectNode b) {
    String role = txt(b, "role"), name = txt(b, "name"), email = txt(b, "email").toLowerCase(), pw = b.path("password").asText("");
    boolean st = role.equals("student");
    if (!st && !role.equals("professor")) throw err(HttpStatus.BAD_REQUEST, "Invalid sign-up details");
    if (name.isEmpty() || name.length() > 120) throw err(HttpStatus.BAD_REQUEST, "Enter your full name");
    checkEmail(email);
    if (pw.length() < 6) throw err(HttpStatus.BAD_REQUEST, "Use a password with at least 6 characters");
    String ident = st ? txt(b, "sid") : txt(b, "empId");
    String extra = st ? txt(b, "course") : txt(b, "dept");
    if (ident.isEmpty() || ident.length() > 40) throw err(HttpStatus.BAD_REQUEST, "ID is required (40 characters at most)");
    if (st && extra.isEmpty()) throw err(HttpStatus.BAD_REQUEST, "Course and year is required");
    if (!accounts.findAllByIdent(email).isEmpty() || !accounts.findAllByIdent(ident).isEmpty())
      throw err(HttpStatus.CONFLICT, "That email or ID already has an account");

    Account a = new Account();
    a.id = "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    a.email = email;
    a.role = role;
    a.pw = enc.encode(pw);
    ObjectNode p = om.createObjectNode();
    p.put("name", name);
    p.put("email", email);
    p.put("done", false);
    p.putArray("subjects");
    if (st) {
      a.sid = ident;
      p.put("sid", ident);
      p.put("course", cap(extra, 60));
    } else {
      a.empId = ident;
      p.put("empId", ident);
      p.put("dept", extra.isEmpty() ? "IT" : cap(extra, 60));
      p.put("status", "GREEN");
    }
    a.profile = p.toString();
    accounts.save(a);
    return Map.of("id", a.id);
  }

  /** Everything the signed-in user may see. Logging in = calling this with Basic credentials. */
  @GetMapping("/data")
  public Map<String, Object> data(Authentication au) {
    Account me = me(au);
    boolean admin = me.role.equals("admin"), student = me.role.equals("student");
    List<RequestRec> rs = admin ? requests.findAll() : student ? requests.findByStudentId(me.id) : requests.findByProfessorId(me.id);

    Set<String> ids = new HashSet<>();
    Set<String> confirmed = new HashSet<>();   // people I have a confirmed booking with
    List<ObjectNode> reqs = new ArrayList<>();
    ids.add(me.id);
    for (RequestRec r : rs) {
      ids.add(r.studentId);
      ids.add(r.professorId);
      ObjectNode n = json(r.json);
      reqs.add(n);
      if ("confirmed".equals(n.path("status").asText())) confirmed.add(me.id.equals(r.studentId) ? r.professorId : r.studentId);
    }

    Map<String, double[]> stats = new HashMap<>();   // professor id -> {average, count} over ALL students
    for (Object[] row : requests.ratingStats())
      stats.put((String) row[0], new double[]{((Number) row[1]).doubleValue(), ((Number) row[2]).doubleValue()});
    Map<String, ArrayNode> busy = new HashMap<>();   // professor id -> taken "yyyy-MM-dd HH:mm" slots
    if (student)
      for (Object[] row : requests.activeSlots(LocalDate.now().minusDays(1).toString()))
        busy.computeIfAbsent((String) row[0], k -> om.createArrayNode()).add(row[1] + " " + row[2]);

    List<ObjectNode> users = new ArrayList<>();
    for (Account a : accounts.findAll()) {
      boolean self = a.id.equals(me.id);
      if (!(admin || self || ids.contains(a.id) || (student && "professor".equals(a.role)))) continue;
      ObjectNode n = (admin || self) ? profile(a) : publicView(a, confirmed.contains(a.id));
      if ("professor".equals(a.role) && !self) {
        double[] s = stats.get(a.id);
        n.put("rAvg", s == null ? 0.0 : s[0]);
        n.put("rCount", s == null ? 0 : (int) s[1]);
        ArrayNode bz = busy.get(a.id);
        if (bz != null) n.set("busy", bz);
      }
      users.add(n);
    }
    return Map.of("me", me.id, "users", users, "requests", reqs);
  }

  @PutMapping("/users/me")
  @Transactional
  public void updateMe(Authentication au, @RequestBody ObjectNode b) {
    Account a = me(au);
    for (String k : new String[]{"pw", "password", "lastSeen", "rAvg", "rCount", "busy"}) b.remove(k);
    b.put("id", a.id);
    b.put("role", a.role);

    String email = b.hasNonNull("email") ? txt(b, "email").toLowerCase() : a.email;
    checkEmail(email);
    ensureFree(email, a.id, "That email belongs to another account");
    a.email = email;
    b.put("email", email);

    if (a.role.equals("student")) {
      String sid = txt(b, "sid");
      if (sid.length() > 40) throw err(HttpStatus.BAD_REQUEST, "Student ID is too long");
      if (!sid.isEmpty()) ensureFree(sid, a.id, "That Student ID belongs to another account");
      a.sid = sid.isEmpty() ? null : sid;
    }
    if (a.role.equals("professor")) {
      String emp = txt(b, "empId");
      if (emp.length() > 40) throw err(HttpStatus.BAD_REQUEST, "Employee ID is too long");
      if (!emp.isEmpty()) ensureFree(emp, a.id, "That Employee ID belongs to another account");
      a.empId = emp.isEmpty() ? null : emp;
    }

    // The photo and resume are shown / downloaded by other people's browsers, so only data URLs are accepted.
    if (b.hasNonNull("photo") && !b.get("photo").asText().isEmpty() && !b.get("photo").asText().startsWith("data:image/")) b.remove("photo");
    JsonNode resume = b.get("resume");
    if (resume != null && !resume.isNull() && !(resume.isObject() && resume.path("data").asText("").startsWith("data:"))) b.remove("resume");

    String p = b.toString();
    if (p.length() > MAX_PROFILE_CHARS) throw err(HttpStatus.BAD_REQUEST, "Your profile is too large. Use a smaller photo or resume.");
    a.profile = p;
    accounts.save(a);
  }

  @PutMapping("/users/me/password")
  public void changePassword(Authentication au, @RequestBody ObjectNode b) {
    Account a = me(au);
    String current = b.path("current").asText(""), next = b.path("next").asText("");
    if (a.pw != null && !enc.matches(current, a.pw)) throw err(HttpStatus.BAD_REQUEST, "Current password is incorrect.");
    if (next.length() < 6) throw err(HttpStatus.BAD_REQUEST, "Use at least 6 characters.");
    a.pw = enc.encode(next);
    accounts.save(a);
  }

  /** Heartbeat so the admin can see who is online. */
  @PostMapping("/presence")
  public void presence(Authentication au) {
    Account a = me(au);
    a.lastSeen = System.currentTimeMillis();
    accounts.save(a);
  }

  @PutMapping("/admin/users/{id}")
  @Transactional
  public void adminUpdate(Authentication au, @PathVariable String id, @RequestBody ObjectNode b) {
    requireAdmin(au);
    Account a = accounts.findById(id).orElseThrow(() -> err(HttpStatus.NOT_FOUND, "Account not found"));
    if (a.role.equals("admin")) throw err(HttpStatus.BAD_REQUEST, "Admin accounts cannot be edited here");
    boolean st = a.role.equals("student");
    String name = txt(b, "name"), email = txt(b, "email").toLowerCase(), pw = b.path("password").asText("");
    String ident = txt(b, st ? "sid" : "empId"), info = txt(b, st ? "course" : "dept");
    if (name.isEmpty() || name.length() > 120 || ident.isEmpty() || ident.length() > 40)
      throw err(HttpStatus.BAD_REQUEST, "Name, ID and email are required.");
    checkEmail(email);
    if (!pw.isEmpty() && pw.length() < 6) throw err(HttpStatus.BAD_REQUEST, "Use at least 6 characters for the new password.");
    ensureFree(email, a.id, "That email or ID already belongs to another account.");
    ensureFree(ident, a.id, "That email or ID already belongs to another account.");

    ObjectNode p = json(a.profile);
    p.put("name", name);
    p.put("email", email);
    p.put(st ? "sid" : "empId", ident);
    p.put(st ? "course" : "dept", cap(info, 60));
    a.email = email;
    if (st) a.sid = ident; else a.empId = ident;
    if (!pw.isEmpty()) a.pw = enc.encode(pw);
    a.profile = p.toString();
    accounts.save(a);

    // bookings keep a copy of the person's name; keep it in step
    for (RequestRec r : st ? requests.findByStudentId(id) : requests.findByProfessorId(id)) {
      ObjectNode n = json(r.json);
      n.put(st ? "student" : "professor", name);
      r.json = n.toString();
      requests.save(r);
    }
  }

  @DeleteMapping("/users/me")
  @Transactional
  public void deleteMe(Authentication au) {
    Account a = me(au);
    if (a.role.equals("admin")) throw err(HttpStatus.BAD_REQUEST, "The admin account cannot be deleted here");
    requests.deleteByStudentIdOrProfessorId(a.id, a.id);
    accounts.delete(a);
  }

  @DeleteMapping("/users/{id}")
  @Transactional
  public void deleteUser(Authentication au, @PathVariable String id) {
    requireAdmin(au);
    Account t = accounts.findById(id).orElseThrow(() -> err(HttpStatus.NOT_FOUND, "Account not found"));
    if (t.role.equals("admin")) throw err(HttpStatus.BAD_REQUEST, "Admin accounts cannot be deleted");
    requests.deleteByStudentIdOrProfessorId(id, id);
    accounts.delete(t);
  }

  // ------------------------------------------------------------------ bookings

  /** Who may move a booking from one status to another (admins are not restricted). */
  private boolean allowed(String role, String from, String to) {
    if (role.equals("student"))
      return (from.equals("pending") && to.equals("cancelled")) || (from.equals("confirmed") && to.equals("cancel_requested"));
    if (role.equals("professor")) {
      if (from.equals("pending")) return to.equals("confirmed") || to.equals("declined") || to.equals("rescheduled");
      if (from.equals("cancel_requested")) return to.equals("cancelled") || to.equals("confirmed");
      return from.equals("confirmed") && to.equals("cancelled");
    }
    return false;
  }

  private boolean slotTaken(String professorId, String day, String time, String exceptId) {
    for (RequestRec r : requests.findSlotConflicts(professorId, day, time, ACTIVE)) {
      if (!r.id.equals(exceptId)) return true;
    }
    return false;
  }

  private String newRef() {
    String base = "R3q-" + LocalDateTime.now().format(REF_FMT) + "-";
    long n = requests.count() + 1;
    String ref;
    do {
      ref = base + String.format("%04d", n++);
    } while (requests.existsByRef(ref));
    return ref;
  }

  /** Copies the JSON into the record and refreshes the helper columns. */
  private void sync(RequestRec r, ObjectNode n) {
    r.json = n.toString();
    r.ref = n.path("ref").asText();
    r.status = n.path("status").asText();
    r.examDay = n.path("day").asText(null);
    r.examTime = n.path("time").asText(null);
    r.rating = n.hasNonNull("rating") ? Integer.valueOf(n.get("rating").asInt()) : null;
  }

  private void copyEvents(JsonNode from, ObjectNode to) {
    JsonNode e = from.get("events");
    if (e != null && e.isArray() && e.size() <= 100) to.set("events", e);
  }

  /**
   * Creates a booking (students only, status "pending") or updates one.
   * An update can only change what the caller's role may change; the day, time, subject and people never change.
   * Returns the saved booking, including the reference number chosen by the server.
   */
  @PutMapping("/requests/{id}")
  @Transactional
  public ObjectNode putRequest(Authentication au, @PathVariable String id, @RequestBody ObjectNode b) {
    Account me = me(au);
    boolean admin = me.role.equals("admin"), student = me.role.equals("student"), prof = me.role.equals("professor");
    RequestRec old = requests.findById(id).orElse(null);
    if (old == null) return createRequest(me, student, id, b);

    boolean owner = (student && me.id.equals(old.studentId)) || (prof && me.id.equals(old.professorId));
    if (!admin && !owner) throw err(HttpStatus.FORBIDDEN, "Not allowed");

    ObjectNode out = json(old.json);
    String before = out.path("status").asText(), after = b.path("status").asText(before);
    if (!STATUSES.contains(after)) throw err(HttpStatus.BAD_REQUEST, "Unknown status");
    if (!after.equals(before) && !admin && !allowed(me.role, before, after))
      throw err(HttpStatus.FORBIDDEN, "That change is not allowed right now. Refresh and try again.");
    out.put("status", after);

    if (student) {
      copyEvents(b, out);
      if (b.hasNonNull("cancelRef")) out.put("cancelRef", cap(b.get("cancelRef").asText(), 60));
      JsonNode rn = b.get("rating");
      boolean same = rn != null && out.hasNonNull("rating") && out.get("rating").asInt() == rn.asInt();
      if (rn != null && !rn.isNull() && !same) {
        int rt = rn.asInt(0);
        if (rt < 1 || rt > 5 || out.hasNonNull("rating") || !before.equals("confirmed"))
          throw err(HttpStatus.BAD_REQUEST, "You can rate a confirmed session once, from 1 to 5 stars.");
        out.put("rating", rt);
      }
    } else if (prof) {
      copyEvents(b, out);
      for (String k : PROF_FIELDS) {
        if (!b.has(k)) continue;
        if (b.get(k).isNull()) out.remove(k); else out.put(k, cap(b.get(k).asText(), 1000));
      }
    }
    sync(old, out);
    requests.save(old);
    return out;
  }

  private ObjectNode createRequest(Account me, boolean student, String id, ObjectNode b) {
    if (!student) throw err(HttpStatus.FORBIDDEN, "Only students can create bookings");
    if (!REQ_ID.matcher(id).matches()) throw err(HttpStatus.BAD_REQUEST, "Invalid booking id");
    if (!me.id.equals(txt(b, "studentId"))) throw err(HttpStatus.FORBIDDEN, "Not allowed");
    if (!"pending".equals(txt(b, "status"))) throw err(HttpStatus.BAD_REQUEST, "New bookings start as pending");

    String pid = txt(b, "professorId");
    Account pr = accounts.findById(pid).filter(x -> "professor".equals(x.role))
        .orElseThrow(() -> err(HttpStatus.BAD_REQUEST, "Unknown professor"));
    ObjectNode pp = json(pr.profile);
    if (!pp.path("done").asBoolean(false)) throw err(HttpStatus.BAD_REQUEST, "This professor has not finished setting up yet");

    String subject = txt(b, "subject"), day = txt(b, "day"), time = txt(b, "time");
    if (subject.isEmpty() || !DAY.matcher(day).matches() || !TIME.matcher(time).matches())
      throw err(HttpStatus.BAD_REQUEST, "Pick a subject, a date and a time");
    LocalDate d;
    try {
      d = LocalDate.parse(day);
    } catch (Exception e) {
      throw err(HttpStatus.BAD_REQUEST, "Invalid date");
    }
    if (d.isBefore(LocalDate.now().minusDays(1))) throw err(HttpStatus.BAD_REQUEST, "The exam date is in the past");
    boolean teaches = false;
    for (JsonNode s : pp.path("subjects")) {
      if (subject.equals(s.asText())) teaches = true;
    }
    if (!teaches) throw err(HttpStatus.BAD_REQUEST, "This professor does not teach that subject");
    if (slotTaken(pid, day, time, id)) throw err(HttpStatus.CONFLICT, "That time slot was just taken. Please pick another time.");

    ObjectNode out = om.createObjectNode();
    out.put("id", id);
    out.put("studentId", me.id);
    out.put("student", json(me.profile).path("name").asText(""));
    out.put("professorId", pid);
    out.put("professor", pp.path("name").asText(""));
    out.put("subject", subject);
    out.put("day", day);
    out.put("time", time);
    out.put("msg", cap(txt(b, "msg"), 1000));
    out.put("status", "pending");
    out.put("ref", newRef());
    out.put("at", System.currentTimeMillis());
    copyEvents(b, out);

    RequestRec r = new RequestRec();
    r.id = id;
    r.studentId = me.id;
    r.professorId = pid;
    sync(r, out);
    requests.save(r);
    return out;
  }

  /** Only admins delete booking records; students and professors change the status instead. */
  @DeleteMapping("/requests/{id}")
  public void deleteRequest(Authentication au, @PathVariable String id) {
    requireAdmin(au);
    requests.findById(id).ifPresent(requests::delete);
  }
}
