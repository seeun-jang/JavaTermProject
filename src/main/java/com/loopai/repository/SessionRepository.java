package com.loopai.repository;

import com.loopai.config.DatabaseConnection;
import com.loopai.model.LearningSession;
import com.loopai.model.LearningSession.Status;
import java.sql.*;
import java.time.OffsetDateTime;
import java.util.*;

public class SessionRepository extends JdbcRepository {
    private static final String JOINED="SELECT S.SESSION_ID, S.USER_ID, U.NAME AS USER_NAME, S.TOPIC_ID, T.NAME AS TOPIC_NAME, S.TITLE, S.STARTED_AT, S.STATUS FROM LOOP_SESSIONS S LEFT JOIN LOOP_USERS U ON U.USER_ID=S.USER_ID LEFT JOIN LOOP_TOPICS T ON T.TOPIC_ID=S.TOPIC_ID";
    public SessionRepository() { this(DatabaseConnection::getConnection); }
    public SessionRepository(TopicRepository.ConnectionFactory factory) { super(factory); }
    public List<LearningSession> findAll() throws SQLException {
        try(Connection c=connections.open();PreparedStatement p=statement(c,JOINED+" ORDER BY S.STARTED_AT DESC, S.SESSION_ID DESC");ResultSet r=p.executeQuery()) {
            List<LearningSession> sessions=new ArrayList<>(); while(r.next()) sessions.add(read(r,true)); return List.copyOf(sessions);
        }
    }
    public LearningSession create(String userId,long topicId,String title,Status status) throws SQLException {
        String user=required(userId,"회원",50), cleanTitle=required(title,"세션 제목",200);
        if(topicId<=0) throw new IllegalArgumentException("학습 주제를 선택해 주세요.");
        Objects.requireNonNull(status);
        return write(c -> {
            long id;
            try(PreparedStatement p=c.prepareStatement("INSERT INTO LOOP_SESSIONS (USER_ID, TOPIC_ID, TITLE, STATUS) VALUES (?, ?, ?, ?)",new String[]{"SESSION_ID"})) {
                p.setQueryTimeout(15); p.setString(1,user); p.setLong(2,topicId); p.setString(3,cleanTitle); p.setString(4,status.code()); one(p.executeUpdate());
                try(ResultSet keys=p.getGeneratedKeys()) {
                    if(!keys.next()) throw new SQLException("SESSION_ID was not returned.","HY000");
                    id=keys.getLong(1); if(keys.wasNull()) throw new SQLException("SESSION_ID is empty.","HY000");
                }
            }
            return find(c,id,false);
        });
    }
    /** User/topic ownership and original start time remain unchanged during an edit. */
    public LearningSession update(LearningSession original,String title,Status status) throws SQLException {
        Objects.requireNonNull(original); Objects.requireNonNull(status);
        String cleanTitle=required(title,"세션 제목",200);
        return write(c -> {
            requireUnchanged(c,original);
            try(PreparedStatement p=statement(c,"UPDATE LOOP_SESSIONS SET TITLE = ?, STATUS = ? WHERE SESSION_ID = ?")) {
                p.setString(1,cleanTitle); p.setString(2,status.code()); p.setLong(3,original.id()); one(p.executeUpdate());
            }
            return find(c,original.id(),false);
        });
    }
    public void delete(LearningSession original) throws SQLException {
        Objects.requireNonNull(original);
        write(c -> {
            requireUnchanged(c,original);
            try(PreparedStatement p=statement(c,"SELECT (SELECT COUNT(*) FROM LOOP_MESSAGES WHERE SESSION_ID = ?) + (SELECT COUNT(*) FROM LOOP_QUESTIONS WHERE SESSION_ID = ?) FROM DUAL")) {
                p.setLong(1,original.id()); p.setLong(2,original.id());
                try(ResultSet r=p.executeQuery()) { r.next(); if(r.getLong(1)>0) throw new SQLException("Related conversations or questions exist.","23000",2292); }
            }
            try(PreparedStatement p=statement(c,"DELETE FROM LOOP_SESSIONS WHERE SESSION_ID = ?")) { p.setLong(1,original.id()); one(p.executeUpdate()); }
            return null;
        });
    }
    private static void requireUnchanged(Connection c,LearningSession original) throws SQLException {
        LearningSession current=find(c,original.id(),true);
        if(!Objects.equals(current.userId(),original.userId()) || current.topicId()!=original.topicId()
                || !Objects.equals(current.title(),original.title()) || current.status()!=original.status()
                || !Objects.equals(current.startedAt(),original.startedAt())) throw changed();
    }
    private static LearningSession find(Connection c,long id,boolean lock) throws SQLException {
        String sql=lock ? "SELECT SESSION_ID, USER_ID, TOPIC_ID, TITLE, STARTED_AT, STATUS FROM LOOP_SESSIONS WHERE SESSION_ID = ? FOR UPDATE WAIT 5"
                : JOINED+" WHERE S.SESSION_ID = ?";
        try(PreparedStatement p=statement(c,sql)) { p.setLong(1,id); try(ResultSet r=p.executeQuery()) { if(!r.next()) throw changed(); return read(r,!lock); } }
    }
    private static LearningSession read(ResultSet r,boolean joined) throws SQLException {
        return new LearningSession(r.getLong("SESSION_ID"),r.getString("USER_ID"),joined?r.getString("USER_NAME"):null,
                r.getLong("TOPIC_ID"),joined?r.getString("TOPIC_NAME"):null,r.getString("TITLE"),
                r.getObject("STARTED_AT",OffsetDateTime.class),Status.fromCode(r.getString("STATUS")));
    }
}
