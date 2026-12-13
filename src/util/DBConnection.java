package util;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Creates JDBC connections via DriverManager. Defaults can be overridden at launch:
 *   java -Ddb.url=... -Ddb.user=... -Ddb.password=... ui.LoginFrame
 */
public final class DBConnection {

    private static final String URL = System.getProperty("db.url",
            "jdbc:mysql://localhost:3306/ev_charging?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Kolkata");
    private static final String USER = System.getProperty("db.user", "root");
    private static final String PASSWORD = System.getProperty("db.password", "root");

    private static boolean driverLoaded;

    static {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            driverLoaded = true;
        } catch (ClassNotFoundException e) {
            driverLoaded = false;
        }
    }

    private DBConnection() { }

    /** Opens a new connection; callers must close it (use try-with-resources). */
    public static Connection getConnection() throws SQLException {
        if (!driverLoaded) {
            throw new SQLException("MySQL Connector/J not found on the classpath. "
                    + "Add mysql-connector-j-x.y.z.jar to the -cp argument.");
        }
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }
}
