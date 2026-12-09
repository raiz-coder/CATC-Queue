# H2 database: how it works in this project

H2 is a database written in Java that runs **inside your Spring Boot app**. You install nothing.
Your data is stored in one file and survives restarts.

## What is already set up for you

| What | Where |
|---|---|
| H2 library | `pom.xml` (`com.h2database:h2`) |
| Connection settings | `src/main/resources/application.properties` |
| Tables | Created automatically by Hibernate (`spring.jpa.hibernate.ddl-auto=update`) |
| Demo accounts | `DataSeeder.java` (only when the database is empty) |
| Data file | `backend/data/catcqueue.mv.db` (created on first start, ignored by git) |

Tables: **`accounts`** (students, professors, admin: login, password hash, profile JSON) and
**`requests`** (bookings: JSON plus real columns `status`, `exam_day`, `exam_time`, `rating`).

## Run it

Requirements: Java 17+ and Maven.

```bash
cd backend
mvn spring-boot:run
```

Start the frontend with VS Code "Live Server" (it uses port 5500, already allowed by CORS).
Log in with the demo accounts (they exist only the first time the database is created):

| Role | Login | Password |
|---|---|---|
| Admin | admin@catc.edu | admin123 |
| Student | student@catc.edu (or 2024-0001) | student123 |
| Professor | prof@catc.edu (or E-001) | prof123 |

## Look inside the database (H2 console)

The web console is **off by default** (it has no login of its own, so it must never be public).
Turn it on for development only:

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

Open http://localhost:8080/h2-console and enter exactly:

| Field | Value |
|---|---|
| Driver Class | `org.h2.Driver` |
| JDBC URL | `jdbc:h2:file:./data/catcqueue` |
| User Name | `sa` |
| Password | *(empty)* |

Then try `SELECT id, email, role FROM accounts;` or `SELECT ref, status, exam_day, exam_time FROM requests;`

> Start the app from the `backend` folder. The path `./data` is relative to where you start it.

## Everyday tasks

| Task | How |
|---|---|
| Start with a clean database | Stop the app, delete the `backend/data` folder, start again |
| Back up | Stop the app, copy `backend/data/catcqueue.mv.db` |
| Restore | Stop the app, put the backup file back in `backend/data` |
| Use a temporary database (tests) | `spring.datasource.url=jdbc:h2:mem:catc;DB_CLOSE_DELAY=-1` |
| Password-protect the file | Set it when the file is **first created**: `CATC_DB_PASSWORD=yourpass mvn spring-boot:run` (an existing file keeps its old password) |
| No demo accounts | `catc.seed.demo=false` in `application.properties` (then create accounts by registering) |

## Common errors

* **"Database may be already in use"**: another program (an IDE database tool, a second copy of the app) has the file open. Close it. Do not add `AUTO_SERVER=TRUE`; it opens a network port.
* **"Table ... not found"**: the app was started with an old `schema.sql`/`ddl-auto=none`. Use the files in this project.
* **Browser says "Failed to fetch" / CORS error**: add your frontend URL to `catc.cors.origins`.

## Going to production

1. `catc.seed.demo=false`, or change the demo passwords right after first start.
2. Keep the H2 console off (do not use the `dev` profile). Do not expose port 8080 without HTTPS.
3. Keep `backend/data` on a disk that persists (a Docker volume, not the container's own disk).
4. H2 is fine for one server and a few hundred users. For more users or several servers, move to MySQL or PostgreSQL:
   add the driver to `pom.xml` and change only the three `spring.datasource.*` lines. The code does not change.

## Where the old "normalized" schema went

`_archive/sql-normalized-schema/` holds your original `schema.sql` and `data.sql`. They are valid H2 (I ran them),
but they describe a different design (`users`, `subjects`, `activity_log`...) that no Java class used, and Spring ran them at startup next to
`ddl-auto=none`, which made the app fail. If you later want that fully normalized design, it needs new entities and a
rewritten controller. It is a bigger project, not a switch.
