package com.loopai;

import com.loopai.repository.TopicRepository;
import com.loopai.repository.MemberRepository;
import com.loopai.repository.SessionRepository;
import com.loopai.view.LoopTheme;
import com.loopai.view.TopicPanel;
import com.loopai.view.MemberPanel;
import com.loopai.view.SessionPanel;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicTabbedPaneUI;
import java.awt.*;
import java.sql.DriverManager;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class Main {
    private Main() { }
    public static void main(String[] args) {
        DriverManager.setLoginTimeout(10);
        System.setProperty("oracle.net.CONNECT_TIMEOUT", "10000");
        System.setProperty("oracle.jdbc.ReadTimeout", "20000");
        Logger.getLogger("oracle").setLevel(Level.OFF);
        SwingUtilities.invokeLater(() -> {
            TopicPanel.installTheme();
            JFrame frame = new JFrame("LOOP AI Manager");
            frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
            frame.setContentPane(createDashboard(new TopicRepository()));
            Rectangle bounds = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
            int width = Math.min(1380, bounds.width - 32);
            int height = Math.min(920, bounds.height - 40);
            frame.setMinimumSize(new Dimension(Math.min(1080,width), Math.min(740,height)));
            frame.setSize(width,height);
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        });
    }
    public static JPanel createDashboard(TopicRepository repository) {
        return createDashboard(repository,new MemberRepository(),new SessionRepository());
    }
    public static JPanel createDashboard(TopicRepository repository,MemberRepository members,SessionRepository sessions) {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(LoopTheme.BACKGROUND);
        root.setBorder(new EmptyBorder(0,24,8,24));
        JTabbedPane pages = new JTabbedPane();
        pages.setName("workspacePages");
        pages.setOpaque(false);
        pages.setBorder(new EmptyBorder(0,0,0,0));
        pages.setUI(new BasicTabbedPaneUI() {
            @Override protected int calculateTabAreaHeight(int p,int r,int h) { return 0; }
            @Override protected int calculateTabAreaWidth(int p,int r,int w) { return 0; }
            @Override protected void paintTabArea(Graphics g,int p,int i) { }
            @Override protected void paintContentBorder(Graphics g,int p,int i) { }
        });
        pages.addTab("주제 관리",new TopicPanel(repository));
        MemberPanel memberPanel=new MemberPanel(members);
        SessionPanel sessionPanel=new SessionPanel(sessions,members,repository);
        pages.addTab("회원 관리",memberPanel);
        pages.addTab("학습 세션",sessionPanel);
        JPanel header = LoopTheme.clearPanel(new BorderLayout(20,0));
        header.setBorder(new EmptyBorder(26,0,24,0));
        JPanel brand = LoopTheme.clearPanel(new BorderLayout(14,0));
        brand.add(new JLabel(new LoopTheme.Logo(56)),BorderLayout.WEST);
        JPanel wordmark = LoopTheme.clearPanel(new GridLayout(2,1));
        wordmark.add(LoopTheme.label("LOOP AI",25,true,LoopTheme.INK));
        wordmark.add(LoopTheme.label("질문에서 이해까지, 배움을 연결하다.",11,false,LoopTheme.MUTED));
        brand.add(wordmark,BorderLayout.CENTER);
        header.add(brand,BorderLayout.WEST);
        JPanel navigation = LoopTheme.clearPanel(new FlowLayout(FlowLayout.RIGHT,8,7));
        String[] titles = {"주제 관리","회원 관리","학습 세션"};
        JButton[] buttons = new JButton[titles.length];
        for(int i=0;i<titles.length;i++) {
            final int index=i;
            buttons[i]=new LoopTheme.Button(titles[i],false);
            buttons[i].setName("nav"+i);
            buttons[i].addActionListener(event -> pages.setSelectedIndex(index));
            buttons[i].setSelected(i==0);
            navigation.add(buttons[i]);
        }
        pages.addChangeListener(event -> {
            for(int i=0;i<buttons.length;i++) buttons[i].setSelected(i==pages.getSelectedIndex());
            if(pages.getSelectedIndex()==1) memberPanel.reload();
            if(pages.getSelectedIndex()==2) sessionPanel.reload();
        });
        JLabel profile=LoopTheme.label("관리자",12,true,LoopTheme.INK);
        profile.setBorder(new EmptyBorder(0,18,0,2));
        navigation.add(profile);
        navigation.add(new LoopTheme.Badge("ADMIN"));
        header.add(navigation,BorderLayout.EAST);
        root.add(header,BorderLayout.NORTH);
        root.add(pages,BorderLayout.CENTER);
        JPanel footer=LoopTheme.clearPanel(new BorderLayout());
        footer.setBorder(new EmptyBorder(15,2,7,2));
        footer.add(LoopTheme.label("LOOP AI · 질문에서 이해까지, 배움을 연결하다.",10,false,LoopTheme.MUTED),BorderLayout.WEST);
        footer.add(LoopTheme.label("학습 관리 워크스페이스",10,false,LoopTheme.MUTED),BorderLayout.EAST);
        root.add(footer,BorderLayout.SOUTH);
        return root;
    }
}
