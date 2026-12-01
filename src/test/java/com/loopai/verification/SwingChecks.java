package com.loopai.verification;

import com.loopai.Main;
import com.loopai.model.Topic;
import com.loopai.repository.TopicRepository;
import com.loopai.repository.MemberRepository;
import com.loopai.repository.SessionRepository;
import com.loopai.model.Member;
import com.loopai.model.LearningSession;
import com.loopai.view.TopicPanel;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

/** Exercises actual Swing controls on the EDT, using explicitly synthetic data. */
public final class SwingChecks {
    private static int assertions;

    public static void main(String[] args) throws Exception {
        MemoryRepository repository = new MemoryRepository();
        AtomicReference<JPanel> root = new AtomicReference<>();
        onEdt(() -> {
            TopicPanel.installTheme();
            root.set(Main.createDashboard(repository,
                    new MemberRepository() { @Override public List<Member> findAll() { return List.of(); } },
                    new SessionRepository() { @Override public List<LearningSession> findAll() { return List.of(); } }));
            return null;
        });
        JPanel dashboard = root.get();
        JTable table = find(dashboard, "topicsTable", JTable.class);
        JButton save = find(dashboard, "saveTopic", JButton.class);
        JButton refresh = find(dashboard, "refresh", JButton.class);
        JTextField id = find(dashboard, "topicId", JTextField.class);
        JTextField name = find(dashboard, "topicName", JTextField.class);
        JTextArea description = find(dashboard, "topicDescription", JTextArea.class);
        JTextField search = find(dashboard, "search", JTextField.class);
        JLabel status = find(dashboard, "status", JLabel.class);
        await(() -> refresh.isEnabled() && save.isEnabled());
        check(onEdt(table::getRowCount) == 5, "initial asynchronous query populates table");
        check(onEdt(() -> !table.isCellEditable(0, 1)), "table edits go through validated form");

        onEdt(() -> {
            table.getRowSorter().toggleSortOrder(1);
            table.setRowSelectionInterval(0, 0);
            return null;
        });
        check(onEdt(() -> id.getText().equals(table.getValueAt(0, 0).toString())),
                "sorted view selects the correct database ID");
        check(onEdt(() -> !id.isEditable()), "existing primary key cannot be edited");

        if (args.length == 1) {
            renderPreview(dashboard, Path.of(args[0]));
        }

        onEdt(() -> { search.setText("["); return null; });
        check(onEdt(table::getRowCount) == 0, "search treats regex characters literally");
        onEdt(() -> { search.setText("SQL"); return null; });
        check(onEdt(table::getRowCount) == 1, "local search filters the loaded list");
        onEdt(() -> {
            search.setText("");
            find(dashboard, "newTopic", JButton.class).doClick(0);
            name.setText("   ");
            save.doClick(0);
            return null;
        });
        check(repository.created == 0 && onEdt(() -> status.getText().contains("주제명")),
                "blank names do not call repository");
        onEdt(() -> {
            id.setText("abc"); name.setText("새 주제"); save.doClick(0); return null;
        });
        check(repository.created == 0 && onEdt(() -> status.getText().contains("양의 정수")),
                "invalid IDs do not call repository");

        onEdt(() -> {
            id.setText(""); name.setText("UI 등록 검증"); description.setText("한글 및 줄바꿈\n검증");
            save.doClick(0); save.doClick(0);
            return null;
        });
        await(() -> refresh.isEnabled() && table.getRowCount() == 6);
        check(repository.created == 1, "busy controls prevent duplicate inserts");
        check(onEdt(() -> name.getText().equals("UI 등록 검증") && !id.isEditable()), "created row becomes selection");
        onEdt(() -> { name.setText("UI 수정 검증"); save.doClick(0); return null; });
        await(() -> refresh.isEnabled() && status.getText().contains("수정 완료"));
        check(repository.updated == 1 && repository.rows.stream().anyMatch(t -> t.name().equals("UI 수정 검증")),
                "edit form persists update");

        repository.failNextRead = true;
        onEdt(() -> { refresh.doClick(0); return null; });
        await(() -> refresh.isEnabled() && status.getText().contains("오류 코드"));
        check(onEdt(() -> !save.isEnabled()), "failed connection disables writes");
        check(onEdt(() -> !status.getText().contains("SECRET")), "error display does not reveal raw JDBC message");
        onEdt(() -> { refresh.doClick(0); return null; });
        await(() -> refresh.isEnabled() && save.isEnabled());

        AtomicReference<TopicPanel> deletePanel = new AtomicReference<>();
        onEdt(() -> {
            deletePanel.set(new TopicPanel(repository) {
                @Override protected boolean confirmDelete(Topic topic) { return true; }
            });
            return null;
        });
        JButton delete = find(deletePanel.get(), "deleteTopic", JButton.class);
        JButton deleteRefresh = find(deletePanel.get(), "refresh", JButton.class);
        JTable deleteTable = find(deletePanel.get(), "topicsTable", JTable.class);
        await(() -> deleteRefresh.isEnabled() && deleteTable.getRowCount() == 6);
        onEdt(() -> { deleteTable.setRowSelectionInterval(0, 0); delete.doClick(0); return null; });
        await(() -> deleteRefresh.isEnabled() && deleteTable.getRowCount() == 5);
        check(repository.deleted == 1, "confirmed delete calls repository and updates table");
        check(repository.backgroundCalls >= 7, "all repository calls execute outside the EDT");
        check(onEdt(() -> tabs(dashboard) == 3), "dashboard exposes three extensible management tabs");
        JTabbedPane pages = find(dashboard, "workspacePages", JTabbedPane.class);
        onEdt(() -> { find(dashboard,"nav1",JButton.class).doClick(0); return null; });
        check(onEdt(() -> pages.getSelectedIndex()==1 && find(dashboard,"nav1",JButton.class).isSelected()),
                "member navigation opens its page and active state");
        onEdt(() -> { find(dashboard,"nav2",JButton.class).doClick(0); return null; });
        check(onEdt(() -> pages.getSelectedIndex()==2), "session navigation opens its page");
        onEdt(() -> { find(dashboard,"nav0",JButton.class).doClick(0); return null; });
        check(onEdt(() -> pages.getSelectedIndex()==0 && !find(dashboard,"nav1",JButton.class).isSelected()),
                "topic navigation restores its page without loading another repository");
        onEdt(() -> { dashboard.setSize(1080,700); layoutTree(dashboard); return null; });
        JScrollPane editorScroll = onEdt(() -> (JScrollPane) SwingUtilities.getAncestorOfClass(JScrollPane.class,
                id.getParent().getParent()));
        check(onEdt(() -> editorScroll != null && editorScroll.getVerticalScrollBar().isVisible()
                        && name.getHeight()>0 && save.getHeight()>0),
                "short windows preserve editor controls with vertical scrolling");
        System.out.println("SWING_CHECKS=PASS assertions=" + assertions);
    }

