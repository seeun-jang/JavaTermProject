package com.loopai.verification;

import com.loopai.model.*;
import com.loopai.model.LearningSession.Status;
import com.loopai.repository.*;
import com.loopai.security.PasswordHasher;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.sql.*;
import java.time.OffsetDateTime;
import java.util.*;

/** Real repository methods over a transactional JDBC model; never connects to Oracle. */
public final class ManagementChecks {
    private static int assertions;
    public static void main(String[] args) throws Exception {
        FakeDb db=new FakeDb(); MemberRepository users=new MemberRepository(db::open); SessionRepository sessions=new SessionRepository(db::open);
        char[] secret=UUID.randomUUID().toString().toCharArray();
        String first=PasswordHasher.hash(secret), second=PasswordHasher.hash(secret);
        check(!first.equals(second),"random salt per password"); check(PasswordHasher.verify(secret,first),"PBKDF2 password verifies");
        check(!PasswordHasher.verify("incorrect-test-input".toCharArray(),first),"wrong password rejected");
        check(!PasswordHasher.verify(secret,"invalid"),"malformed hash rejected");
        Member created=users.create("test_user",secret,"테스트 회원","member@example.invalid");
        check(users.findAll().equals(List.of(created)),"member create and read");
        check(PasswordHasher.verify(secret,db.state.hashes.get(created.id())),"database receives protected hash");
        check(!db.sql.stream().filter(s->s.startsWith("SELECT USER_ID")).anyMatch(s->s.contains("PASSWORD_HASH")),"member SELECT excludes password hashes");
        String savedHash=db.state.hashes.get(created.id());
        Member revised=users.update(created,"수정 회원","updated@example.invalid");
        check(db.state.hashes.get(created.id()).equals(savedHash),"profile update preserves password");
        expect(()->users.update(created,"Stale","stale@example.invalid"),"40001",0);
        check(users.findAll().contains(revised),"stale profile update preserves current row");
        expect(()->users.create("test_user",secret,"Duplicate","duplicate@example.invalid"),null,1);
        int opens=db.opened;
        invalid(()->users.create("bad id",secret,"Name","a@example.invalid"));
        invalid(()->users.create("valid_user",secret,"Name","bad-email"));
        invalid(()->users.update(revised,"가".repeat(20),"a@example.invalid"));
        check(opens==db.opened,"invalid member input rejected before connection");
        LearningSession session=sessions.create(revised.id(),1,"임시 학습",Status.IN_PROGRESS);
        check(sessions.findAll().contains(session),"session create and joined read");
        check(session.startedAt().getOffset().getTotalSeconds()==9*3600,"timestamp offset preserved");
        expect(()->users.delete(revised),null,2292);
        check(db.state.users.containsKey(revised.id())&&db.state.sessions.containsKey(session.id()),"member deletion protects learning records");
        LearningSession updated=sessions.update(session,"완료 학습",Status.COMPLETED);
        check(updated.userId().equals(session.userId())&&updated.topicId()==session.topicId()&&updated.startedAt().equals(session.startedAt()),"session update preserves ownership and date");
        check(updated.status()==Status.COMPLETED,"session state update");
        expect(()->sessions.delete(session),"40001",0);
        db.state.questionSessions.add(updated.id());
        expect(()->sessions.delete(updated),null,2292);
        check(db.state.sessions.containsKey(updated.id()),"session deletion protects questions");
        db.state.questionSessions.clear();
        db.failWrite=true;
        expect(()->sessions.update(updated,"Failed",Status.STOPPED),null,1031);
        check(sessions.findAll().contains(updated),"failed SQL rolls back");
        sessions.delete(updated); check(sessions.findAll().isEmpty(),"empty session deletion");
        db.state.experimentUsers.add(revised.id()); expect(()->users.delete(revised),null,2292); db.state.experimentUsers.clear();
        users.delete(revised); check(users.findAll().isEmpty(),"unreferenced member deletion");
        db.missingKey=true;
        Member owner=users.create("owner_user",secret,"Owner","owner@example.invalid");
        expect(()->sessions.create(owner.id(),1,"Missing generated ID",Status.IN_PROGRESS),"HY000",0);
        check(db.state.sessions.isEmpty(),"missing generated session key rolls back");
        Arrays.fill(secret,'\0');
        check(db.opened==db.closed,"all connections closed"); check(db.statements==db.closedStatements,"all statements closed"); check(db.results==db.closedResults,"all results closed");
        check(db.rollbacks>=8,"failure paths roll back");
        System.out.println("MANAGEMENT_REPOSITORY_CHECKS=PASS assertions="+assertions);
    }
    @FunctionalInterface private interface Action { void run() throws Exception; }
    private static void invalid(Action action) throws Exception { try { action.run(); throw new AssertionError("Invalid input accepted"); } catch(IllegalArgumentException expected) { assertions++; } }
    private static void expect(Action action,String state,int code) throws Exception {
        try { action.run(); throw new AssertionError("Expected SQL protection"); }
        catch(SQLException expected) { check(state==null?expected.getErrorCode()==code:state.equals(expected.getSQLState()),"expected SQL failure"); }
    }
    private static void check(boolean condition,String label) { assertions++; if(!condition) throw new AssertionError(label); }
    private static final class State {
        final Map<String,Member> users=new TreeMap<>(); final Map<String,String> hashes=new HashMap<>(); final Map<Long,LearningSession> sessions=new TreeMap<>();
        final Set<Long> questionSessions=new HashSet<>(); final Set<String> experimentUsers=new HashSet<>();
        State copy() { State s=new State(); s.users.putAll(users);s.hashes.putAll(hashes);s.sessions.putAll(sessions);s.questionSessions.addAll(questionSessions);s.experimentUsers.addAll(experimentUsers);return s; }
    }
    private static final class FakeDb {
        State state=new State(); long nextId=10; int opened,closed,statements,closedStatements,results,closedResults,rollbacks;
        boolean failWrite,missingKey; final List<String> sql=new ArrayList<>();
        Connection open() {
            opened++; State[] local={state.copy()};
            return proxy(Connection.class,(o,m,a)->switch(m.getName()) {
                case "setAutoCommit" -> null;
                case "prepareStatement" -> statement(local,(String)a[0]);
                case "commit" -> { state=local[0].copy(); yield null; }
                case "rollback" -> { local[0]=state.copy(); rollbacks++; yield null; }
                case "close" -> { closed++; yield null; }
                default -> throw new AssertionError("Unexpected connection method: "+m.getName());
            });
        }
        private PreparedStatement statement(State[] local,String query) {
            statements++;sql.add(query);Map<Integer,Object> p=new HashMap<>();long[] key={0};
            return proxy(PreparedStatement.class,(o,m,a)->switch(m.getName()) {
                case "setQueryTimeout" -> null;
                case "setString","setLong" -> { p.put((Integer)a[0],a[1]); yield null; }
                case "executeQuery" -> {
                    List<Map<String,Object>> rows=new ArrayList<>(); State s=local[0];
                    if(query.startsWith("SELECT (SELECT COUNT(*) FROM LOOP_SESSIONS")) {
                        long count=s.sessions.values().stream().filter(x->x.userId().equals(p.get(1))).count()+(s.experimentUsers.contains(p.get(2))?1:0);
                        rows.add(Map.of("1",count));
                    } else if(query.startsWith("SELECT (SELECT COUNT(*) FROM LOOP_MESSAGES")) rows.add(Map.of("1",s.questionSessions.contains(p.get(1))?1L:0L));
                    else if(query.contains("FROM LOOP_USERS")) {
                        for(Member u:s.users.values()) if(!query.contains("WHERE USER_ID")||u.id().equals(p.get(1))) rows.add(Map.of("USER_ID",u.id(),"NAME",u.name(),"EMAIL",u.email()));
                    } else if(query.contains("FROM LOOP_SESSIONS")) {
                        for(LearningSession x:s.sessions.values()) if(!query.contains("WHERE")||x.id()==(Long)p.get(1)) rows.add(sessionRow(s,x));
                    } else throw new AssertionError("Unexpected query");
                    yield result(rows);
                }
                case "executeUpdate" -> {
                    State s=local[0];
                    if(failWrite) { failWrite=false; throw new SQLException("Injected failure","42000",1031); }
                    if(query.startsWith("INSERT INTO LOOP_USERS")) {
                        String id=(String)p.get(1); if(s.users.containsKey(id)) throw new SQLException("Duplicate","23000",1);
                        s.users.put(id,new Member(id,(String)p.get(3),(String)p.get(4)));s.hashes.put(id,(String)p.get(2));yield 1;
                    }
                    if(query.startsWith("UPDATE LOOP_USERS")) {
                        String id=(String)p.get(3); if(!s.users.containsKey(id)) yield 0;
                        s.users.put(id,new Member(id,(String)p.get(1),(String)p.get(2)));yield 1;
                    }
                    if(query.startsWith("DELETE FROM LOOP_USERS")) { s.hashes.remove((String)p.get(1)); yield s.users.remove((String)p.get(1))==null?0:1; }
                    if(query.startsWith("INSERT INTO LOOP_SESSIONS")) {
                        if(!s.users.containsKey(p.get(1))) throw new SQLException("Missing parent","23000",2291);
                        key[0]=nextId++; LearningSession x=new LearningSession(key[0],(String)p.get(1),null,(Long)p.get(2),null,(String)p.get(3),OffsetDateTime.parse("2026-12-01T12:00:00+09:00"),Status.fromCode((String)p.get(4)));
                        s.sessions.put(x.id(),x);yield 1;
                    }
                    if(query.startsWith("UPDATE LOOP_SESSIONS")) {
                        long id=(Long)p.get(3); LearningSession x=s.sessions.get(id); if(x==null) yield 0;
                        s.sessions.put(id,new LearningSession(id,x.userId(),null,x.topicId(),null,(String)p.get(1),x.startedAt(),Status.fromCode((String)p.get(2))));yield 1;
                    }
                    if(query.startsWith("DELETE FROM LOOP_SESSIONS")) yield s.sessions.remove((Long)p.get(1))==null?0:1;
                    throw new AssertionError("Unexpected mutation");
                }
                case "getGeneratedKeys" -> result(missingKey?List.of():List.of(Map.of("1",key[0])));
                case "close" -> { closedStatements++;yield null; }
                default -> throw new AssertionError("Unexpected statement method: "+m.getName());
            });
        }
        private Map<String,Object> sessionRow(State s,LearningSession x) {
            Map<String,Object> row=new HashMap<>();row.put("SESSION_ID",x.id());row.put("USER_ID",x.userId());row.put("USER_NAME",s.users.get(x.userId()).name());
            row.put("TOPIC_ID",x.topicId());row.put("TOPIC_NAME","SQL");row.put("TITLE",x.title());row.put("STARTED_AT",x.startedAt());row.put("STATUS",x.status().code());return row;
        }
        private ResultSet result(List<Map<String,Object>> rows) {
            results++;int[] index={-1};
            return proxy(ResultSet.class,(o,m,a)->switch(m.getName()) {
                case "next" -> ++index[0]<rows.size();
                case "getString" -> (String)rows.get(index[0]).get(a[0].toString());
                case "getLong" -> ((Number)rows.get(index[0]).get(a[0].toString())).longValue();
                case "getObject" -> rows.get(index[0]).get(a[0].toString());
                case "wasNull" -> false;
                case "close" -> { closedResults++;yield null; }
                default -> throw new AssertionError("Unexpected result method: "+m.getName());
            });
        }
    }
    @SuppressWarnings("unchecked") private static <T>T proxy(Class<T> type,InvocationHandler handler) { return (T)Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},handler); }
}
