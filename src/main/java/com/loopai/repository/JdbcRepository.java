package com.loopai.repository;

import java.sql.*;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

abstract class JdbcRepository {
    protected final TopicRepository.ConnectionFactory connections;
    JdbcRepository(TopicRepository.ConnectionFactory connections) { this.connections=Objects.requireNonNull(connections); }
    @FunctionalInterface protected interface Work<T> { T run(Connection connection) throws SQLException; }
    protected <T> T write(Work<T> action) throws SQLException {
        try(Connection c=connections.open()) {
            c.setAutoCommit(false);
            try { T result=action.run(c); c.commit(); return result; }
            catch(SQLException | RuntimeException failure) {
                try { c.rollback(); } catch(SQLException rollbackFailure) { failure.addSuppressed(rollbackFailure); }
                throw failure;
            }
        }
    }
    protected static PreparedStatement statement(Connection c,String sql) throws SQLException {
        PreparedStatement p=c.prepareStatement(sql);
        try { p.setQueryTimeout(15); return p; }
        catch(SQLException failure) { try { p.close(); } catch(SQLException closeFailure) { failure.addSuppressed(closeFailure); } throw failure; }
    }
    protected static void one(int count) throws SQLException { if(count!=1) throw changed(); }
    protected static SQLException changed() { return new SQLException("Refresh before changing this row.","40001"); }
    protected static String required(String value,String label,int maxBytes) {
        if(value==null || value.isBlank()) throw new IllegalArgumentException(label+"을(를) 입력해 주세요.");
        String result=value.strip();
        if(result.getBytes(StandardCharsets.UTF_8).length>maxBytes)
            throw new IllegalArgumentException(label+"이(가) 허용 길이("+maxBytes+"바이트)를 초과했습니다.");
        return result;
    }
}
