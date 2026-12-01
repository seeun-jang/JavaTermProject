package com.loopai.repository;

import com.loopai.config.DatabaseConnection;
import com.loopai.model.Topic;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** JDBC CRUD for LOOP_TOPICS. Each write owns a short transaction. */
public class TopicRepository {
    private static final String COLUMNS = "TOPIC_ID, NAME, DESCRIPTION";
    private static final int QUERY_TIMEOUT_SECONDS = 15;
    private final ConnectionFactory connections;

    @FunctionalInterface
    public interface ConnectionFactory {
        Connection open() throws SQLException;
    }

    @FunctionalInterface
    private interface Transaction<T> {
        T execute(Connection connection) throws SQLException;
    }

    public TopicRepository() {
        this(DatabaseConnection::getConnection);
    }

    public TopicRepository(ConnectionFactory connections) {
        this.connections = Objects.requireNonNull(connections);
    }

    public List<Topic> findAll() throws SQLException {
        try (Connection connection = connections.open();
             PreparedStatement statement = prepare(connection,
                     "SELECT " + COLUMNS + " FROM LOOP_TOPICS ORDER BY TOPIC_ID");
             ResultSet rows = statement.executeQuery()) {
            List<Topic> topics = new ArrayList<>();
            while (rows.next()) {
                topics.add(readTopic(rows));
            }
            return List.copyOf(topics);
        }
    }

    /** Null id delegates ID generation to the existing Oracle identity/default/trigger. */
    public Topic create(Long id, String name, String description) throws SQLException {
        String cleanName = requireName(name);
        String cleanDescription = normalizeDescription(description);
        if (id != null && id <= 0) {
            throw new IllegalArgumentException("ID must be a positive integer.");
        }
        return inTransaction(connection -> {
            String sql = id == null
                    ? "INSERT INTO LOOP_TOPICS (NAME, DESCRIPTION) VALUES (?, ?)"
                    : "INSERT INTO LOOP_TOPICS (TOPIC_ID, NAME, DESCRIPTION) VALUES (?, ?, ?)";
            long createdId;
            try (PreparedStatement statement = id == null
                    ? connection.prepareStatement(sql, new String[]{"TOPIC_ID"})
                    : connection.prepareStatement(sql)) {
                statement.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
                int parameter = 1;
                if (id != null) {
                    statement.setLong(parameter++, id);
                }
                statement.setString(parameter++, cleanName);
                setDescription(statement, parameter, cleanDescription);
                requireOneRow(statement.executeUpdate());
                if (id == null) {
                    try (ResultSet keys = statement.getGeneratedKeys()) {
                        if (!keys.next()) {
                            throw new SQLException("Oracle did not return TOPIC_ID.", "HY000");
                        }
                        createdId = keys.getLong(1);
                        if (keys.wasNull()) {
                            throw new SQLException("Oracle returned an empty TOPIC_ID.", "HY000");
                        }
                    }
                } else {
                    createdId = id;
                }
            }
            return findById(connection, createdId, false);
        });
    }

    /** Locks and compares the selected snapshot, preventing silent overwrite of newer edits. */
    public Topic update(Topic original, String name, String description) throws SQLException {
        Objects.requireNonNull(original);
        String cleanName = requireName(name);
        String cleanDescription = normalizeDescription(description);
        return inTransaction(connection -> {
            requireUnchanged(connection, original);
            try (PreparedStatement statement = prepare(connection,
                    "UPDATE LOOP_TOPICS SET NAME = ?, DESCRIPTION = ? WHERE TOPIC_ID = ?")) {
                statement.setString(1, cleanName);
                setDescription(statement, 2, cleanDescription);
                statement.setLong(3, original.id());
                requireOneRow(statement.executeUpdate());
            }
            return findById(connection, original.id(), false);
        });
    }

    public void delete(Topic original) throws SQLException {
        Objects.requireNonNull(original);
        inTransaction(connection -> {
            requireUnchanged(connection, original);
            try (PreparedStatement statement = prepare(connection,
                    "DELETE FROM LOOP_TOPICS WHERE TOPIC_ID = ?")) {
                statement.setLong(1, original.id());
                requireOneRow(statement.executeUpdate());
            }
            return null;
        });
    }

    private static PreparedStatement prepare(Connection connection, String sql) throws SQLException {
        PreparedStatement statement = connection.prepareStatement(sql);
        try {
            statement.setQueryTimeout(QUERY_TIMEOUT_SECONDS);
            return statement;
        } catch (SQLException failure) {
            try {
                statement.close();
            } catch (SQLException closeFailure) {
                failure.addSuppressed(closeFailure);
            }
            throw failure;
        }
    }

    private static Topic findById(Connection connection, long id, boolean lock) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM LOOP_TOPICS WHERE TOPIC_ID = ?"
                + (lock ? " FOR UPDATE WAIT 5" : "");
        try (PreparedStatement statement = prepare(connection, sql)) {
            statement.setLong(1, id);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    throw new SQLException("The selected topic no longer exists.", "40001");
                }
                return readTopic(rows);
            }
        }
    }

    private static void requireUnchanged(Connection connection, Topic original) throws SQLException {
        if (!findById(connection, original.id(), true).equals(original)) {
            throw new SQLException("The selected topic has changed. Refresh before editing.", "40001");
        }
    }

    private static Topic readTopic(ResultSet rows) throws SQLException {
        return new Topic(rows.getLong("TOPIC_ID"), rows.getString("NAME"), rows.getString("DESCRIPTION"));
    }

    private static void requireOneRow(int count) throws SQLException {
        if (count != 1) {
            throw new SQLException("Expected exactly one affected topic.", "40001");
        }
    }

    private static void setDescription(PreparedStatement statement, int parameter, String value)
            throws SQLException {
        if (value == null) {
            statement.setNull(parameter, Types.VARCHAR);
        } else {
            statement.setString(parameter, value);
        }
    }

    private static String requireName(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Topic name is required.");
        }
        return value.strip();
    }

    private static String normalizeDescription(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private <T> T inTransaction(Transaction<T> action) throws SQLException {
        try (Connection connection = connections.open()) {
            connection.setAutoCommit(false);
            try {
                T result = action.execute(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException failure) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
                throw failure;
            }
        }
    }
}
