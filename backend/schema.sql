-- Run only in the new group8_library application database.
-- Initialize once. Existing tables cause an error and are not overwritten.
CREATE TABLE book (
    book_id BIGSERIAL PRIMARY KEY,
    isbn VARCHAR(32) NOT NULL UNIQUE,
    title VARCHAR(160) NOT NULL,
    author VARCHAR(100) NOT NULL,
    total_copies INTEGER NOT NULL CHECK(total_copies >= 0),
    available_copies INTEGER NOT NULL,
    CONSTRAINT ck_book_inventory CHECK(available_copies >= 0 AND available_copies <= total_copies)
);
CREATE TABLE reader (
    reader_id BIGSERIAL PRIMARY KEY,
    student_no VARCHAR(24) NOT NULL UNIQUE,
    name VARCHAR(80) NOT NULL,
    phone VARCHAR(32),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE loan (
    loan_id BIGSERIAL PRIMARY KEY,
    book_id BIGINT NOT NULL REFERENCES book(book_id),
    reader_id BIGINT NOT NULL REFERENCES reader(reader_id),
    borrowed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    due_at TIMESTAMP NOT NULL,
    returned_at TIMESTAMP,
    CONSTRAINT ck_loan_dates CHECK(due_at >= borrowed_at AND (returned_at IS NULL OR returned_at >= borrowed_at))
);
CREATE TABLE operation_log (
    log_id BIGSERIAL PRIMARY KEY,
    action VARCHAR(16) NOT NULL CHECK(action IN ('BORROW','RETURN')),
    loan_id BIGINT NOT NULL REFERENCES loan(loan_id),
    occurred_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    detail VARCHAR(200)
);
CREATE INDEX idx_loan_reader ON loan(reader_id,returned_at);
CREATE INDEX idx_loan_book ON loan(book_id,returned_at);
CREATE INDEX idx_loan_due ON loan(due_at);
CREATE VIEW library_summary AS
SELECT (SELECT COUNT(*) FROM book) AS book_titles,
       (SELECT COALESCE(SUM(total_copies),0) FROM book) AS total_copies,
       (SELECT COALESCE(SUM(available_copies),0) FROM book) AS available_copies,
       (SELECT COUNT(*) FROM reader) AS readers,
       (SELECT COUNT(*) FROM loan WHERE returned_at IS NULL) AS active_loans,
       (SELECT COUNT(*) FROM loan WHERE returned_at IS NULL AND due_at < CURRENT_TIMESTAMP) AS overdue_loans;
CREATE VIEW loan_details AS
SELECT l.loan_id,l.book_id,b.title,l.reader_id,r.student_no,r.name,
       l.borrowed_at,l.due_at,l.returned_at
FROM loan l JOIN book b ON b.book_id=l.book_id JOIN reader r ON r.reader_id=l.reader_id;

