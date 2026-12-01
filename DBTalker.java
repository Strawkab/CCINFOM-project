import java.sql.*;

public class DBTalker {
    static final String DB_URL = "jdbc:mysql://localhost:3306/g07_roadhaz";
    static final String USER = "your_username";
    static final String PASS = "your_password";
    
    
    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(DB_URL, USER, PASS);
    }
}
