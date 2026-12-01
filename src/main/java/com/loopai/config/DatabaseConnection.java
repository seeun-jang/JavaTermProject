
package com.loopai.config;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class DatabaseConnection {

    private DatabaseConnection() {
    }

    public static Connection getConnection() throws SQLException {

        String url = System.getenv("LOOP_DB_URL");
        String user = System.getenv("LOOP_DB_USER");
        String password = System.getenv("LOOP_DB_PASSWORD");

        if (url == null || url.isBlank() ||
                user == null || user.isBlank() ||
                password == null || password.isBlank()) {

            throw new SQLException(
                    "Oracle 연결 환경변수가 설정되지 않았습니다. " +
                            "LOOP_DB_URL, LOOP_DB_USER, LOOP_DB_PASSWORD를 확인하세요."
            );
        }

        return DriverManager.getConnection(
                url,
                user,
                password
        );
    }
}
