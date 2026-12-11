package database;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.SQLException;

public final class ConnectDB {

    private static final HikariDataSource DS = createPool();

    private ConnectDB() { }

    private static HikariDataSource createPool() {
        String host = System.getenv("DB_HOST");
        String port = System.getenv("DB_PORT");
        String database = System.getenv("DB_NAME");
        String user = System.getenv("DB_USER");
        String password = System.getenv("DB_PASSWORD");

        if (host == null || port == null || database == null
                || user == null || password == null) {
            throw new IllegalStateException("Database environment variables are missing.");
        }

        // TiDB Cloud requires an encrypted connection.
       String url = "jdbc:mysql://" + host + ":" + port + "/" + database
        + "?sslMode=VERIFY_IDENTITY"
        + "&connectionTimeZone=UTC"
        + "&forceConnectionTimeZoneToSession=true"
        + "&useUnicode=true&characterEncoding=utf8";

        HikariConfig c = new HikariConfig();
        c.setJdbcUrl(url);
        c.setUsername(user);
        c.setPassword(password);
        c.setConnectionInitSql("SET time_zone = '+00:00'"); 
        c.setMaximumPoolSize(10);
        c.setMinimumIdle(2);
        c.setConnectionTimeout(15000);
        c.setMaxLifetime(25 * 60 * 1000L);   // recycle before the server closes idle connections
        c.addDataSourceProperty("cachePrepStmts", "true");
        c.addDataSourceProperty("prepStmtCacheSize", "250");
        c.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
        return new HikariDataSource(c);
    }

    public static Connection getConnection() throws SQLException {
        return DS.getConnection();
    }
}