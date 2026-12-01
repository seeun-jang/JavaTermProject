package com.loopai.view;

import com.loopai.model.Topic;
import com.loopai.repository.TopicRepository;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

public class TopicPanel extends JPanel {
    public static final Color BACKGROUND = LoopTheme.BACKGROUND;
    public static final Color CHARCOAL = LoopTheme.INK;
    public static final Color MUTED = LoopTheme.MUTED;
    private static final Color LINE = LoopTheme.LINE;
    private static final Color SUCCESS = new Color(49,112,83);
    private static final Color ERROR = new Color(162,60,60);
    private final TopicRepository repository;
    private final TopicTableModel model = new TopicTableModel();
    private final JTable table = new JTable(model);
    private final TableRowSorter<TopicTableModel> sorter = new TableRowSorter<>(model);
    private final JTextField search = new LoopTheme.Field();
    private final JTextField idField = new LoopTheme.Field();
    private final JTextField nameField = new LoopTheme.Field();
    private final JTextArea descriptionField = new JTextArea(4,20);
    private final JButton refreshButton = new LoopTheme.Button("새로고침",false);
    private final JButton newButton = new LoopTheme.Button("+ 새 주제",true);
    private final JButton saveButton = new LoopTheme.Button("주제 등록",true);
    private final JButton deleteButton = new LoopTheme.Button("선택 주제 삭제",false);
    private final JLabel totalValue = new LoopTheme.Badge("—");
    private final JLabel selectedValue = new LoopTheme.Badge("—");
    private final JLabel connectionValue = new LoopTheme.Badge("확인 중");
    private final JLabel listCount = new JLabel("0개 주제");
    private final JLabel formTitle = new JLabel("새 주제 등록");
    private final JLabel formHint = new JLabel("필수 항목을 입력한 뒤 등록해 주세요.");
    private final JLabel status = new JLabel("데이터베이스 연결을 확인하고 있습니다.");
    private Topic selected;
    private boolean busy;
    private boolean connected;
    private boolean suppressSelection;

    public TopicPanel(TopicRepository repository) {
        this.repository=Objects.requireNonNull(repository);
        setName("topicPanel");
        setLayout(new BorderLayout(0,15));
        setOpaque(false);
        setBorder(new EmptyBorder(0,0,0,0));
        add(createHeader(),BorderLayout.NORTH);
        add(createContent(),BorderLayout.CENTER);
        status.setName("status");
        status.setFont(status.getFont().deriveFont(11f));
        status.setForeground(MUTED);
        status.setBorder(new EmptyBorder(0,3,0,3));
        add(status,BorderLayout.SOUTH);
        wireActions(); startNewTopic(); reload();
    }

    public static void installTheme() { LoopTheme.install(); }

    private JPanel createHeader() {
        JPanel header=LoopTheme.clearPanel(new BorderLayout());
        header.setBorder(new EmptyBorder(0,3,0,3));
        header.add(LoopTheme.label("LOOP AI  /  주제 관리",10,false,MUTED),BorderLayout.WEST);
        connectionValue.setIcon(new Icon() {
            public int getIconWidth() { return 8; }
            public int getIconHeight() { return 8; }
            public void paintIcon(Component c,Graphics g,int x,int y) {
                g.setColor(c.getForeground()); g.fillOval(x+1,y+1,5,5);
            }
        });
        header.add(connectionValue,BorderLayout.EAST);
        return header;
    }

