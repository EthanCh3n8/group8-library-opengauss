import java.sql.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** JDBC transaction implementation for the group 8 library application. */
public final class LibraryStore {
    private final String url;
    private final String user;
    private final String password;

    public LibraryStore(String url, String user, String password) {
        this.url = url;
        this.user = user;
        this.password = password;
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(url, user, password);
    }

    private static void positive(long value) {
        if (value <= 0) throw new IllegalArgumentException("ID must be positive");
    }

    private static void log(Connection c, String action, long id) throws SQLException {
        try (PreparedStatement s = c.prepareStatement(
                "INSERT INTO operation_log(action,loan_id,detail) VALUES(?,?,?)")) {
            s.setString(1, action);
            s.setLong(2, id);
            s.setString(3, "Library transaction");
            s.executeUpdate();
        }
    }

    private static void rollback(Connection c, Exception original) {
        try {
            c.rollback();
        } catch (SQLException failure) {
            original.addSuppressed(failure);
        }
    }

    public long borrow(long readerId, long bookId) throws SQLException {
        positive(readerId);
        positive(bookId);
        try (Connection c = connect()) {
            c.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            c.setAutoCommit(false);
            try {
                // Serializes borrowing requests made for the same reader.
                try (PreparedStatement s = c.prepareStatement(
                        "SELECT reader_id FROM reader WHERE reader_id=? FOR UPDATE")) {
                    s.setLong(1, readerId);
                    try (ResultSet r = s.executeQuery()) {
                        if (!r.next()) throw new SQLException("Reader does not exist", "P0001");
                    }
                }
                // Serializes requests competing for the same remaining inventory.
                try (PreparedStatement s = c.prepareStatement(
                        "SELECT available_copies FROM book WHERE book_id=? FOR UPDATE")) {
                    s.setLong(1, bookId);
                    try (ResultSet r = s.executeQuery()) {
                        if (!r.next()) throw new SQLException("Book does not exist", "P0001");
                        if (r.getInt(1) < 1) throw new SQLException("No available copies", "P0001");
                    }
                }
                try (PreparedStatement s = c.prepareStatement(
                        "SELECT count(*) FROM loan WHERE reader_id=? AND book_id=? AND returned_at IS NULL")) {
                    s.setLong(1, readerId);
                    s.setLong(2, bookId);
                    try (ResultSet r = s.executeQuery()) {
                        r.next();
                        if (r.getInt(1) != 0) throw new SQLException("Reader already has this book", "P0001");
                    }
                }
                long loanId;
                try (PreparedStatement s = c.prepareStatement(
                        "INSERT INTO loan(reader_id,book_id,due_at) VALUES(?,?,?) RETURNING loan_id")) {
                    s.setLong(1, readerId);
                    s.setLong(2, bookId);
                    s.setTimestamp(3, Timestamp.from(Instant.now().plus(14, ChronoUnit.DAYS)));
                    try (ResultSet r = s.executeQuery()) {
                        if (!r.next()) throw new SQLException("Loan ID was not returned");
                        loanId = r.getLong(1);
                    }
                }
                try (PreparedStatement s = c.prepareStatement(
                        "UPDATE book SET available_copies=available_copies-1 WHERE book_id=? AND available_copies>0")) {
                    s.setLong(1, bookId);
                    if (s.executeUpdate() != 1) throw new SQLException("Inventory changed", "P0001");
                }
                log(c, "BORROW", loanId);
                c.commit();
                return loanId;
            } catch (SQLException | RuntimeException failure) {
                rollback(c, failure);
                throw failure;
            }
        }
    }

    public void returnBook(long loanId) throws SQLException {
        positive(loanId);
        try (Connection c = connect()) {
            c.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            c.setAutoCommit(false);
            try {
                long bookId;
                try (PreparedStatement s = c.prepareStatement(
                        "SELECT book_id,returned_at FROM loan WHERE loan_id=? FOR UPDATE")) {
                    s.setLong(1, loanId);
                    try (ResultSet r = s.executeQuery()) {
                        if (!r.next()) throw new SQLException("Loan does not exist", "P0001");
                        bookId = r.getLong(1);
                        if (r.getTimestamp(2) != null)
                            throw new SQLException("Loan has already been returned", "P0001");
                    }
                }
                try (PreparedStatement s = c.prepareStatement(
                        "UPDATE loan SET returned_at=CURRENT_TIMESTAMP WHERE loan_id=? AND returned_at IS NULL")) {
                    s.setLong(1, loanId);
                    if (s.executeUpdate() != 1) throw new SQLException("Return state changed", "P0001");
                }
                try (PreparedStatement s = c.prepareStatement(
                        "UPDATE book SET available_copies=available_copies+1 WHERE book_id=? AND available_copies<total_copies")) {
                    s.setLong(1, bookId);
                    if (s.executeUpdate() != 1)
                        throw new SQLException("Inventory inconsistency", "P0001");
                }
                log(c, "RETURN", loanId);
                c.commit();
            } catch (SQLException | RuntimeException failure) {
                rollback(c, failure);
                throw failure;
            }
        }
    }
}

