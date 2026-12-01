package com.loopai.repository;

import com.loopai.config.DatabaseConnection;
import com.loopai.model.Member;
import com.loopai.security.PasswordHasher;
import java.sql.*;
import java.util.*;

public class MemberRepository extends JdbcRepository {
    public MemberRepository() { this(DatabaseConnection::getConnection); }
    public MemberRepository(TopicRepository.ConnectionFactory factory) { super(factory); }
    public List<Member> findAll() throws SQLException {
        try(Connection c=connections.open();PreparedStatement p=statement(c,"SELECT USER_ID, NAME, EMAIL FROM LOOP_USERS ORDER BY USER_ID");ResultSet r=p.executeQuery()) {
            List<Member> members=new ArrayList<>(); while(r.next()) members.add(read(r)); return List.copyOf(members);
        }
    }
    public Member create(String id,char[] password,String name,String email) throws SQLException {
        String cleanId=required(id,"아이디",50);
        if(!cleanId.matches("[A-Za-z0-9_]{3,50}")) throw new IllegalArgumentException("아이디는 영문·숫자·밑줄 3~50자로 입력해 주세요.");
        String cleanName=required(name,"이름",50), cleanEmail=email(email);
        char[] privateCopy=password==null ? null : password.clone();
        String hash;
        try { hash=PasswordHasher.hash(privateCopy); } finally { if(privateCopy!=null) Arrays.fill(privateCopy,'\0'); }
        return write(c -> {
            try(PreparedStatement p=statement(c,"INSERT INTO LOOP_USERS (USER_ID, PASSWORD_HASH, NAME, EMAIL) VALUES (?, ?, ?, ?)")) {
                p.setString(1,cleanId); p.setString(2,hash); p.setString(3,cleanName); p.setString(4,cleanEmail); one(p.executeUpdate());
            }
            return find(c,cleanId,false);
        });
    }
    /** Profile changes preserve USER_ID and PASSWORD_HASH. */
    public Member update(Member original,String name,String email) throws SQLException {
        Objects.requireNonNull(original);
        String cleanName=required(name,"이름",50), cleanEmail=email(email);
        return write(c -> {
            if(!find(c,original.id(),true).equals(original)) throw changed();
            try(PreparedStatement p=statement(c,"UPDATE LOOP_USERS SET NAME = ?, EMAIL = ? WHERE USER_ID = ?")) {
                p.setString(1,cleanName); p.setString(2,cleanEmail); p.setString(3,original.id()); one(p.executeUpdate());
            }
            return find(c,original.id(),false);
        });
    }
    public void delete(Member original) throws SQLException {
        Objects.requireNonNull(original);
        write(c -> {
            if(!find(c,original.id(),true).equals(original)) throw changed();
            try(PreparedStatement p=statement(c,"SELECT (SELECT COUNT(*) FROM LOOP_SESSIONS WHERE USER_ID = ?) + (SELECT COUNT(*) FROM LOOP_PROMPT_EXPERIMENTS WHERE USER_ID = ?) FROM DUAL")) {
                p.setString(1,original.id()); p.setString(2,original.id());
                try(ResultSet r=p.executeQuery()) { r.next(); if(r.getLong(1)>0) throw new SQLException("Related learning records exist.","23000",2292); }
            }
            try(PreparedStatement p=statement(c,"DELETE FROM LOOP_USERS WHERE USER_ID = ?")) { p.setString(1,original.id()); one(p.executeUpdate()); }
            return null;
        });
    }
    private static Member find(Connection c,String id,boolean lock) throws SQLException {
        try(PreparedStatement p=statement(c,"SELECT USER_ID, NAME, EMAIL FROM LOOP_USERS WHERE USER_ID = ?"+(lock?" FOR UPDATE WAIT 5":""))) {
            p.setString(1,id); try(ResultSet r=p.executeQuery()) { if(!r.next()) throw changed(); return read(r); }
        }
    }
    private static Member read(ResultSet r) throws SQLException { return new Member(r.getString("USER_ID"),r.getString("NAME"),r.getString("EMAIL")); }
    private static String email(String value) {
        String result=required(value,"이메일",254);
        if(!result.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) throw new IllegalArgumentException("올바른 이메일 주소를 입력해 주세요.");
        return result;
    }
}
