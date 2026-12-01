package com.loopai.verification;

import com.loopai.Main;
import com.loopai.model.*;
import com.loopai.model.LearningSession.Status;
import com.loopai.repository.*;
import com.loopai.view.*;
import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

/** Exercises the actual member/session controls with synthetic records, never real credentials. */
public final class ManagementSwingChecks {
    private static int assertions;
    public static void main(String[] args) throws Exception {
        Store store=new Store(); Users users=new Users(store); Sessions sessions=new Sessions(store); Topics topics=new Topics(store);
        JPanel root=edt(()->{ TopicPanel.installTheme(); return Main.createDashboard(topics,users,sessions); });
        waitFor(()->find(root,"refresh",JButton.class).isEnabled()&&find(root,"saveTopic",JButton.class).isEnabled());
        check(users.reads==0&&sessions.reads==0,"management pages load only when opened");
        edt(()->{find(root,"nav1",JButton.class).doClick(0);return null;});
        JButton save=find(root,"memberSave",JButton.class); JTable table=find(root,"memberTable",JTable.class);
        JButton refresh=find(root,"memberRefresh",JButton.class);
        waitFor(()->save.isEnabled()&&refresh.isEnabled());
        check(edt(table::getRowCount)==2,"member page loads real table controls");
        check(edt(table::getColumnCount)==3,"member table never contains password columns");
        JTextField id=find(root,"memberId",JTextField.class), name=find(root,"memberName",JTextField.class), email=find(root,"memberEmail",JTextField.class);
        JPasswordField password=find(root,"memberPassword",JPasswordField.class);
        edt(()->{table.getRowSorter().toggleSortOrder(1);table.setRowSelectionInterval(0,0);return null;});
        check(edt(()->id.getText().equals(table.getValueAt(0,0))),"sorted member selection maps to correct ID");
        check(edt(()->!id.isEditable()&&!password.isEnabled()&&password.getPassword().length==0),"selected profile cannot expose or overwrite password");
        if(args.length==1) render(root,Path.of(args[0],"member-management-preview.png"));
        edt(()->{find(root,"memberNew",JButton.class).doClick(0);id.setText("bad id");name.setText("새 회원");email.setText("new@example.invalid");save.doClick(0);return null;});
        check(users.created==0,"invalid user ID blocked before repository");
        String testSecret=UUID.randomUUID().toString();
        edt(()->{id.setText("new_user");password.setText(testSecret);save.doClick(0);save.doClick(0);return null;});
        waitFor(()->refresh.isEnabled()&&table.getRowCount()==3);
        check(users.created==1,"member register and duplicate click prevention");
        check(edt(()->password.getPassword().length==0&&!password.isEnabled()),"registration clears password field");
        edt(()->{name.setText("새 회원 수정");save.doClick(0);return null;});
        waitFor(()->refresh.isEnabled()&&find(root,"memberStatus",JLabel.class).getText().contains("수정 완료"));
        check(users.updated==1&&store.users.stream().anyMatch(u->u.id().equals("new_user")&&u.name().equals("새 회원 수정")),"profile update persists");
        JTextField memberSearch=find(root,"memberSearch",JTextField.class);
        edt(()->{memberSearch.setText("[");return null;});check(edt(table::getRowCount)==0,"member search is literal");
        edt(()->{memberSearch.setText("");find(root,"nav2",JButton.class).doClick(0);return null;});
        JButton sessionSave=find(root,"sessionSave",JButton.class), sessionRefresh=find(root,"sessionRefresh",JButton.class);
        JTable sessionTable=find(root,"sessionTable",JTable.class); JTextField title=find(root,"sessionTitle",JTextField.class);
        JComboBox<?> user=find(root,"sessionUser",JComboBox.class), topic=find(root,"sessionTopic",JComboBox.class), state=find(root,"sessionState",JComboBox.class);
        waitFor(()->sessionSave.isEnabled()&&sessionRefresh.isEnabled());
        check(edt(()->user.getItemCount()==3&&topic.getItemCount()==3),"session lookups include newly registered members and topics");
        edt(()->{sessionTable.setRowSelectionInterval(0,0);return null;});
        check(edt(()->!user.isEnabled()&&!topic.isEnabled()),"existing session ownership is immutable");
        if(args.length==1) render(root,Path.of(args[0],"session-management-preview.png"));
        edt(()->{
            find(root,"sessionNew",JButton.class).doClick(0);
            for(int i=0;i<user.getItemCount();i++) if(((Member)user.getItemAt(i)).id().equals("new_user")) user.setSelectedIndex(i);
            topic.setSelectedIndex(1);title.setText("새 학습 세션");sessionSave.doClick(0);sessionSave.doClick(0);return null;
        });
        waitFor(()->sessionRefresh.isEnabled()&&sessionTable.getRowCount()==2);
        check(sessions.created==1,"session register and duplicate click prevention");
        LearningSession created=store.sessions.stream().filter(s->s.id()==100).findFirst().orElseThrow();
        edt(()->{title.setText("학습 세션 수정");state.setSelectedItem(Status.COMPLETED);sessionSave.doClick(0);return null;});
        waitFor(()->sessionRefresh.isEnabled()&&find(root,"sessionStatus",JLabel.class).getText().contains("수정 완료"));
        LearningSession revised=store.sessions.stream().filter(s->s.id()==100).findFirst().orElseThrow();
        check(revised.status()==Status.COMPLETED&&revised.title().equals("학습 세션 수정"),"session title and state editing");
        check(revised.userId().equals(created.userId())&&revised.topicId()==created.topicId()&&revised.startedAt().equals(created.startedAt()),"session edit preserves parent keys and start time");
        JTextField sessionSearch=find(root,"sessionSearch",JTextField.class);
        edt(()->{sessionSearch.setText("[");return null;});check(edt(sessionTable::getRowCount)==0,"session search is literal");
        edt(()->{sessionSearch.setText("");sessionTable.getRowSorter().toggleSortOrder(3);sessionTable.setRowSelectionInterval(0,0);return null;});
        check(edt(()->title.getText().equals(sessionTable.getValueAt(0,3))),"sorted session selection maps to correct record");

        SessionPanel deletion=edt(()->new SessionPanel(sessions,users,topics) { @Override protected boolean confirmDelete(){return true;} });
        edt(()->{deletion.reload();return null;});
        waitFor(()->find(deletion,"sessionSave",JButton.class).isEnabled());
        JTable deletionTable=find(deletion,"sessionTable",JTable.class);
        edt(()->{select(deletionTable,0,1L);find(deletion,"sessionDelete",JButton.class).doClick(0);return null;});
        waitFor(()->find(deletion,"sessionRefresh",JButton.class).isEnabled()&&find(deletion,"sessionStatus",JLabel.class).getText().contains("대화나 연습문제"));
        check(store.sessions.stream().anyMatch(s->s.id()==1),"recorded session deletion is blocked with explanation");
        edt(()->{select(deletionTable,0,100L);find(deletion,"sessionDelete",JButton.class).doClick(0);return null;});
        waitFor(()->find(deletion,"sessionRefresh",JButton.class).isEnabled()&&deletionTable.getRowCount()==1);
        check(store.sessions.size()==1,"unreferenced session deletion updates list");
        MemberPanel memberDeletion=edt(()->new MemberPanel(users) { @Override protected boolean confirmDelete(){return true;} });
        edt(()->{memberDeletion.reload();return null;});waitFor(()->find(memberDeletion,"memberSave",JButton.class).isEnabled());
        JTable memberDeletionTable=find(memberDeletion,"memberTable",JTable.class);
        edt(()->{select(memberDeletionTable,0,"learner01");find(memberDeletion,"memberDelete",JButton.class).doClick(0);return null;});
        waitFor(()->find(memberDeletion,"memberRefresh",JButton.class).isEnabled()&&find(memberDeletion,"memberStatus",JLabel.class).getText().contains("학습 세션이나"));
        check(store.users.stream().anyMatch(u->u.id().equals("learner01")),"member with learning records is preserved");
        edt(()->{select(memberDeletionTable,0,"new_user");find(memberDeletion,"memberDelete",JButton.class).doClick(0);return null;});
        waitFor(()->find(memberDeletion,"memberRefresh",JButton.class).isEnabled()&&memberDeletionTable.getRowCount()==2);
        check(store.users.size()==2,"unreferenced member deletion updates list");
        check(store.backgroundCalls>=12,"all repositories reject EDT execution");
        Store empty=new Store(); empty.users.clear(); empty.sessions.clear();
        Users emptyUsers=new Users(empty); Sessions emptySessions=new Sessions(empty);
        SessionPanel emptyPanel=edt(()->new SessionPanel(emptySessions,emptyUsers,new Topics(empty)));
        edt(()->{emptyPanel.reload();return null;});
        waitFor(()->find(emptyPanel,"sessionRefresh",JButton.class).isEnabled()&&find(emptyPanel,"sessionStatus",JLabel.class).getText().contains("조회 완료"));
        JComboBox<?> emptyChoice=find(emptyPanel,"sessionUser",JComboBox.class);
        check(edt(()->emptyChoice.getItemCount()==0&&!emptyChoice.isEnabled()),"empty member dropdown is disabled");
        check(edt(()->!find(emptyPanel,"sessionSave",JButton.class).isEnabled()),"session creation is disabled without members");
        check(edt(()->find(emptyPanel,"sessionLookupHint",JLabel.class).getText().contains("회원 관리")),"empty state explains where to register a member");
        check(edt(()->placeholder(emptyChoice).contains("먼저 회원")),"empty member selector displays a meaningful placeholder");
        empty.users.add(new Member("ready_user","새 회원","ready@example.invalid"));
        edt(()->{emptyPanel.reload();return null;});
        waitFor(()->find(emptyPanel,"sessionRefresh",JButton.class).isEnabled()&&emptyChoice.getItemCount()==1);
        check(edt(()->emptyChoice.isEnabled()&&find(emptyPanel,"sessionSave",JButton.class).isEnabled()),"refresh enables creation after a member is registered");
        SessionPanel noTopics=edt(()->new SessionPanel(emptySessions,emptyUsers,new TopicRepository(){public List<Topic>findAll(){return List.of();}}));
        edt(()->{noTopics.reload();return null;});
        waitFor(()->find(noTopics,"sessionRefresh",JButton.class).isEnabled()&&find(noTopics,"sessionStatus",JLabel.class).getText().contains("조회 완료"));
        check(edt(()->!find(noTopics,"sessionTopic",JComboBox.class).isEnabled()&&!find(noTopics,"sessionSave",JButton.class).isEnabled()),"empty topic list also blocks registration");
        check(edt(()->find(noTopics,"sessionLookupHint",JLabel.class).getText().contains("주제 관리")),"missing topic guidance is visible");
        System.out.println("MANAGEMENT_SWING_CHECKS=PASS assertions="+assertions);
    }
    private static void select(JTable table,int column,Object key) { for(int r=0;r<table.getRowCount();r++) if(Objects.equals(table.getValueAt(r,column),key)) {table.setRowSelectionInterval(r,r);return;} throw new AssertionError("Expected row missing"); }
    private static void check(boolean condition,String label) {assertions++;if(!condition)throw new AssertionError(label);}
    @SuppressWarnings({"unchecked","rawtypes"})
    private static String placeholder(JComboBox<?> combo) {
        return ((JLabel)((ListCellRenderer)combo.getRenderer()).getListCellRendererComponent(new JList<>(),null,-1,false,false)).getText();
    }
    private static <T>T edt(Callable<T> action)throws Exception {
        AtomicReference<T> result=new AtomicReference<>();AtomicReference<Throwable> failure=new AtomicReference<>();
        SwingUtilities.invokeAndWait(()->{try{result.set(action.call());}catch(Throwable error){failure.set(error);}});
        if(failure.get()!=null)throw new AssertionError("EDT failure",failure.get());return result.get();
    }
    private static void waitFor(Callable<Boolean> condition)throws Exception {long end=System.nanoTime()+12_000_000_000L;while(!edt(condition)){if(System.nanoTime()>end)throw new AssertionError("Swing check timed out");Thread.sleep(20);}}
    private static <T extends Component>T find(Container parent,String name,Class<T> type) {
        T found=maybe(parent,name,type);if(found==null)throw new AssertionError("Missing control: "+name);return found;
    }
    private static <T extends Component>T maybe(Container parent,String name,Class<T> type) {
        if(name.equals(parent.getName())&&type.isInstance(parent))return type.cast(parent);
        for(Component c:parent.getComponents()) {if(name.equals(c.getName())&&type.isInstance(c))return type.cast(c);if(c instanceof Container child){T result=maybe(child,name,type);if(result!=null)return result;}}return null;
    }
    private static void render(JPanel root,Path path)throws Exception {
        edt(()->{
            root.setSize(1360,880);layout(root);BufferedImage image=new BufferedImage(1360,880,BufferedImage.TYPE_INT_RGB);Graphics2D g=image.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);root.paint(g);
            g.setColor(LoopTheme.INK);g.fillRect(1040,850,300,24);g.setColor(Color.WHITE);g.setFont(new Font("SansSerif",Font.BOLD,10));g.drawString("UI PREVIEW / SYNTHETIC SAMPLE DATA",1053,866);g.dispose();
            Files.createDirectories(path.toAbsolutePath().getParent());ImageIO.write(image,"png",path.toFile());return null;
        });
    }
    private static void layout(Container c){c.doLayout();for(Component child:c.getComponents())if(child instanceof Container nested)layout(nested);}
    private static final class Store {
        final List<Member> users=new ArrayList<>(List.of(new Member("learner01","샘플 학습자","student01@example.invalid"),new Member("learner02","학습자 2","student02@example.invalid")));
        final List<Topic> topics=List.of(new Topic(1,"데이터베이스","SQL과 정규화"),new Topic(2,"Java","객체지향 프로그래밍"),new Topic(3,"인공지능","머신러닝과 모델 평가"));
        final List<LearningSession> sessions=new ArrayList<>(List.of(new LearningSession(1,"learner01","샘플 학습자",1,"데이터베이스","기본키와 외래키 이해하기",OffsetDateTime.parse("2026-12-01T14:30:00+09:00"),Status.IN_PROGRESS)));
        int backgroundCalls;
        synchronized void background(){if(SwingUtilities.isEventDispatchThread())throw new AssertionError("Database work on EDT");backgroundCalls++;}
    }
    private static final class Users extends MemberRepository {
        final Store store;volatile int reads,created,updated;
        Users(Store s){store=s;}
        public synchronized List<Member>findAll(){store.background();reads++;return List.copyOf(store.users);}
        public synchronized Member create(String id,char[] password,String name,String email){store.background();created++;Member u=new Member(id,name,email);store.users.add(u);return u;}
        public synchronized Member update(Member old,String name,String email){store.background();updated++;Member u=new Member(old.id(),name,email);store.users.remove(old);store.users.add(u);return u;}
        public synchronized void delete(Member old)throws SQLException{store.background();if(store.sessions.stream().anyMatch(s->s.userId().equals(old.id())))throw new SQLException("Protected","23000",2292);store.users.remove(old);}
    }
    private static final class Sessions extends SessionRepository {
        final Store store;volatile int reads,created;
        Sessions(Store s){store=s;}
        public synchronized List<LearningSession>findAll(){store.background();reads++;return List.copyOf(store.sessions);}
        public synchronized LearningSession create(String user,long topic,String title,Status state){store.background();created++;
            Member u=store.users.stream().filter(m->m.id().equals(user)).findFirst().orElseThrow();Topic t=store.topics.stream().filter(x->x.id()==topic).findFirst().orElseThrow();
            LearningSession s=new LearningSession(100,user,u.name(),topic,t.name(),title,OffsetDateTime.parse("2026-12-01T15:00:00+09:00"),state);store.sessions.add(s);return s;
        }
        public synchronized LearningSession update(LearningSession old,String title,Status state){store.background();LearningSession s=new LearningSession(old.id(),old.userId(),old.userName(),old.topicId(),old.topicName(),title,old.startedAt(),state);store.sessions.remove(old);store.sessions.add(s);return s;}
        public synchronized void delete(LearningSession old)throws SQLException{store.background();if(old.id()==1)throw new SQLException("Protected","23000",2292);store.sessions.remove(old);}
    }
    private static final class Topics extends TopicRepository {
        final Store store;Topics(Store s){store=s;}
        public List<Topic>findAll(){store.background();return store.topics;}
    }
}
