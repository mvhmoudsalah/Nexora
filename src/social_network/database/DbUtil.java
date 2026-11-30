
package social_network.database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Extra JDBC helpers that complement Sql (transactions, duplicate detection and dates live in Sql):
 * quick statements/queries and enum <-> DB text.
 */
public final class DbUtil {

    private DbUtil() { }

    // ---------- transactions ----------

    @FunctionalInterface
    public interface SqlVoidWork {
        void run(Connection con) throws SQLException;
    }

    /** Same as Sql.inTransaction but for work that returns nothing. */
    public static void runInTransaction(SqlVoidWork work) throws SQLException {
        Sql.inTransaction(con -> {
            work.run(con);
            return null;
        });
    }

    // ---------- quick statements ----------

    private static void bind(PreparedStatement ps, Object[] params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            ps.setObject(i + 1, params[i]);
        }
    }

    /** INSERT / UPDATE / DELETE on an existing connection (use inside a transaction). */
    public static int execute(Connection con, String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            bind(ps, params);
            return ps.executeUpdate();
        }
    }

    /** INSERT / UPDATE / DELETE on its own connection. Returns the affected row count. */
    public static int execute(String sql, Object... params) throws SQLException {
        try (Connection con = ConnectDB.getConnection()) {
            return execute(con, sql, params);
        }
    }

    /** True if the query returns at least one row. */
    public static boolean exists(Connection con, String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public static boolean exists(String sql, Object... params) throws SQLException {
        try (Connection con = ConnectDB.getConnection()) {
            return exists(con, sql, params);
        }
    }

    /** Returns the first column of every row as an int list. */
    public static List<Integer> queryIds(String sql, Object... params) throws SQLException {
        List<Integer> ids = new ArrayList<>();
        try (Connection con = ConnectDB.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getInt(1));
                }
            }
        }
        return ids;
    }

    /** For queries like SELECT COUNT(*) ... ; returns 0 when there is no row. */
    public static int count(String sql, Object... params) throws SQLException {
        try (Connection con = ConnectDB.getConnection();
             PreparedStatement ps = con.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    // ---------- type helpers ----------

    /** Enum -> lowercase text stored in the DB (ACCEPTED -> "accepted"). */
    public static String toDb(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    /** Text from the DB -> enum ("accepted" -> ACCEPTED). */
    public static <E extends Enum<E>> E fromDb(Class<E> type, String value) {
        return value == null ? null : Enum.valueOf(type, value.toUpperCase(Locale.ROOT));
    }

}