    private static void renderPreview(JPanel dashboard, Path destination) throws Exception {
        onEdt(() -> {
            dashboard.setSize(1320, 860);
            layoutTree(dashboard);
            BufferedImage image = new BufferedImage(1320, 860, BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = image.createGraphics();
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            dashboard.paint(graphics);
            graphics.setColor(new Color(37, 41, 47, 225));
            graphics.fillRect(1020, 831, 280, 24);
            graphics.setColor(Color.WHITE);
            graphics.setFont(new Font("SansSerif", Font.BOLD, 10));
            graphics.drawString("UI PREVIEW  /  SYNTHETIC SAMPLE DATA", 1032, 847);
            graphics.dispose();
            Files.createDirectories(destination.toAbsolutePath().getParent());
            ImageIO.write(image, "png", destination.toFile());
            return null;
        });
    }

    private static void layoutTree(Container parent) {
        parent.doLayout();
        for (Component child : parent.getComponents()) if (child instanceof Container c) layoutTree(c);
    }

    private static int tabs(Container parent) {
        for (Component component : parent.getComponents()) {
            if (component instanceof JTabbedPane pane) return pane.getTabCount();
            if (component instanceof Container child) {
                int count = tabs(child);
                if (count > 0) return count;
            }
        }
        return 0;
    }

    private static <T extends Component> T find(Container parent, String name, Class<T> type) {
        if (name.equals(parent.getName()) && type.isInstance(parent)) return type.cast(parent);
        for (Component component : parent.getComponents()) {
            if (name.equals(component.getName()) && type.isInstance(component)) return type.cast(component);
            if (component instanceof Container child) {
                T result = find(child, name, type, false);
                if (result != null) return result;
            }
        }
        throw new AssertionError("Missing control " + name);
    }

    private static <T extends Component> T find(Container parent, String name, Class<T> type, boolean unused) {
        try { return find(parent, name, type); } catch (AssertionError absent) { return null; }
    }

    private static <T> T onEdt(Callable<T> task) throws Exception {
        AtomicReference<T> result = new AtomicReference<>();
        AtomicReference<Throwable> error = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            try { result.set(task.call()); } catch (Throwable failure) { error.set(failure); }
        });
        if (error.get() != null) throw new AssertionError("EDT check failed", error.get());
        return result.get();
    }

    private static void await(Callable<Boolean> condition) throws Exception {
        long deadline = System.nanoTime() + 10_000_000_000L;
        while (!onEdt(condition)) {
            if (System.nanoTime() > deadline) throw new AssertionError("Swing operation timed out");
            Thread.sleep(20);
        }
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }

    private static final class MemoryRepository extends TopicRepository {
        final List<Topic> rows = new ArrayList<>(List.of(
                new Topic(1, "Java 기초", "변수, 제어문과 메서드의 기본 개념"),
                new Topic(2, "자료구조", "배열, 리스트, 스택과 큐를 활용하는 방법"),
                new Topic(3, "SQL과 데이터베이스", "조회 쿼리와 관계형 데이터 모델링"),
                new Topic(4, "알고리즘 문제 풀이", "단계별 문제 해결과 시간 복잡도"),
                new Topic(5, "객체지향 프로그래밍", "클래스, 상속과 인터페이스 설계")));
        volatile boolean failNextRead;
        int created, updated, deleted, backgroundCalls;

        private void background() {
            if (SwingUtilities.isEventDispatchThread()) throw new AssertionError("Database call on EDT");
            backgroundCalls++;
        }
        @Override public synchronized List<Topic> findAll() throws SQLException {
            background();
            if (failNextRead) {
                failNextRead = false;
                throw new SQLException("SECRET raw connection details", "08006", 17002);
            }
            return List.copyOf(rows);
        }
        @Override public synchronized Topic create(Long id, String name, String description) {
            background(); created++;
            Topic topic = new Topic(id == null ? 100L : id, name.strip(), description);
            rows.add(topic);
            return topic;
        }
        @Override public synchronized Topic update(Topic original, String name, String description) throws SQLException {
            background(); updated++;
            int index = rows.indexOf(original);
            if (index < 0) throw new SQLException("Changed", "40001");
            Topic topic = new Topic(original.id(), name, description);
            rows.set(index, topic);
            return topic;
        }
        @Override public synchronized void delete(Topic original) {
            background(); deleted++;
            rows.removeIf(topic -> topic.id() == original.id() && Objects.equals(topic, original));
        }
    }
}
