-- Seed data (safe to re-run: MERGE = insert-or-update)

MERGE INTO subjects (name, description) KEY(name) VALUES
('Programming','Java, web, algorithms'),('Databases','SQL and design'),
('Mathematics','Algebra, calculus'),('Physics','Mechanics and more'),
('English','Writing and literature'),('Accounting','Basics to advanced'),
('Networking','Cisco and security'),('Statistics','Data and probability');

-- Demo accounts (passwords are BCrypt hashes of: student123 / prof123 / admin123)
MERGE INTO users (id, role, name, email, password_hash, setup_done, student_id, course, hours) KEY(id) VALUES
('u-student','student','Demo Student','student@catc.edu','$2a$10$UYuo4DXzuXqoJB33vFII6.1O7y.RcP.nDEt4/P/2NsuUQTnWTnD2e',TRUE,'2024-0001','BSIT-3',5);

MERGE INTO users (id, role, name, email, password_hash, setup_done, emp_id, dept, bio, exp, status, avail_from, avail_to, phone, contact_email, country) KEY(id) VALUES
('u-prof','professor','Demo Professor','prof@catc.edu','$2a$10$pZRwPo4EYn942fn8Fy0pYODZYmJZruE.HfslCP.rk8S3wlsxNohN6',TRUE,'E-001','IT','Programming and database make-up exams.','4 yrs','GREEN','16:00','20:00','0917 000 0000','prof@catc.edu','Philippines');

MERGE INTO users (id, role, name, email, password_hash, setup_done) KEY(id) VALUES
('u-admin','admin','Administrator','admin@catc.edu','$2a$10$hSYGc4l6uKrQmEWp8Gnm9.v5A5w.vzuAohLV/lYhv.I8qNgx0e.k2',TRUE);

MERGE INTO user_subjects (user_id, subject) KEY(user_id, subject) VALUES
('u-student','Programming'),('u-student','Databases'),
('u-prof','Programming'),('u-prof','Databases');

MERGE INTO user_avail_days (user_id, weekday) KEY(user_id, weekday) VALUES
('u-prof','Mon'),('u-prof','Tue'),('u-prof','Wed'),('u-prof','Thu'),('u-prof','Fri');

MERGE INTO sample_professors KEY(id) VALUES
('s1','Maria Santos','Arts & Sciences','GREEN','Handles make-up exams for math subjects.','5 yrs','Mon,Wed,Fri','09:00','15:00',4.8,24,'0917 000 0001','Philippines',29,'Mathematics,Statistics'),
('s2','James Reyes','IT','YELLOW','Programming and database exams every Tue/Thu.','4 yrs','Tue,Thu','13:00','17:00',4.9,31,'0917 000 0002','Philippines',27,'Programming,Databases'),
('s3','Angela Cruz','Education','RED','Writing exams by appointment.','8 yrs','Mon,Tue,Thu','15:00','18:00',4.7,52,'0917 000 0003','Philippines',34,'English'),
('s4','Paolo Dizon','Engineering','GREEN','Physics lab and lecture make-up exams.','3 yrs','Sat,Sun','09:00','15:00',4.6,12,'0917 000 0004','Philippines',24,'Physics'),
('s5','Liza Ramos','Business','GREEN','Business and networking exams.','6 yrs','Wed,Fri','10:00','16:00',4.8,19,'0917 000 0005','Philippines',38,'Accounting,Networking');

-- One sample booking so the tables are not empty
MERGE INTO requests (id, ref, student_id, student_name, professor_id, professor_name, subject, exam_day, exam_time, msg, status, created_at) KEY(id) VALUES
('r1','R3q-202611220930-0001','u-student','Demo Student','u-prof','Demo Professor','Databases',DATE '2026-12-14','16:00','Missed the midterm.','pending',1795339800000);

MERGE INTO request_events (id, request_id, type, to_role, at, msg) KEY(id) VALUES
(1,'r1','requested','professor',1795339800000,'Demo Student requested Databases on 2026-12-14 at 4:00 PM.');
