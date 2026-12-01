package com.loopai.view;

import com.loopai.model.Member;
import com.loopai.model.Topic;
import com.loopai.model.LearningSession;
import com.loopai.model.LearningSession.Status;
import com.loopai.repository.MemberRepository;
import com.loopai.repository.TopicRepository;
import com.loopai.repository.SessionRepository;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicComboBoxUI;
import javax.swing.plaf.basic.BasicButtonUI;
import java.awt.*;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.Callable;

public class SessionPanel extends CrudPanel<LearningSession> {
    private final SessionRepository repository;
    private final MemberRepository members;
    private final TopicRepository topics;
    private final JComboBox<Member> user=new JComboBox<>();
    private final JComboBox<TopicChoice> topic=new JComboBox<>();
    private final JTextField title=new LoopTheme.Field();
    private final JComboBox<Status> state=new JComboBox<>(Status.values());
    private final JLabel lookupHint;
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm");
    private record TopicChoice(long id,String name) { public String toString() { return name; } }
    public SessionPanel(SessionRepository repository,MemberRepository members,TopicRepository topics) {
        super("session","학습 세션","학습의 흐름을 이어가세요","회원과 주제를 연결하고 학습 제목과 진행 상태를 관리하세요.",
                new String[]{"ID","회원","학습 주제","세션 제목","상태","시작일"},
                new Class<?>[]{Long.class,String.class,String.class,String.class,String.class,String.class},
                row->new Object[]{row.id(),(row.userName()==null?row.userId():row.userName()+" ("+row.userId()+")"),
                        row.topicName()==null?Long.toString(row.topicId()):row.topicName(),row.title(),row.status().toString(),
                        row.startedAt()==null?"":DATE.format(row.startedAt().atZoneSameInstant(ZoneId.systemDefault()))});
        this.repository=repository; this.members=members; this.topics=topics;
        columnWidths(45,145,110,220,65,145);
        style(user); style(topic); style(state);
        user.putClientProperty("emptyText","먼저 회원을 등록해 주세요");
        topic.putClientProperty("emptyText","먼저 학습 주제를 등록해 주세요");
        addField(0,"회원 *",user,"sessionUser"); addField(1,"학습 주제 *",topic,"sessionTopic");
        addField(2,"세션 제목 *",title,"sessionTitle"); addField(3,"학습 상태 *",state,"sessionState");
        lookupHint=addHintLabel(8,"회원과 주제는 등록할 때 선택해요.");
        lookupHint.setName("sessionLookupHint"); initialize();
    }
    protected Object key(LearningSession row) { return row.id(); }
    protected Loaded<LearningSession> fetch() throws Exception {
        List<Member> users=members.findAll(); List<Topic> subjects=topics.findAll(); List<LearningSession> rows=repository.findAll();
        return new Loaded<>(rows,()->{
            user.setPopupVisible(false); topic.setPopupVisible(false);
            user.setModel(new DefaultComboBoxModel<>(users.toArray(Member[]::new)));
            topic.setModel(new DefaultComboBoxModel<>(subjects.stream().map(t->new TopicChoice(t.id(),t.name())).toArray(TopicChoice[]::new)));
            lookupHint.setText(users.isEmpty()?"회원 관리에서 먼저 회원을 등록해 주세요.":subjects.isEmpty()?"주제 관리에서 먼저 학습 주제를 등록해 주세요.":"회원과 주제는 등록할 때 선택해요.");
        });
    }
    protected Callable<LearningSession> saveOperation(LearningSession original) {
        String text=title.getText(); Status selectedState=(Status)state.getSelectedItem();
        if(text.isBlank()) throw new IllegalArgumentException("세션 제목을 입력해 주세요.");
        if(selectedState==null) throw new IllegalArgumentException("학습 상태를 선택해 주세요.");
        if(original!=null) return ()->repository.update(original,text,selectedState);
        Member selectedUser=(Member)user.getSelectedItem(); TopicChoice selectedTopic=(TopicChoice)topic.getSelectedItem();
        if(selectedUser==null) throw new IllegalArgumentException("회원 관리에서 먼저 회원을 등록해 주세요.");
        if(selectedTopic==null) throw new IllegalArgumentException("주제 관리에서 먼저 학습 주제를 등록해 주세요.");
        return ()->repository.create(selectedUser.id(),selectedTopic.id(),text,selectedState);
    }
    protected void remove(LearningSession row) throws Exception { repository.delete(row); }
    protected void showRow(LearningSession row) {
        title.setText(row==null?"":row.title()); state.setSelectedItem(row==null?Status.IN_PROGRESS:row.status());
        if(row==null) { if(user.getItemCount()>0) user.setSelectedIndex(0); if(topic.getItemCount()>0) topic.setSelectedIndex(0); }
        else {
            for(int i=0;i<user.getItemCount();i++) if(user.getItemAt(i).id().equals(row.userId())) { user.setSelectedIndex(i); break; }
            for(int i=0;i<topic.getItemCount();i++) if(topic.getItemAt(i).id()==row.topicId()) { topic.setSelectedIndex(i); break; }
        }
    }
    protected void enableFields(boolean enabled,LearningSession row) {
        user.setEnabled(enabled&&row==null&&user.getItemCount()>0);
        topic.setEnabled(enabled&&row==null&&topic.getItemCount()>0); title.setEnabled(enabled); state.setEnabled(enabled);
    }
    protected boolean canSave() { return selected!=null || user.getItemCount()>0&&topic.getItemCount()>0; }
    protected String linkedMessage() { return "대화나 연습문제가 있는 세션은 삭제할 수 없습니다. 기존 학습 기록을 보호합니다."; }
    private static void style(JComboBox<?> combo) {
        combo.setUI(new BasicComboBoxUI() {
            public void paintCurrentValueBackground(Graphics g,Rectangle bounds,boolean focused) {
                g.setColor(comboBox.isEnabled()?Color.WHITE:LoopTheme.PALE); g.fillRect(bounds.x,bounds.y,bounds.width,bounds.height);
            }
            protected JButton createArrowButton() {
                JButton arrow=new JButton(); arrow.setUI(new BasicButtonUI()); arrow.setOpaque(false); arrow.setContentAreaFilled(false);
                arrow.setIcon(new Icon() {
                    public int getIconWidth(){return 9;} public int getIconHeight(){return 9;}
                    public void paintIcon(Component c,Graphics g,int x,int y){g.setColor(c.isEnabled()?LoopTheme.INK:LoopTheme.MUTED);g.fillPolygon(new int[]{x+1,x+7,x+4},new int[]{y+3,y+3,y+7},3);}
                });
                arrow.setFocusPainted(false); arrow.setBorder(new EmptyBorder(0,4,0,5)); return arrow;
            }
        });
        combo.setBackground(Color.WHITE); combo.setForeground(LoopTheme.INK); combo.setBorder(new LoopTheme.FieldBorder());
        UIManager.put("ComboBox.disabledForeground",LoopTheme.MUTED);
        UIManager.put("ComboBox.disabledBackground",LoopTheme.PALE);
        combo.setRenderer(new DefaultListCellRenderer() {
            public Component getListCellRendererComponent(JList<?> list,Object value,int index,boolean selected,boolean focus) {
                super.getListCellRendererComponent(list,value,index,selected,focus); setBorder(new EmptyBorder(index<0?0:7,3,index<0?0:7,3));
                if(index<0&&value==null) { Object hint=combo.getClientProperty("emptyText"); setText(hint==null?"":hint.toString()); }
                setOpaque(index>=0);
                setBackground(selected?LoopTheme.INK:Color.WHITE); setForeground(index<0&&!combo.isEnabled()?LoopTheme.MUTED:selected?Color.WHITE:LoopTheme.INK); return this;
            }
        });
    }
}
