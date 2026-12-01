package com.loopai.verification;

import com.loopai.config.DatabaseConnection;
import com.loopai.model.Topic;
import com.loopai.repository.TopicRepository;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.*;
import java.util.List;
import java.util.UUID;
import java.util.logging.LogManager;

/** Uses the existing connection/environment. --crud tests only a new row, then rolls back. */
public final class OracleCrudCheck {
    public static void main(String[] args) {
        LogManager.getLogManager().reset();
        DriverManager.setLoginTimeout(10);
        System.setProperty("oracle.net.CONNECT_TIMEOUT", "10000");
        System.setProperty("oracle.jdbc.ReadTimeout", "20000");
        boolean crud = false;
        Long manualId = null;
        for (int i = 0; i < args.length; i++) {
            if ("--crud".equals(args[i])) crud = true;
            else if ("--id".equals(args[i]) && i + 1 < args.length) {
                try {
                    manualId = Long.parseLong(args[++i]);
                    if (manualId <= 0) throw new NumberFormatException();
                } catch (NumberFormatException invalid) {
                    System.out.println("INVALID_ID: use a positive unused topic ID.");
                    System.exit(2);
                }
            } else {
                System.out.println("Usage: OracleCrudCheck [--crud] [--id <unused-positive-id>]");
                System.exit(2);
            }
        }
        try {
            if (!crud) {
                System.out.println("ORACLE_READ=PASS rows=" + new TopicRepository().findAll().size());
                return;
            }
            verifyCrud(manualId);
        } catch (SQLException failure) {
            System.out.printf("ORACLE_CHECK=FAILED code=%d state=%s (no credential values printed)%n",
                    failure.getErrorCode(), failure.getSQLState());
            if (failure.getErrorCode() == 1400) {
                System.out.println("If TOPIC_ID has no default generator, rerun with --id and an unused positive ID.");
            }
            System.exit(2);
        } catch (RuntimeException | AssertionError failure) {
            System.out.println("ORACLE_CHECK=FAILED validation did not complete; inspect the verification steps.");
            System.exit(2);
        }
    }

    private static void verifyCrud(Long manualId) throws SQLException {
        try (Connection physical = DatabaseConnection.getConnection()) {
            physical.setAutoCommit(false);
            TopicRepository repository = new TopicRepository(() -> borrow(physical));
            List<Topic> baseline = repository.findAll();
            try {
                String marker = "GUI_CHECK_" + UUID.randomUUID().toString().substring(0, 8);
                Topic created = repository.create(manualId, marker, "Temporary transaction-only check");
                require(baseline.stream().noneMatch(topic -> topic.id() == created.id()));
                require(repository.findAll().contains(created));
                System.out.println("ORACLE_CREATE_READ=PASS");
                Topic updated = repository.update(created, marker + "_U", "Updated transaction-only check");
                require(repository.findAll().contains(updated));
                System.out.println("ORACLE_UPDATE_READ=PASS");
                repository.delete(updated);
                require(repository.findAll().stream().noneMatch(topic -> topic.id() == created.id()));
                System.out.println("ORACLE_DELETE_READ=PASS");
            } finally {
                // The only physical transaction boundary is rollback, even when a check fails.
                physical.rollback();
            }
            require(repository.findAll().equals(baseline));
            System.out.println("ORACLE_EXISTING_ROWS_PRESERVED=PASS");
            physical.rollback();
            System.out.println("ORACLE_CRUD=PASS (rolled back; no test rows committed)");
        }
    }

    static Connection borrow(Connection physical) throws SQLException {
        Savepoint start = physical.setSavepoint();
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class}, (proxy, method, args) -> {
                    return switch (method.getName()) {
                        case "commit" -> null;
                        case "close" -> {
                            try { physical.releaseSavepoint(start); } catch (SQLException ignored) { }
                            yield null;
                        }
                        case "setAutoCommit" -> {
                            if (Boolean.TRUE.equals(args[0])) throw new SQLException("Autocommit forbidden in check.");
                            yield null;
                        }
                        case "rollback" -> { physical.rollback(start); yield null; }
                        default -> {
                            try {
                                yield method.invoke(physical, args);
                            } catch (InvocationTargetException wrapped) {
                                throw wrapped.getCause();
                            }
                        }
                    };
                });
    }

    private static void require(boolean condition) {
        if (!condition) throw new AssertionError("Oracle verification failed.");
    }
}