    private JPanel createContent() {
        JPanel content=LoopTheme.clearPanel(new BorderLayout(18,0));
        JPanel list=new LoopTheme.Surface(18,0);
        list.setLayout(new BorderLayout());
        JPanel pageHeading=LoopTheme.clearPanel(new BorderLayout(12,0));
        pageHeading.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0,0,1,0,new Color(235,235,235)),
                new EmptyBorder(23,25,23,25)));
        JPanel headingCopy=LoopTheme.clearPanel(new GridLayout(2,1,0,5));
        headingCopy.add(LoopTheme.label("학습 주제, 루프와 함께",22,true,CHARCOAL));
        headingCopy.add(LoopTheme.label("학습의 출발점이 되는 주제를 등록하고 관리하세요.",12,false,MUTED));
        pageHeading.add(headingCopy,BorderLayout.CENTER);
        JPanel tag=LoopTheme.clearPanel(new GridBagLayout());
        tag.add(new LoopTheme.Badge("학습 관리 공간"));
        pageHeading.add(tag,BorderLayout.EAST);
        list.add(pageHeading,BorderLayout.NORTH);

        JPanel body=LoopTheme.clearPanel(new BorderLayout(0,16));
        body.setBorder(new EmptyBorder(25,25,20,25));
        JPanel welcome=LoopTheme.clearPanel(new GridBagLayout());
        welcome.setBorder(new EmptyBorder(4,0,17,0));
        JPanel copy=LoopTheme.clearPanel(null);
        copy.setLayout(new BoxLayout(copy,BoxLayout.Y_AXIS));
        JLabel eyebrow=LoopTheme.label("B U I L D  Y O U R  L E A R N I N G  L O O P",9,true,MUTED);
        JLabel title=LoopTheme.label("배움의 시작을 준비해요",26,true,CHARCOAL);
        JLabel help=LoopTheme.label("주제를 선택하면 오른쪽에서 내용을 확인하고 수정할 수 있어요.",12,false,MUTED);
        eyebrow.setHorizontalAlignment(SwingConstants.CENTER);
        title.setHorizontalAlignment(SwingConstants.CENTER);
        help.setHorizontalAlignment(SwingConstants.CENTER);
        eyebrow.setAlignmentX(Component.CENTER_ALIGNMENT);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        help.setAlignmentX(Component.CENTER_ALIGNMENT);
        copy.add(eyebrow); copy.add(Box.createVerticalStrut(12));
        copy.add(title); copy.add(Box.createVerticalStrut(12)); copy.add(help); welcome.add(copy);
        body.add(welcome,BorderLayout.NORTH);

        JPanel data=LoopTheme.clearPanel(new BorderLayout(0,15));
        JPanel toolbar=LoopTheme.clearPanel(new BorderLayout(12,13));
        JPanel listTitle=LoopTheme.clearPanel(new FlowLayout(FlowLayout.LEFT,8,0));
        listTitle.add(LoopTheme.label("등록된 주제",14,true,CHARCOAL));
        listTitle.add(totalValue);
        toolbar.add(listTitle,BorderLayout.NORTH);
        JPanel searchRow=LoopTheme.clearPanel(new BorderLayout(10,0));
        search.setName("search");
        search.setToolTipText("ID, 주제명 또는 설명 검색");
        search.getAccessibleContext().setAccessibleName("주제 검색");
        JPanel searchGroup=LoopTheme.clearPanel(new BorderLayout(10,0));
        JLabel searchLabel=LoopTheme.label("검색",12,false,MUTED);
        searchLabel.setLabelFor(search);
        searchGroup.add(searchLabel,BorderLayout.WEST);
        searchGroup.add(search,BorderLayout.CENTER);
        searchRow.add(searchGroup,BorderLayout.CENTER);
        JPanel buttons=LoopTheme.clearPanel(new FlowLayout(FlowLayout.RIGHT,7,0));
        refreshButton.setName("refresh"); newButton.setName("newTopic");
        buttons.add(refreshButton); buttons.add(newButton);
        searchRow.add(buttons,BorderLayout.EAST);
        toolbar.add(searchRow,BorderLayout.CENTER);
        data.add(toolbar,BorderLayout.NORTH);

        table.setName("topicsTable"); table.setRowSorter(sorter);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setRowHeight(50); table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0,0));
        table.setFillsViewportHeight(true); table.setBackground(Color.WHITE);
        table.setSelectionBackground(CHARCOAL); table.setSelectionForeground(Color.WHITE);
        table.getTableHeader().setReorderingAllowed(false);
        table.getTableHeader().setPreferredSize(new Dimension(0,43));
        table.getTableHeader().setDefaultRenderer(new DefaultTableCellRenderer() {
            @Override public Component getTableCellRendererComponent(JTable owner,Object value,
                    boolean selected,boolean focused,int row,int column) {
                super.getTableCellRendererComponent(owner,value,false,false,row,column);
                setBackground(LoopTheme.PALE); setForeground(MUTED);
                setFont(owner.getFont().deriveFont(12f));
                setBorder(new EmptyBorder(10,13,10,13));
                String suffix="";
                if(!sorter.getSortKeys().isEmpty() && sorter.getSortKeys().get(0).getColumn()==column) {
                    suffix=sorter.getSortKeys().get(0).getSortOrder()==SortOrder.ASCENDING ? "  ↑" : "  ↓";
                }
                setText(value.toString()+suffix); return this;
            }
        });
        DefaultTableCellRenderer renderer=new DefaultTableCellRenderer() {
            @Override public Component getTableCellRendererComponent(JTable owner,Object value,
                    boolean selected,boolean focused,int row,int column) {
                super.getTableCellRendererComponent(owner,value,selected,false,row,column);
                setBackground(selected ? CHARCOAL : Color.WHITE);
                setForeground(selected ? Color.WHITE : column==1 ? CHARCOAL : MUTED);
                setFont(owner.getFont().deriveFont(column==1 ? Font.BOLD : Font.PLAIN,13f));
                setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(0,0,1,0,selected ? CHARCOAL : new Color(237,237,237)),
                        new EmptyBorder(10,13,10,13)));
                setToolTipText(null); return this;
            }
        };
        table.setDefaultRenderer(Object.class,renderer);
        table.setDefaultRenderer(Long.class,renderer);
        table.getColumnModel().getColumn(0).setPreferredWidth(65);
        table.getColumnModel().getColumn(0).setMaxWidth(90);
        table.getColumnModel().getColumn(1).setPreferredWidth(210);
        table.getColumnModel().getColumn(2).setPreferredWidth(340);
        JScrollPane scroll=new JScrollPane(table);
        scroll.setColumnHeaderView(table.getTableHeader());
        LoopTheme.styleScrollPane(scroll);
        scroll.getViewport().setBackground(Color.WHITE);
        data.add(scroll,BorderLayout.CENTER);
        JPanel tableFooter=LoopTheme.clearPanel(new BorderLayout(10,0));
        listCount.setFont(listCount.getFont().deriveFont(11f)); listCount.setForeground(MUTED);
        tableFooter.add(listCount,BorderLayout.WEST);
        tableFooter.add(LoopTheme.label("목록을 정렬하려면 열 제목을 클릭하세요.",10,false,MUTED),BorderLayout.EAST);
        data.add(tableFooter,BorderLayout.SOUTH);
        body.add(data,BorderLayout.CENTER);
        list.add(body,BorderLayout.CENTER);
        content.add(list,BorderLayout.CENTER);
        content.add(createEditor(),BorderLayout.EAST);
        return content;
    }

    private JComponent createEditor() {
        JPanel editor=new EditorSurface();
        editor.setLayout(new BorderLayout(0,24));
        JPanel heading=LoopTheme.clearPanel(new BorderLayout(0,17));
        heading.add(LoopTheme.label("T O P I C  D E T A I L S",9,true,MUTED),BorderLayout.NORTH);
        JPanel titleLine=LoopTheme.clearPanel(new BorderLayout(10,0));
        formTitle.setFont(formTitle.getFont().deriveFont(Font.BOLD,22f));
        titleLine.add(formTitle,BorderLayout.WEST); titleLine.add(selectedValue,BorderLayout.EAST);
        heading.add(titleLine,BorderLayout.CENTER);
        formHint.setForeground(MUTED); formHint.setFont(formHint.getFont().deriveFont(11f));
        heading.add(formHint,BorderLayout.SOUTH);
        editor.add(heading,BorderLayout.NORTH);

        JPanel fields=LoopTheme.clearPanel(new GridBagLayout());
        GridBagConstraints g=new GridBagConstraints();
        g.gridx=0; g.weightx=1; g.fill=GridBagConstraints.HORIZONTAL; g.anchor=GridBagConstraints.NORTHWEST;
        idField.setName("topicId"); nameField.setName("topicName"); descriptionField.setName("topicDescription");
        addField(fields,g,0,"주제 ID",idField);
        JLabel hint=LoopTheme.label("비워 두면 ID가 자동으로 생성돼요.",10,false,MUTED);
        g.gridy=2; g.insets=new Insets(7,0,19,0); fields.add(hint,g);
        addField(fields,g,3,"주제명 *",nameField);
        JLabel descLabel=LoopTheme.label("설명",12,true,CHARCOAL);
        descLabel.setLabelFor(descriptionField);
        g.gridy=5; g.insets=new Insets(22,0,9,0); fields.add(descLabel,g);
        descriptionField.setLineWrap(true); descriptionField.setWrapStyleWord(true);
        descriptionField.setOpaque(false); descriptionField.setBorder(new EmptyBorder(0,0,0,0));
        JScrollPane desc=new JScrollPane(descriptionField);
        LoopTheme.styleScrollPane(desc); desc.setBorder(new LoopTheme.FieldBorder());
        desc.setPreferredSize(new Dimension(0,132)); desc.setMinimumSize(new Dimension(0,92));
        g.gridy=6; g.weighty=1; g.fill=GridBagConstraints.BOTH; g.insets=new Insets(0,0,0,0); fields.add(desc,g);
        editor.add(fields,BorderLayout.CENTER);
        JPanel actions=LoopTheme.clearPanel(new GridLayout(2,1,0,9));
        saveButton.setName("saveTopic"); deleteButton.setName("deleteTopic");
        deleteButton.setForeground(ERROR); actions.add(saveButton); actions.add(deleteButton);
        editor.add(actions,BorderLayout.SOUTH);
        JScrollPane editorScroll=new JScrollPane(editor);
        LoopTheme.styleScrollPane(editorScroll);
        editorScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        editorScroll.setPreferredSize(new Dimension(336,0));
        return editorScroll;
    }

    private static void addField(JPanel panel,GridBagConstraints g,int row,String text,JTextField field) {
        JLabel label=LoopTheme.label(text,12,true,CHARCOAL); label.setLabelFor(field);
        g.gridy=row; g.insets=new Insets(0,0,9,0); panel.add(label,g);
        g.gridy=row+1; g.insets=new Insets(0,0,0,0); panel.add(field,g);
    }

    private static final class EditorSurface extends LoopTheme.Surface implements Scrollable {
        EditorSurface() { super(18,24); setPreferredSize(new Dimension(336,626)); }
        public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        public int getScrollableUnitIncrement(Rectangle r,int orientation,int direction) { return 20; }
        public int getScrollableBlockIncrement(Rectangle r,int orientation,int direction) { return Math.max(20,r.height-40); }
        public boolean getScrollableTracksViewportWidth() { return true; }
        public boolean getScrollableTracksViewportHeight() {
            return getParent() instanceof JViewport viewport && viewport.getHeight()>=getPreferredSize().height;
        }
    }

    private void wireActions() {
        refreshButton.addActionListener(event -> reload());
        newButton.addActionListener(event -> startNewTopic());
        saveButton.addActionListener(event -> saveTopic());
        deleteButton.addActionListener(event -> deleteTopic());
        table.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting() && !suppressSelection) {
                int row = table.getSelectedRow();
                if (row >= 0) {
                    populateEditor(model.topicAt(table.convertRowIndexToModel(row)));
                } else {
                    populateEditor(null);
                }
            }
        });
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent event) { filter(); }
            public void removeUpdate(DocumentEvent event) { filter(); }
            public void changedUpdate(DocumentEvent event) { filter(); }
        });
        getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(
                KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0), "refreshTopics");
        getActionMap().put("refreshTopics", new AbstractAction() {
            public void actionPerformed(java.awt.event.ActionEvent event) {
                if (!busy) reload();
            }
        });
    }

    public final void reload() {
        if (busy) return;
        Long preferredId = selected == null ? null : selected.id();
        runTask(repository::findAll, topics -> {
            connected = true;
            connectionValue.setText("연결됨");
            connectionValue.setForeground(SUCCESS);
            applyRows(topics, preferredId);
            showStatus(topics.isEmpty() ? "등록된 주제가 없습니다. 새 주제를 등록해 보세요."
                    : "조회 완료 · " + topics.size() + "개의 주제를 불러왔습니다.", SUCCESS);
        }, "주제 목록을 조회하고 있습니다…", true);
    }

    private void filter() {
        String term = search.getText().strip().toLowerCase(Locale.ROOT);
        sorter.setRowFilter(term.isEmpty() ? null : new RowFilter<>() {
            @Override
            public boolean include(Entry<? extends TopicTableModel, ? extends Integer> entry) {
                for (int column = 0; column < entry.getValueCount(); column++) {
                    if (entry.getStringValue(column).toLowerCase(Locale.ROOT).contains(term)) {
                        return true;
                    }
                }
                return false;
            }
        });
        updateListCount();
    }

    private void startNewTopic() {
        if (busy) return;
        suppressSelection = true;
        table.clearSelection();
        suppressSelection = false;
        populateEditor(null);
        nameField.requestFocusInWindow();
    }

    private void populateEditor(Topic topic) {
        selected = topic;
        idField.setText(topic == null ? "" : Long.toString(topic.id()));
        nameField.setText(topic == null || topic.name() == null ? "" : topic.name());
        descriptionField.setText(topic == null || topic.description() == null ? "" : topic.description());
        descriptionField.setCaretPosition(0);
        selectedValue.setText(topic == null ? "—" : Long.toString(topic.id()));
        formTitle.setText(topic == null ? "새 주제 등록" : "주제 수정");
        formHint.setText(topic == null ? "필수 항목을 입력한 뒤 등록해 주세요." : "변경 내용을 확인한 뒤 저장해 주세요.");
        saveButton.setText(topic == null ? "주제 등록" : "수정 저장");
        updateControls();
    }

    private void saveTopic() {
        if (busy || !connected) return;
        String name = nameField.getText();
        if (name.isBlank()) {
            showError("주제명을 입력해 주세요.");
            nameField.requestFocusInWindow();
            return;
        }
        Topic original = selected;
        Long manualId = null;
        if (original == null && !idField.getText().isBlank()) {
            try {
                manualId = Long.parseLong(idField.getText().strip());
                if (manualId <= 0) throw new NumberFormatException();
            } catch (NumberFormatException invalidId) {
                showError("주제 ID는 양의 정수로 입력하거나, 자동 생성 시 비워 주세요.");
                idField.requestFocusInWindow();
                return;
            }
        }
        Long id = manualId;
        String description = descriptionField.getText();
        runTask(() -> original == null ? repository.create(id, name, description)
                        : repository.update(original, name, description),
                saved -> {
                    List<Topic> topics = new ArrayList<>(model.rows);
                    topics.removeIf(topic -> topic.id() == saved.id());
                    topics.add(saved);
                    topics.sort(java.util.Comparator.comparingLong(Topic::id));
                    suppressSelection = true;
                    search.setText("");
                    suppressSelection = false;
                    applyRows(topics, saved.id());
                    showStatus((original == null ? "등록 완료" : "수정 완료") + " · ID " + saved.id(), SUCCESS);
                }, original == null ? "새 주제를 등록하고 있습니다…" : "변경 내용을 저장하고 있습니다…", false);
    }

    private void deleteTopic() {
        Topic original = selected;
        if (busy || !connected || original == null || !confirmDelete(original)) return;
        runTask(() -> { repository.delete(original); return original; }, deleted -> {
            List<Topic> topics = new ArrayList<>(model.rows);
            topics.removeIf(topic -> topic.id() == deleted.id());
            applyRows(topics, null);
            showStatus("삭제 완료 · ID " + deleted.id(), SUCCESS);
        }, "선택한 주제를 삭제하고 있습니다…", false);
    }

    protected boolean confirmDelete(Topic topic) {
        if (GraphicsEnvironment.isHeadless()) return false;
        return JOptionPane.showConfirmDialog(this,
                "선택한 주제(ID " + topic.id() + ")를 삭제할까요?",
                "주제 삭제 확인", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE)
                == JOptionPane.YES_OPTION;
    }

    private void applyRows(List<Topic> topics, Long preferredId) {
        suppressSelection = true;
        try {
            model.setRows(topics);
            table.clearSelection();
            populateEditor(null);
            if (preferredId != null) {
                for (int row = 0; row < model.getRowCount(); row++) {
                    if (model.topicAt(row).id() == preferredId) {
                        int viewRow = table.convertRowIndexToView(row);
                        if (viewRow >= 0) {
                            table.setRowSelectionInterval(viewRow, viewRow);
                            table.scrollRectToVisible(table.getCellRect(viewRow, 0, true));
                            populateEditor(model.topicAt(row));
                        }
                        break;
                    }
                }
            }
        } finally {
            suppressSelection = false;
        }
        totalValue.setText(Integer.toString(model.getRowCount()));
        updateListCount();
    }

    private <T> void runTask(Callable<T> task, Consumer<T> success, String pending, boolean reading) {
        busy = true;
        showStatus(pending, MUTED);
        updateControls();
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return task.call();
            }

            @Override
            protected void done() {
                try {
                    success.accept(get());
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    showError("작업이 중단됐습니다. 조회 버튼으로 현재 데이터를 확인해 주세요.");
                } catch (ExecutionException failure) {
                    Throwable cause = failure.getCause();
                    boolean stale = cause instanceof SQLException sql && "40001".equals(sql.getSQLState());
                    boolean uncertain = cause instanceof SQLException sql &&
                            ((sql.getSQLState() != null && sql.getSQLState().startsWith("08"))
                                    || sql.getErrorCode() == 1013 || sql.getErrorCode() == 17002
                                    || sql.getErrorCode() == 17820);
                    if (reading || stale || uncertain) {
                        connected = false;
                        connectionValue.setText(stale ? "조회 필요" : "연결 확인");
                        connectionValue.setForeground(ERROR);
                    }
                    showError(safeError(cause));
                } finally {
                    busy = false;
                    updateControls();
                }
            }
        }.execute();
    }

    private void updateControls() {
        refreshButton.setEnabled(!busy);
        newButton.setEnabled(!busy);
        search.setEnabled(!busy);
        table.setEnabled(!busy);
        idField.setEnabled(!busy && selected == null);
        idField.setEditable(selected == null);
        nameField.setEnabled(!busy);
        descriptionField.setEnabled(!busy);
        saveButton.setEnabled(!busy && connected);
        deleteButton.setEnabled(!busy && connected && selected != null);
    }

    private void updateListCount() {
        listCount.setText(table.getRowCount() + " / " + model.getRowCount() + "개 주제");
    }

    protected void showError(String message) {
        showStatus(message, ERROR);
        if (!GraphicsEnvironment.isHeadless()) {
            JOptionPane.showMessageDialog(this, message, "작업 확인", JOptionPane.WARNING_MESSAGE);
        }
    }

    private void showStatus(String message, Color color) {
        status.setText(message);
        status.setForeground(color);
    }

    /** Never display a JDBC exception message: it may contain connection details or SQL values. */
    private static String safeError(Throwable failure) {
        if (failure instanceof SQLException sql) {
            if ("40001".equals(sql.getSQLState())) {
                return "다른 작업에서 이 주제를 변경했습니다. 새로 조회한 뒤 다시 시도해 주세요.";
            }
            if ("HY000".equals(sql.getSQLState()) && sql.getErrorCode() == 0) {
                return "자동 생성된 ID를 확인하지 못했습니다. Oracle ID 설정을 확인하거나 신규 ID를 직접 입력해 주세요.";
            }
            return switch (sql.getErrorCode()) {
                case 1 -> "같은 ID 또는 고유 값이 이미 있습니다. 입력값을 확인해 주세요.";
                case 1400 -> "필수 값이 누락됐습니다. 자동 ID 생성이 없는 테이블은 주제 ID도 입력해 주세요.";
                case 12899, 1438 -> "입력한 값이 DB 열의 허용 길이나 숫자 범위를 초과했습니다.";
                case 2292 -> "다른 데이터가 이 주제를 참조하고 있어 삭제할 수 없습니다.";
                case 942 -> "LOOP_TOPICS 테이블 또는 접근 권한을 확인해 주세요.";
                case 1031 -> "요청한 작업을 수행할 DB 권한이 없습니다.";
                case 1017, 28000, 28001 -> "DB 계정 또는 환경변수 설정을 확인해 주세요.";
                case 54, 30006 -> "다른 작업이 이 주제를 사용 중입니다. 잠시 후 다시 시도해 주세요.";
                case 1013 -> "DB 작업 시간이 초과됐습니다. 조회 버튼으로 현재 결과를 확인해 주세요.";
                default -> "DB 작업을 완료하지 못했습니다. 환경변수와 연결을 확인하고 새로 조회해 주세요."
                        + " (오류 코드: " + sql.getErrorCode() + ")";
            };
        }
        return "작업을 완료하지 못했습니다. 입력값을 확인하고 다시 조회해 주세요.";
    }

    private static final class TopicTableModel extends AbstractTableModel {
        private List<Topic> rows = List.of();
        private static final String[] HEADERS = {"ID", "주제명", "설명"};

        void setRows(List<Topic> topics) { rows = List.copyOf(topics); fireTableDataChanged(); }
        Topic topicAt(int row) { return rows.get(row); }
        public int getRowCount() { return rows.size(); }
        public int getColumnCount() { return HEADERS.length; }
        public String getColumnName(int column) { return HEADERS[column]; }
        public Class<?> getColumnClass(int column) { return column == 0 ? Long.class : String.class; }
        public boolean isCellEditable(int row, int column) { return false; }
        public Object getValueAt(int row, int column) {
            Topic topic = rows.get(row);
            return switch (column) {
                case 0 -> topic.id();
                case 1 -> topic.name();
                default -> topic.description();
            };
        }
    }
}
