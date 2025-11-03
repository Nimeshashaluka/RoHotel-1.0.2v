package Model;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

public class MySQL {

    private static Connection connection;

    static {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            connection = DriverManager.getConnection("jdbc:mysql://localhost:3306/hotelrodb", "root", "****************");
            connection.setAutoCommit(true); // Explicit for clarity
        } catch (Exception e) {
            e.printStackTrace();
            throw new RuntimeException("Failed to initialize database connection.", e);
        }
    }

    public static ResultSet executeSelect(String query, List<Object> parameters) throws SQLException {
        PreparedStatement pstmt = connection.prepareStatement(query);
        setParameters(pstmt, parameters);
        return pstmt.executeQuery();
    }

    public static int executeUpdate(String query, List<Object> parameters) throws SQLException {
        try (PreparedStatement pstmt = connection.prepareStatement(query)) {
            setParameters(pstmt, parameters);
            return pstmt.executeUpdate();
        }
    }

    public static ResultSet execute(String query) throws SQLException {
        if (query.trim().toUpperCase().startsWith("SELECT")) {
            Statement stmt = connection.createStatement();
            return stmt.executeQuery(query);
        } else {
            Statement stmt = connection.createStatement();
            stmt.executeUpdate(query);
            return null;
        }
    }

    private static void setParameters(PreparedStatement pstmt, List<Object> parameters) throws SQLException {
        if (parameters != null) {
            for (int i = 0; i < parameters.size(); i++) {
                pstmt.setObject(i + 1, parameters.get(i));
            }
        }
    }

    public static void closeConnection() {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException e) {
                e.printStackTrace();
            }
        }
    }
}
