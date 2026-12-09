# CATC-Queue: full review report

## 1. Summary

**The backend could not start, and the frontend could not have worked with it.** Three separate problems each stopped it:

1. Two complete backends in one app (`com.catc.queue` and `com.catc.queue.v2`) with classes of the same name. Spring refuses to start (duplicate beans and duplicate JPA entity names).
2. The H2 setup was half done. `schema.sql` created tables (`users`, `requests` with other columns) that no Java class mapped, while `ddl-auto=none` stopped Hibernate from creating the ones the code needed (`accounts`, and `requests` with a `json` column).
3. The frontend only speaks the **v1** API, and v2 is a different design the frontend never calls.

After the fixes: one backend, on H2, with the exact API the frontend uses, plus the endpoints the frontend was calling that did not exist.

## 2. How I checked it (and what I could not)

| Check | Result |
|---|---|
| Read every backend and frontend source file | done |
| Every frontend JS file syntax-checked, CSS braces balanced | pass |
| Your old `schema.sql` + `data.sql` run in real H2 2.2; demo bcrypt hashes verified | valid SQL, hashes correct |
| New backend compiled (Java 21, real Jackson) against stand-ins for Spring/JPA | pass |
| 51 scenario tests of the new controller logic (booking rules, permissions, privacy) | 51/51 pass |
| Table layout, constraints, my queries and a 2.9 MB profile run in real H2 | pass |
| Real frontend in Chromium against the real controller code over HTTP: 25 journeys (book, confirm, rate, double-booking, password change, admin edit, refresh, theme, server-down) | 25/25, 0 browser errors |
| Frontend in browser-only demo mode | 4/4 |
| **Full `mvn spring-boot:run` with real Spring/Hibernate** | **NOT run.** This environment cannot reach Maven Central. Spring wiring, Hibernate DDL generation and the JPQL queries are reviewed but not executed. Run it once (section 6) and tell me about any startup error. |

## 3. Problems found and fixed

### Backend: would not start

| # | Problem | Fix |
|---|---|---|
| B1 | `v2` package duplicates `AdminSeeder`, `CatcSecurityConfig`, `RequestRepository`, entities `Account`, `RequestRec` (same entity name, same tables) → `ConflictingBeanDefinitionException` / duplicate entity | Moved `v2` to `backend/_archive/v2-unused-parallel-backend/` (not compiled, not deleted) |
| B2 | `schema.sql`/`data.sql` match no entity; `ddl-auto=none` | Hibernate now creates and updates the tables; SQL scripts archived; `spring.sql.init.mode=never` |
| B3 | Orphan files: `RegisterRequestDTO`, `BookingRequestDTO` (used nowhere), `lombok` dependency (unused) | DTOs archived, lombok removed |

### Backend: missing endpoints the frontend calls

| # | Missing | Effect before | Fix |
|---|---|---|---|
| M1 | `POST /api/presence` | Admin "Online/Offline" never worked | Added (`last_seen` column) |
| M2 | `PUT /api/admin/users/{id}` | Admin "Edit account" always failed | Added (also keeps names inside bookings in step) |
| M3 | Password change | UI said "Password updated" but **nothing changed** on the server | `PUT /api/users/me/password` added; checks the current password; frontend updated |
| M4 | Error messages | Spring hides error text by default, so the user never saw "That email already has an account" | Every error returns `{"message": ...}` |

### Backend: security and correctness

