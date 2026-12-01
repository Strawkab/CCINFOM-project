import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * DBTalker: the ONLY class that knows how to connect to MySQL.
 * Every manager (Contractor, RoadAsset, Hazard, WorkLog) goes through here.
 *
 * Connection settings can be changed WITHOUT editing code by setting environment variables:
 *   DB_URL, DB_USER, DB_PASSWORD
 * Requires the MySQL Connector/J jar on the classpath (see README).
 */
public class DBTalker {
    private static final String URL = env("DB_URL",
            "jdbc:mysql://localhost:3306/G07_roadhaz?useSSL=false&allowPublicKeyRetrieval=true");
    private static final String USER = env("DB_USER", "root");
    private static final String PASSWORD = env("DB_PASSWORD", "");

    /** Message used whenever an optimistic-lock (revno) check fails. */
    public static final String STALE_MESSAGE =
            "This record was changed or removed by another user after you loaded it. "
          + "Nothing was saved. Please reload the record and try again.";

    /**
     * SQL fragment that attaches the CURRENT assessment to a hazard aliased as h.
     * The new design keeps assessments in their own table; "current" = highest assessmentno.
     * Use together with: FROM hazard h {@code CURRENT_ASSESSMENT_JOIN} -> columns of alias a.
     */
    public static final String CURRENT_ASSESSMENT_JOIN =
            " LEFT JOIN assessment a ON a.hazardno = h.hazardno AND a.assessmentno = "
          + "(SELECT MAX(a2.assessmentno) FROM assessment a2 WHERE a2.hazardno = h.hazardno) ";

    /** A business-rule problem (not a crash): shown to the user, transaction rolled back. */
    public static class RuleException extends Exception {
        private static final long serialVersionUID = 1L;

        public RuleException(String message) {
            super(message);
        }
    }

    /** Work done inside one database transaction. */
    @FunctionalInterface
    public interface TxWork {
        void run(Connection c) throws SQLException, RuleException;
    }

    /** Small helper for building optional WHERE conditions safely (always uses ? placeholders). */
    public static class Filter {
        private final StringBuilder sql = new StringBuilder();
        private final List<Object> params = new ArrayList<>();

        public Filter and(String condition, Object... p) {
            sql.append(" AND ").append(condition);
            params.addAll(Arrays.asList(p));
            return this;
        }

        public String sql() {
            return sql.toString();
        }

        public List<Object> params() {
            return params;
        }
    }

    private static String env(String key, String fallback) {
        String v = System.getenv(key);
        return (v == null || v.isEmpty()) ? fallback : v;
    }

    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }

    /** Returns true if we can open a connection (used at startup for a friendly error). */
    public static boolean testConnection() {
        try (Connection c = getConnection()) {
            return c.isValid(3);
        } catch (SQLException e) {
            System.out.println("Could not connect to the database: " + e.getMessage());
            System.out.println("URL=" + URL + "  USER=" + USER);
            System.out.println("Set DB_URL / DB_USER / DB_PASSWORD if these are not right,"
                    + " and make sure the MySQL Connector/J jar is on the classpath.");
            return false;
        }
    }

    // ------------------------------------------------------------------ queries

    public static List<Map<String, Object>> query(String sql, Object... params) throws SQLException {
        try (Connection c = getConnection()) {
            return query(c, sql, params);
        }
    }

    public static List<Map<String, Object>> query(String sql, List<Object> params) throws SQLException {
        return query(sql, params.toArray());
    }

    public static List<Map<String, Object>> query(Connection c, String sql, Object... params)
            throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                ResultSetMetaData md = rs.getMetaData();
                List<Map<String, Object>> rows = new ArrayList<>();
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    for (int i = 1; i <= md.getColumnCount(); i++) {
                        Object v = rs.getObject(i);
                        if (v instanceof java.sql.Date) {
                            v = ((java.sql.Date) v).toLocalDate();
                        }
                        row.put(md.getColumnLabel(i).toLowerCase(), v);
                    }
                    rows.add(row);
                }
                return rows;
            }
        }
    }

    /** First row or null. */
    public static Map<String, Object> queryOne(String sql, Object... params) throws SQLException {
        List<Map<String, Object>> rows = query(sql, params);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public static Map<String, Object> queryOne(Connection c, String sql, Object... params)
            throws SQLException {
        List<Map<String, Object>> rows = query(c, sql, params);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** First column of first row as a number (for COUNT(*) etc.). */
    public static long count(Connection c, String sql, Object... params) throws SQLException {
        Map<String, Object> row = queryOne(c, sql, params);
        if (row == null) {
            return 0;
        }
        Object v = row.values().iterator().next();
        return v == null ? 0 : ((Number) v).longValue();
    }

    public static long count(String sql, Object... params) throws SQLException {
        try (Connection c = getConnection()) {
            return count(c, sql, params);
        }
    }

    // ------------------------------------------------------------------ updates

    public static int update(Connection c, String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, params);
            return ps.executeUpdate();
        }
    }

    public static int update(String sql, Object... params) throws SQLException {
        try (Connection c = getConnection()) {
            return update(c, sql, params);
        }
    }

    /**
     * For UPDATE/DELETE statements that end with "... AND revno = ?".
     * If no row matched, somebody else changed/deleted it first: reject as stale.
     */
    public static void updateVersioned(Connection c, String sql, Object... params)
            throws SQLException, RuleException {
        if (update(c, sql, params) == 0) {
            throw new RuleException(STALE_MESSAGE);
        }
    }

    /** Runs work in one transaction: commit if it finishes, rollback on ANY exception. */
    public static void transaction(TxWork work) throws SQLException, RuleException {
        try (Connection c = getConnection()) {
            c.setAutoCommit(false);
            try {
                work.run(c);
                c.commit();
            } catch (SQLException | RuleException | RuntimeException e) {
                c.rollback();
                throw e;
            }
        }
    }

    // ------------------------------------------------------------------ row helpers

    public static String str(Map<String, Object> row, String key) {
        Object v = row.get(key);
        return v == null ? null : v.toString();
    }

    public static LocalDate date(Map<String, Object> row, String key) {
        Object v = row.get(key);
        if (v == null) {
            return null;
        }
        if (v instanceof LocalDate) {
            return (LocalDate) v;
        }
        if (v instanceof java.sql.Date) {
            return ((java.sql.Date) v).toLocalDate();
        }
        return LocalDate.parse(v.toString().substring(0, 10));
    }

    public static long num(Map<String, Object> row, String key) {
        Object v = row.get(key);
        return v == null ? 0 : ((Number) v).longValue();
    }

    public static BigDecimal dec(Map<String, Object> row, String key) {
        Object v = row.get(key);
        return v == null ? null : new BigDecimal(v.toString());
    }

    private static void bind(PreparedStatement ps, Object[] params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            Object p = params[i];
            if (p instanceof LocalDate) {
                p = java.sql.Date.valueOf((LocalDate) p);
            }
            ps.setObject(i + 1, p);
        }
    }
}
