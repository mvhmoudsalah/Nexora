package social_network.database;

import java.net.URI;
import java.net.URISyntaxException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.Date;

/** Small JDBC helpers shared by all model classes. Uses ConnectDB.getConnection(). */
public final class Sql {
    private Sql() {}

    @FunctionalInterface
    public interface Work<T> {
        T run(Connection c) throws SQLException;
    }

    /** Runs the work in one transaction, rolls back on any error, and always restores autoCommit. */
    public static <T> T inTransaction(Work<T> work) throws SQLException {
        try (Connection c = ConnectDB.getConnection()) {
            boolean old = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                T result = work.run(c);
                c.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(old);
            }
        }
    }

    public static boolean isDuplicate(SQLException e) { return e.getErrorCode() == 1062; }

    public static boolean isForeignKeyError(SQLException e) { return e.getErrorCode() == 1452; }

    /**
     * Turns known database errors into clear runtime exceptions.
     * Usage: catch (SQLException e) { throw Sql.translate(e); }
     */
    public static SQLException translate(SQLException e) {
        if (isDuplicate(e)) {
            throw new DuplicateEntryException("This item already exists.", e);
        }
        if (isForeignKeyError(e)) {
            throw new IllegalArgumentException("A referenced user, post or comment does not exist.", e);
        }
        if ("45000".equals(e.getSQLState())) {      // SIGNAL from our triggers
            throw new IllegalArgumentException(e.getMessage(), e);
        }
        return e;
    }

    public static int generatedId(PreparedStatement ps) throws SQLException {
        try (ResultSet k = ps.getGeneratedKeys()) {
            if (k.next()) {
                return k.getInt(1);
            }
            throw new SQLException("Insert did not return an id.");
        }
    }

    public static Date readDate(Connection c, String sql, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? toDate(rs.getTimestamp(1)) : null;
            }
        }
    }

    public static Date toDate(Timestamp t) { return t == null ? null : new Date(t.getTime()); }

    public static void setNullableInt(PreparedStatement ps, int index, Integer value) throws SQLException {
        if (value == null) ps.setNull(index, Types.INTEGER); else ps.setInt(index, value);
    }

    public static void setNullableString(PreparedStatement ps, int index, String value) throws SQLException {
        if (value == null) ps.setNull(index, Types.VARCHAR); else ps.setString(index, value);
    }

    public static Integer getNullableInt(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, Integer.class);
    }

    /** Page size between 1 and 200. */
    public static int limit(int requested) { return Math.max(1, Math.min(requested, 200)); }

    /** Only http and https links with a host are accepted (blocks javascript: and data: URLs). */
    public static boolean isHttpUrl(String s, int maxLength) {
        if (s == null || s.isBlank() || s.length() > maxLength) {
            return false;
        }
        try {
            URI u = new URI(s.trim());
            String scheme = u.getScheme();
            return u.getHost() != null && scheme != null
                    && (scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"));
        } catch (URISyntaxException e) {
            return false;
        }
    }
}