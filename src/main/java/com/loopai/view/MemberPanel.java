package com.loopai.view;

import com.loopai.model.Member;
import com.loopai.repository.MemberRepository;
import javax.swing.*;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.concurrent.Callable;

public class MemberPanel extends CrudPanel<Member> {
    private final MemberRepository repository;
    private final JTextField id=new LoopTheme.Field(), name=new LoopTheme.Field(), email=new LoopTheme.Field();
    private final JPasswordField password=new JPasswordField();
    public MemberPanel(MemberRepository repository) {
        super("member","회원","회원 정보, 한곳에서 관리하세요","아이디와 회원 정보를 확인하고 관리할 수 있어요.",
                new String[]{"아이디","이름","이메일"},new Class<?>[]{String.class,String.class,String.class},
                row->new Object[]{row.id(),row.name(),row.email()});
        this.repository=repository;
        columnWidths(140,160,370);
        password.setBorder(new LoopTheme.FieldBorder());
        password.setEchoChar('●');
        addField(0,"아이디 *",id,"memberId"); addField(1,"이름 *",name,"memberName");
        addField(2,"이메일 *",email,"memberEmail"); addField(3,"신규 비밀번호 *",password,"memberPassword");
        addHint(8,"비밀번호는 신규 등록 시에만 입력해요. (10~128자)");
        initialize();
    }
    protected Object key(Member row) { return row.id(); }
    protected Loaded<Member> fetch() throws SQLException { return new Loaded<>(repository.findAll()); }
    protected Callable<Member> saveOperation(Member original) {
        String user=id.getText(), memberName=name.getText(), address=email.getText();
        if(memberName.isBlank()||address.isBlank()) throw new IllegalArgumentException("이름과 이메일을 입력해 주세요.");
        if(original!=null) return ()->repository.update(original,memberName,address);
        if(!user.strip().matches("[A-Za-z0-9_]{3,50}")) throw new IllegalArgumentException("아이디는 영문·숫자·밑줄 3~50자로 입력해 주세요.");
        char[] secret=password.getPassword();
        if(secret.length<10||secret.length>128) {
            Arrays.fill(secret,'\0'); throw new IllegalArgumentException("신규 비밀번호는 10~128자로 입력해 주세요.");
        }
        password.setText("");
        return ()->{ try { return repository.create(user,secret,memberName,address); } finally { Arrays.fill(secret,'\0'); } };
    }
    protected void remove(Member row) throws SQLException { repository.delete(row); }
    protected void showRow(Member row) {
        id.setText(row==null?"":row.id()); name.setText(row==null?"":row.name()); email.setText(row==null?"":row.email()); password.setText("");
    }
    protected void enableFields(boolean enabled,Member row) {
        id.setEnabled(enabled&&row==null); id.setEditable(row==null); name.setEnabled(enabled); email.setEnabled(enabled); password.setEnabled(enabled&&row==null);
    }
    protected String linkedMessage() { return "학습 세션이나 프롬프트 실험이 있는 회원은 삭제할 수 없습니다. 기존 기록을 보호합니다."; }
}