| # | Severity | Problem | Fix |
|---|---|---|---|
| S1 | **High** | H2 console open to everyone, user `sa`, empty password, CSRF and frame protection off | Console off by default; only in `dev` profile; frames `sameOrigin` |
| S2 | **High** | **Privacy only enforced in the browser.** Every student received every professor's phone, contact email, photo and resume through `/api/data`, ignoring the professor's privacy switches. Professors received students' activity logs. Login emails leaked | Server now filters: phone/contact email only after a *confirmed* booking *and* if the owner allows; photo/resume honour the switches; login email, activity log, presence never shared |
| S3 | **High** | **Stored XSS:** a user could save `photo` = `x" onerror="alert(1)` and it ran in every viewer's browser (avatar `src` was not escaped) | Server accepts only `data:image/...` photos and `data:` resumes; frontend escapes the value; `escapeHtml` now escapes `'` too |
| S4 | **High** | Any booking could be rewritten by its owner: a student could change the exam day/subject, rate without a session, or set status freely (e.g. confirm their own); a professor could revert a cancelled booking | Status changes follow a rule table; students can change only cancel/rating/events; professors only room/campus/reply/refs/events; the day, time, subject and people can never change |
| S5 | **High** | Bookings were not validated: unknown professor, past dates, subjects the professor does not teach, bad time format | All validated on the server |
| S6 | **High** | **Double booking:** a student's browser only knows their own bookings, so two students could take the same slot | Server rejects with 409; students also receive the list of taken slots so the time is not offered |
| S7 | Medium | Duplicate booking reference numbers: the reference was built from the student's own count, so two students could collide, and the server silently replaced it, so the number the student gave the professor did not match | Server creates the reference and returns it; the dialog shows the server's number |
| S8 | Medium | Mass assignment on sign-up/profile (any JSON field stored); `pw`, `lastSeen` accepted from client | Sign-up stores only known fields; server-owned fields removed on save |
| S9 | Medium | Student ID could equal another person's email/Employee ID → login crashed with 500 for both | Uniqueness checked across email, Student ID and Employee ID |
| S10 | Medium | Any student/professor could delete booking records; the admin could delete the admin account | Only admin deletes bookings; admin accounts cannot be deleted |
| S11 | Medium | Rating averages: students only saw their own ratings, so each professor's average was wrong | Server sends average and count over all students |
| S12 | Low | CORS fixed to `127.0.0.1:5500`; deployed frontend would be blocked | `catc.cors.origins` setting |
| S13 | Low | Ids from `System.nanoTime()` | Random UUID |

### Frontend

| # | Problem | Fix |
|---|---|---|
| F1 | Refresh logged the user out in API mode | Login kept in `sessionStorage` for the tab (cleared on logout/close) |
| F2 | Theme and text size were lost on refresh in API mode | Saved per device |
| F3 | Booking date limit used UTC date (wrong 00:00-08:00 in the Philippines); today's past hours were offered | Local date; past times hidden |
| F4 | "Request sent" appeared before the server answered | Dialog waits for the server and shows its error (for example "slot just taken") |
| F5 | Booking id `"r"+Date.now()` could collide | Random suffix |
| F6 | `btoa()` crashed on passwords with accents/symbols | UTF-8 encoding |
| F7 | Server down gave "Failed to fetch" / JSON parse errors | "Cannot reach the server. Check that the backend is running." |
| F8 | Account deletion ignored server failure and still logged out | Waits for the server, shows error |
| F9 | Student phone shown to professor on pending requests, against the stated rule | Only after confirmation |
| F10 | `API_BASE` was `""`, so the app never used the backend | Now `http://localhost:8080` (set `""` for demo mode) |
| F11 | Help text said data stays in the browser | Correct text per mode |

## 4. Found but NOT changed (your decision)

| Item | Why it matters / suggestion |
|---|---|
| No login rate limiting | Passwords can be guessed. Add Bucket4j or a failed-attempt counter |
| Login sent as HTTP Basic on every request | Works, but use HTTPS only. Later: session cookie or JWT |
| `/api/data` sends everything each poll (photos, resumes up to ~2 MB each, every 30 s) | Fine for a demo; for real use, split resume/photo into their own endpoints |
| Whole profile/booking stored as JSON text | Simple and matches the frontend. Cannot search/report on profile fields in SQL |
| The professor's availability (days/hours) is checked only in the browser | Add a server check if professors must be protected from edited requests |
| Notification `events` are written by the client | A user could forge a message shown to the other person. Create events on the server |
| Social login code (`SOCIAL_HTML`, `openSocialDialog`, `startGoogleSignIn`, Google script) is never shown or loaded | Dead code; remove, or build real OAuth on the server |
| Demo password hash in browser-only mode is a weak 32-bit hash | Demo mode is not secure by design. (The demo-credentials hint on the login page has been removed.) |
| Polling re-renders the home page every 30 s and can drop focus while typing in the search box | Only re-render if data changed |
| No automated tests in the project | I tested outside it; I can turn those scenarios into JUnit tests if you want |
| No password reset / email verification | Needs an email service |

## 5. Changed / new files

Backend: `pom.xml`, `application.properties`, **new** `application-dev.properties`, `Account`, `RequestRec`, both repositories, `SecurityConfig`, `DataSeeder`, `DataController` (rewritten), **new** `README-H2.md`, `.gitignore`.
Frontend: `constants.js`, `api.js`, `store.js`, `dom.js`, `avatar.js`, `navbar.js`, `professors.js`, `bookingDialog.js`, `settings.js`, `progress.js`, `viewProfile.js`, `help.js`.

## 6. First run

```bash
cd backend && mvn spring-boot:run -Dspring-boot.run.profiles=dev     # dev = H2 console on
```
Then open `frontend/index.html` with VS Code Live Server and log in as `student@catc.edu` / `student123`.
If you ever want the old design back, everything I removed is in `backend/_archive/`.
