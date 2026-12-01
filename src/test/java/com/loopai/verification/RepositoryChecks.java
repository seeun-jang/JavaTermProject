package com.loopai.verification;

import com.loopai.model.Topic;
import com.loopai.repository.TopicRepository;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.sql.*;
import java.util.*;

/** Dependency-free regression checks; run its main method after Maven test compilation. */
public final class RepositoryChecks {
    private static int assertions;

    public static void main(String[] args) throws Exception {
        FakeDatabase db = new FakeDatabase();
        db.rows.put(2L, new Topic(2, "Original", null));
        TopicRepository repository = new TopicRepository(db::open);
        check(repository.findAll().equals(List.of(new Topic(2, "Original", null))), "read existing rows");
        Topic created = repository.create(null, "  New topic  ", "  ");
        check(created.name().equals("New topic") && created.description() == null, "Oracle empty-string normalization");
        check(db.commits == 1 && db.rows.containsKey(created.id()), "create commits once");

        String literal = "x'); DELETE FROM LOOP_TOPICS --";
        Topic injection = repository.create(90L, literal, "quote ' and unicode 한글");
        check(injection.id() == 90 && injection.name().equals(literal), "manual ID and literal input round-trip");
        check(db.sql.stream().noneMatch(sql -> sql.contains(literal)), "SQL parameters are never concatenated");

        Topic updated = repository.update(created, "Updated", "Description");
        check(db.rows.get(created.id()).equals(updated), "update persisted selected row");
        int commits = db.commits;
        expectSql(() -> repository.update(created, "Stale overwrite", null), "40001");
        check(db.commits == commits && db.rows.get(created.id()).equals(updated), "stale update rolls back");
        expectSql(() -> repository.delete(created), "40001");
        check(db.rows.containsKey(created.id()), "stale delete preserves newer row");

        db.failWrite = true;
        expectSql(() -> repository.update(updated, "Fail", "Fail"), "42000");
        check(db.rows.get(created.id()).equals(updated), "write failure rolls back");
        db.missingGeneratedKey = true;
        int beforeCount = db.rows.size();
        expectSql(() -> repository.create(null, "Missing key", "Must roll back"), "HY000");
        check(db.rows.size() == beforeCount, "missing generated key does not persist an insert");
        db.missingGeneratedKey = false;

        expectSql(() -> repository.create(90L, "Duplicate", null), "23000");
        check(db.rows.get(90L).name().equals(literal), "duplicate ID preserves existing row");
        repository.delete(updated);
        check(!db.rows.containsKey(updated.id()) && db.rows.containsKey(2L), "delete affects selected row only");
        expectSql(() -> repository.delete(updated), "40001");
        int opens = db.connectionsOpened;
        try {
            repository.create(null, "   ", null);
            throw new AssertionError("Blank name accepted");
        } catch (IllegalArgumentException expected) {
            check(db.connectionsOpened == opens, "invalid input rejected before database access");
        }
        int committedBeforeCheck = db.commits;
        List<Topic> beforeCheck = repository.findAll();
        try (Connection physical = db.open()) {
            physical.setAutoCommit(false);
            TopicRepository rollbackOnly = new TopicRepository(() -> OracleCrudCheck.borrow(physical));
            Topic temporary = rollbackOnly.create(700L, "Rollback-only check", null);
            check(rollbackOnly.findAll().contains(temporary), "live verifier sees uncommitted test row");
            check(db.commits == committedBeforeCheck && !db.rows.containsKey(700L),
                    "live verifier suppresses repository commits");
            physical.rollback();
            check(rollbackOnly.findAll().equals(beforeCheck), "live verifier restores baseline by rollback");
        }
        check(db.connectionsOpened == db.connectionsClosed, "connections closed on success and failure");
        check(db.statementsOpened == db.statementsClosed, "prepared statements closed on every path");
        check(db.resultsOpened == db.resultsClosed, "result sets and generated keys closed");
        check(db.lockQueries >= 6, "writes lock and compare the selected row");
        System.out.println("REPOSITORY_CHECKS=PASS assertions=" + assertions);
    }

    private static void expectSql(SqlAction action, String state) throws Exception {
        try {
            action.run();
            throw new AssertionError("Expected SQLException " + state);
        } catch (SQLException expected) {
            check(state.equals(expected.getSQLState()), "expected SQL state " + state);
        }
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }

    @FunctionalInterface
    private interface SqlAction { void run() throws Exception; }

    private static final class FakeDatabase {
        final NavigableMap<Long, Topic> rows = new TreeMap<>();
        final List<String> sql = new ArrayList<>();
        long nextId = 10;
        int commits, rollbacks, connectionsOpened, connectionsClosed;
        int statementsOpened, statementsClosed, resultsOpened, resultsClosed, lockQueries;
        boolean failWrite, missingGeneratedKey;

