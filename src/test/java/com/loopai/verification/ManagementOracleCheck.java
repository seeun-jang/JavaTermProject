package com.loopai.verification;

import com.loopai.config.DatabaseConnection;
import com.loopai.model.Member;
import com.loopai.model.Topic;
import com.loopai.model.LearningSession;
import com.loopai.model.LearningSession.Status;
import com.loopai.repository.*;
import com.loopai.security.PasswordHasher;
import java.sql.*;
import java.util.*;
import java.util.logging.LogManager;

/** Real Oracle checks touch only new temporary rows and always roll back. */
public final class ManagementOracleCheck {
    private static String step="CONNECT";
    private static final String[] TABLES={"LOOP_USERS","LOOP_TOPICS","LOOP_SESSIONS","LOOP_MESSAGES","LOOP_QUESTIONS","LOOP_ATTEMPTS","LOOP_PROMPT_EXPERIMENTS","LOOP_EXPERIMENT_RESULTS"};
    public static void main(String[] args) {
        LogManager.getLogManager().reset(); DriverManager.setLoginTimeout(10);
        System.setProperty("oracle.net.CONNECT_TIMEOUT","10000"); System.setProperty("oracle.jdbc.ReadTimeout","20000");
        if(args.length!=1||!args[0].equals("--crud")) { System.out.println("Use --crud for rollback-only member/session verification."); System.exit(2); }
        char[] password=(UUID.randomUUID().toString()+"!aB9").toCharArray();
        try(Connection c=DatabaseConnection.getConnection()) {
            c.setAutoCommit(false);
            TopicRepository.ConnectionFactory borrowed=()->OracleCrudCheck.borrow(c);
            MemberRepository users=new MemberRepository(borrowed);
            SessionRepository sessions=new SessionRepository(borrowed);
            TopicRepository topics=new TopicRepository(borrowed);
            Map<String,Long> counts=counts(c);
            List<Member> originalUsers=users.findAll(); List<LearningSession> originalSessions=sessions.findAll(); List<Topic> originalTopics=topics.findAll();
            try {
                String marker="gui_"+UUID.randomUUID().toString().replace("-","").substring(0,16);
                step="MEMBER_CREATE";
                Member member=users.create(marker,password,"Temporary member",marker+"@example.invalid");
                require(users.findAll().contains(member));
                try(PreparedStatement p=c.prepareStatement("SELECT PASSWORD_HASH FROM LOOP_USERS WHERE USER_ID = ?")) {
                    p.setString(1,member.id()); try(ResultSet r=p.executeQuery()) { require(r.next()); require(PasswordHasher.verify(password,r.getString(1))); }
                }
                System.out.println("ORACLE_MEMBER_CREATE_READ_PASSWORD_PROTECTION=PASS");
                step="MEMBER_UPDATE";
                Member revised=users.update(member,"Updated member",marker+".updated@example.invalid");
                require(users.findAll().contains(revised));
                try(PreparedStatement p=c.prepareStatement("SELECT PASSWORD_HASH FROM LOOP_USERS WHERE USER_ID = ?")) {
                    p.setString(1,member.id()); try(ResultSet r=p.executeQuery()) { require(r.next()); require(PasswordHasher.verify(password,r.getString(1))); }
                }
                System.out.println("ORACLE_MEMBER_UPDATE_PASSWORD_PRESERVED=PASS");
                step="MEMBER_STALE_PROTECTION";
                expectSql(()->users.update(member,"Must not overwrite",marker+"@example.invalid"),"40001",0);
                Topic topic=originalTopics.isEmpty()?topics.create(null,"GUI_CHECK_"+marker,null):originalTopics.get(0);
                step="SESSION_CREATE";
                LearningSession created=sessions.create(revised.id(),topic.id(),"Temporary session",Status.IN_PROGRESS);
                require(sessions.findAll().contains(created)); require(created.startedAt()!=null);
                System.out.println("ORACLE_SESSION_CREATE_READ=PASS");
                step="MEMBER_CASCADE_PROTECTION";
                expectSql(()->users.delete(revised),null,2292);
                require(users.findAll().contains(revised)); require(sessions.findAll().contains(created));
                System.out.println("ORACLE_MEMBER_CASCADE_DELETE_BLOCKED=PASS");
                step="SESSION_UPDATE";
                LearningSession completed=sessions.update(created,"Updated session",Status.COMPLETED);
                LearningSession stopped=sessions.update(completed,"Stopped session",Status.STOPPED);
                require(stopped.startedAt().equals(created.startedAt())&&stopped.userId().equals(created.userId())&&stopped.topicId()==created.topicId());
                require(sessions.findAll().contains(stopped));
                System.out.println("ORACLE_SESSION_UPDATE_STATES_AND_OWNERSHIP=PASS");
                step="SESSION_STALE_PROTECTION";
                expectSql(()->sessions.update(created,"Must not overwrite",Status.IN_PROGRESS),"40001",0);
                step="SESSION_CASCADE_PROTECTION";
                long questionId;
                try(PreparedStatement p=c.prepareStatement("INSERT INTO LOOP_QUESTIONS (SESSION_ID, CONTENT, ANSWER) VALUES (?, ?, ?)",new String[]{"QUESTION_ID"})) {
                    p.setLong(1,stopped.id()); p.setString(2,"Temporary verification question"); p.setString(3,"Temporary verification answer"); require(p.executeUpdate()==1);
                    try(ResultSet keys=p.getGeneratedKeys()) { require(keys.next()); questionId=keys.getLong(1); }
                }
                expectSql(()->sessions.delete(stopped),null,2292);
                require(sessions.findAll().contains(stopped));
                System.out.println("ORACLE_SESSION_CASCADE_DELETE_BLOCKED=PASS");
                try(PreparedStatement p=c.prepareStatement("DELETE FROM LOOP_QUESTIONS WHERE QUESTION_ID = ? AND SESSION_ID = ?")) {
                    p.setLong(1,questionId); p.setLong(2,stopped.id()); require(p.executeUpdate()==1);
                }
                step="SESSION_DELETE"; sessions.delete(stopped);
                require(sessions.findAll().stream().noneMatch(s->s.id()==stopped.id()));
                System.out.println("ORACLE_SESSION_DELETE_READ=PASS");
                step="MEMBER_DELETE"; users.delete(revised);
                require(users.findAll().stream().noneMatch(u->u.id().equals(revised.id())));
                System.out.println("ORACLE_MEMBER_DELETE_READ=PASS");
            } finally { step="ROLLBACK_"+step; c.rollback(); }
            step="PRESERVATION";
            require(counts(c).equals(counts)); require(users.findAll().equals(originalUsers));
            require(sessions.findAll().equals(originalSessions)); require(topics.findAll().equals(originalTopics));
            c.rollback();
            System.out.println("ORACLE_ALL_EIGHT_TABLE_COUNTS_PRESERVED=PASS");
            System.out.println("ORACLE_EXISTING_MEMBERS_SESSIONS_TOPICS_PRESERVED=PASS");
            System.out.println("MANAGEMENT_ORACLE=PASS (rolled back; no test rows committed)");
        } catch(SQLException failure) {
            System.out.printf("MANAGEMENT_ORACLE=FAILED step=%s code=%d state=%s%n",step,failure.getErrorCode(),failure.getSQLState()); System.exit(2);
        } catch(RuntimeException | AssertionError failure) {
            System.out.println("MANAGEMENT_ORACLE=FAILED step="+step+" validation did not complete"); System.exit(2);
        } finally { Arrays.fill(password,'\0'); }
    }
    private static Map<String,Long> counts(Connection c) throws SQLException {
        Map<String,Long> result=new LinkedHashMap<>();
        for(String table:TABLES) try(PreparedStatement p=c.prepareStatement("SELECT COUNT(*) FROM "+table);ResultSet r=p.executeQuery()) { r.next(); result.put(table,r.getLong(1)); }
        return result;
    }
    @FunctionalInterface private interface SqlAction { void run() throws SQLException; }
    private static void expectSql(SqlAction action,String state,int code) throws SQLException {
        try { action.run(); throw new AssertionError("Expected protection did not apply."); }
        catch(SQLException expected) { require(state==null?expected.getErrorCode()==code:state.equals(expected.getSQLState())); }
    }
    private static void require(boolean condition) { if(!condition) throw new AssertionError("Verification failed."); }
}
