-- CATC-Queue schema for H2 (works in MODE=MySQL or default mode)
-- Designed from the fields used in frontend/js (users, requests, events, activity log)

CREATE TABLE IF NOT EXISTS subjects (
    name        VARCHAR(60)  PRIMARY KEY,
    description VARCHAR(120)
);

CREATE TABLE IF NOT EXISTS users (
    id             VARCHAR(40)  PRIMARY KEY,           -- e.g. 'u1700000000000' or 's1'
    role           VARCHAR(10)  NOT NULL CHECK (role IN ('student','professor','admin')),
    name           VARCHAR(120) NOT NULL,
    email          VARCHAR(160) NOT NULL UNIQUE,
    password_hash  VARCHAR(100),                       -- BCrypt; NULL for social sign-in
    provider       VARCHAR(20),                        -- 'google' / 'facebook' / NULL
    setup_done     BOOLEAN      DEFAULT FALSE,         -- frontend "done"
    photo          CLOB,                               -- data URL
    phone          VARCHAR(40),
    contact_email  VARCHAR(160),                       -- frontend "cemail"
    country        VARCHAR(60),
    age            INT CHECK (age IS NULL OR (age BETWEEN 10 AND 100)),
    -- student fields
    student_id     VARCHAR(40)  UNIQUE,                -- "sid"
    course         VARCHAR(60),
    hours          INT,
    -- professor fields
    emp_id         VARCHAR(40)  UNIQUE,
    dept           VARCHAR(60),
    bio            VARCHAR(1000),
    exp            VARCHAR(40),
    status         VARCHAR(10)  CHECK (status IS NULL OR status IN ('GREEN','YELLOW','RED')),
    avail_from     VARCHAR(5),                         -- 'HH:mm'
    avail_to       VARCHAR(5),
    resume_name    VARCHAR(255),
    resume_data    CLOB,
    -- privacy (professor)
    priv_show_photo     BOOLEAN DEFAULT TRUE,
    priv_share_contact  BOOLEAN DEFAULT TRUE,
    priv_listed         BOOLEAN DEFAULT TRUE,
    priv_show_resume    BOOLEAN DEFAULT TRUE,
    -- misc
    last_seen      BIGINT,                             -- epoch ms (presence)
    notif_seen     BIGINT,                             -- epoch ms
    theme_mode     VARCHAR(20) DEFAULT 'default',
    text_size      VARCHAR(2)  DEFAULT 'm',
    created_at     TIMESTAMP   DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS user_subjects (
    user_id  VARCHAR(40) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    subject  VARCHAR(60) NOT NULL REFERENCES subjects(name),
    PRIMARY KEY (user_id, subject)
);

CREATE TABLE IF NOT EXISTS user_avail_days (
    user_id  VARCHAR(40) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    weekday  VARCHAR(3)  NOT NULL CHECK (weekday IN ('Mon','Tue','Wed','Thu','Fri','Sat','Sun')),
    PRIMARY KEY (user_id, weekday)
);

CREATE TABLE IF NOT EXISTS requests (
    id            VARCHAR(40)  PRIMARY KEY,            -- e.g. 'r1700000000000'
    ref           VARCHAR(40)  NOT NULL UNIQUE,        -- R3q-yyyymmddhhmm-0001
    student_id    VARCHAR(40)  NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    student_name  VARCHAR(120),
    professor_id  VARCHAR(40)  NOT NULL,               -- no FK: sample professors (s1..s5) are not users
    professor_name VARCHAR(120),
    subject       VARCHAR(60)  NOT NULL,
    exam_day      DATE         NOT NULL,
    exam_time     VARCHAR(5)   NOT NULL,               -- 'HH:mm'
    msg           VARCHAR(1000),
    status        VARCHAR(20)  NOT NULL CHECK (status IN
                  ('pending','confirmed','declined','cancelled','cancel_requested','rescheduled')),
    cancel_ref    VARCHAR(40),
    accept_ref    VARCHAR(40),
    decline_ref   VARCHAR(40),
    room          VARCHAR(60),
    campus        VARCHAR(60),
    reply         VARCHAR(1000),
    rating        INT CHECK (rating IS NULL OR (rating BETWEEN 1 AND 5)),
    created_at    BIGINT       NOT NULL                -- epoch ms ("at")
);
CREATE INDEX IF NOT EXISTS idx_req_student   ON requests(student_id);
CREATE INDEX IF NOT EXISTS idx_req_professor ON requests(professor_id);
CREATE INDEX IF NOT EXISTS idx_req_slot      ON requests(professor_id, exam_day, exam_time);

CREATE TABLE IF NOT EXISTS request_events (            -- notifications (r.events)
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id  VARCHAR(40) NOT NULL REFERENCES requests(id) ON DELETE CASCADE,
    type        VARCHAR(20) NOT NULL,                  -- requested, accepted, declined, cancelled, ...
    to_role     VARCHAR(10) NOT NULL CHECK (to_role IN ('student','professor')),
    at          BIGINT      NOT NULL,
    msg         VARCHAR(500)
);

CREATE TABLE IF NOT EXISTS activity_log (              -- u.log
    id       BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id  VARCHAR(40) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    at       BIGINT      NOT NULL,
    text     VARCHAR(255)
);

CREATE TABLE IF NOT EXISTS sample_professors (         -- the SEED list from seedProfessors.js
    id VARCHAR(10) PRIMARY KEY, name VARCHAR(120), dept VARCHAR(60), status VARCHAR(10),
    bio VARCHAR(500), exp VARCHAR(20), avail_days VARCHAR(40), avail_from VARCHAR(5), avail_to VARCHAR(5),
    rating DECIMAL(2,1), rating_count INT, phone VARCHAR(40), country VARCHAR(60), age INT, subjects VARCHAR(200)
);