        Connection open() {
            connectionsOpened++;
            NavigableMap<Long, Topic> transaction = new TreeMap<>(rows);
            Map<Savepoint, NavigableMap<Long, Topic>> savepoints = new IdentityHashMap<>();
            return proxy(Connection.class, (owner, method, args) -> switch (method.getName()) {
                case "setAutoCommit" -> null;
                case "setSavepoint" -> {
                    Savepoint point = new Savepoint() {
                        public int getSavepointId() { return 1; }
                        public String getSavepointName() { return "CHECK"; }
                    };
                    savepoints.put(point, new TreeMap<>(transaction));
                    yield point;
                }
                case "releaseSavepoint" -> { savepoints.remove((Savepoint) args[0]); yield null; }
                case "prepareStatement" -> statement(transaction, (String) args[0]);
                case "commit" -> { rows.clear(); rows.putAll(transaction); commits++; yield null; }
                case "rollback" -> {
                    transaction.clear();
                    transaction.putAll(args == null || args.length == 0 ? rows : savepoints.get((Savepoint) args[0]));
                    rollbacks++; yield null;
                }
                case "close" -> { connectionsClosed++; yield null; }
                case "toString" -> "FakeConnection";
                default -> throw new UnsupportedOperationException("Unexpected Connection call: " + method.getName());
            });
        }

        private PreparedStatement statement(NavigableMap<Long, Topic> transaction, String query) {
            statementsOpened++;
            sql.add(query);
            Map<Integer, Object> parameters = new HashMap<>();
            long[] generated = {0};
            return proxy(PreparedStatement.class, (owner, method, args) -> switch (method.getName()) {
                case "setQueryTimeout" -> { check((Integer) args[0] > 0, "bounded SQL wait"); yield null; }
                case "setLong", "setString" -> { parameters.put((Integer) args[0], args[1]); yield null; }
                case "setNull" -> { parameters.put((Integer) args[0], null); yield null; }
                case "executeQuery" -> {
                    if (query.contains("FOR UPDATE")) lockQueries++;
                    Collection<Topic> found;
                    if (query.contains("WHERE TOPIC_ID")) {
                        Topic topic = transaction.get((Long) parameters.get(1));
                        found = topic == null ? List.of() : List.of(topic);
                    } else {
                        found = new ArrayList<>(transaction.values());
                    }
                    yield result(found);
                }
                case "executeUpdate" -> {
                    if (failWrite) {
                        failWrite = false;
                        throw new SQLException("Injected write failure", "42000", 1031);
                    }
                    if (query.startsWith("INSERT")) {
                        boolean manual = query.contains("(TOPIC_ID,");
                        long id = manual ? (Long) parameters.get(1) : nextId++;
                        if (transaction.containsKey(id)) throw new SQLException("Duplicate", "23000", 1);
                        int nameParameter = manual ? 2 : 1;
                        transaction.put(id, new Topic(id, (String) parameters.get(nameParameter),
                                (String) parameters.get(nameParameter + 1)));
                        generated[0] = id;
                        yield 1;
                    }
                    if (query.startsWith("UPDATE")) {
                        long id = (Long) parameters.get(3);
                        if (!transaction.containsKey(id)) yield 0;
                        transaction.put(id, new Topic(id, (String) parameters.get(1), (String) parameters.get(2)));
                        yield 1;
                    }
                    if (query.startsWith("DELETE")) yield transaction.remove((Long) parameters.get(1)) == null ? 0 : 1;
                    throw new AssertionError("Unexpected SQL operation");
                }
                case "getGeneratedKeys" -> result(missingGeneratedKey ? List.of()
                        : List.of(new Topic(generated[0], null, null)));
                case "close" -> { statementsClosed++; yield null; }
                case "toString" -> "FakeStatement";
                default -> throw new UnsupportedOperationException("Unexpected statement call: " + method.getName());
            });
        }

        private ResultSet result(Collection<Topic> found) {
            resultsOpened++;
            List<Topic> result = new ArrayList<>(found);
            int[] index = {-1};
            return proxy(ResultSet.class, (owner, method, args) -> switch (method.getName()) {
                case "next" -> ++index[0] < result.size();
                case "getLong" -> result.get(index[0]).id();
                case "getString" -> "NAME".equals(args[0]) ? result.get(index[0]).name() : result.get(index[0]).description();
                case "wasNull" -> false;
                case "close" -> { resultsClosed++; yield null; }
                case "toString" -> "FakeResultSet";
                default -> throw new UnsupportedOperationException("Unexpected result call: " + method.getName());
            });
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }
}
