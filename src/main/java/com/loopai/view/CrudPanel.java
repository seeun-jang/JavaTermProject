package com.loopai.view;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.Function;

/** Shared Swing workflow. Database access and editor snapshots stay off/on the EDT respectively. */
public abstract class CrudPanel<R> extends JPanel {
    protected final JPanel fields=LoopTheme.clearPanel(new GridBagLayout());
    protected R selected;
    protected boolean busy;
    private boolean connected, ignoreSelection;
    private final RowModel<R> model;
    private final JTable table;
    private final TableRowSorter<RowModel<R>> sorter;
    private final JTextField search=new LoopTheme.Field();
    private final JButton refresh=new LoopTheme.Button("새로고침",false);
    private final JButton add=new LoopTheme.Button("+ 새로 등록",true);
    private final JButton save=new LoopTheme.Button("등록하기",true);
    private final JButton delete=new LoopTheme.Button("선택 항목 삭제",false);
    private final JLabel status=new JLabel("새로고침으로 데이터를 확인하세요.");
    private final JLabel count=new LoopTheme.Badge("0");
    private final JLabel connection=new LoopTheme.Badge("조회 전");
    private final JLabel formTitle=new JLabel("새로 등록");
    private final String prefix, entity;
    private final JPanel editor;

    protected record Loaded<T>(List<T> rows,Runnable updateLookups) {
        public Loaded(List<T> rows) { this(rows,()->{}); }
    }
    protected CrudPanel(String prefix,String entity,String heading,String description,String[] columns,Class<?>[] types,Function<R,Object[]> values) {
        this.prefix=prefix; this.entity=entity;
        setName(prefix+"Panel"); setOpaque(false); setLayout(new BorderLayout(0,15));
        model=new RowModel<>(columns,types,values); table=new JTable(model); sorter=new TableRowSorter<>(model);
        JPanel breadcrumb=LoopTheme.clearPanel(new BorderLayout());
        breadcrumb.add(LoopTheme.label("LOOP AI  /  "+entity,10,false,LoopTheme.MUTED),BorderLayout.WEST);
        breadcrumb.add(connection,BorderLayout.EAST); add(breadcrumb,BorderLayout.NORTH);
        JPanel content=LoopTheme.clearPanel(new BorderLayout(18,0));
        JPanel list=new LoopTheme.Surface(18,24); list.setLayout(new BorderLayout(0,24));
        JPanel title=LoopTheme.clearPanel(new GridLayout(2,1,0,8));
        title.add(LoopTheme.label(heading,23,true,LoopTheme.INK));
        title.add(LoopTheme.label(description,12,false,LoopTheme.MUTED)); list.add(title,BorderLayout.NORTH);
        JPanel data=LoopTheme.clearPanel(new BorderLayout(0,17));
        JPanel toolbar=LoopTheme.clearPanel(new BorderLayout(10,16));
        JPanel label=LoopTheme.clearPanel(new FlowLayout(FlowLayout.LEFT,8,0));
        label.add(LoopTheme.label(entity+" 목록",14,true,LoopTheme.INK)); label.add(count); toolbar.add(label,BorderLayout.NORTH);
        search.setName(prefix+"Search"); search.getAccessibleContext().setAccessibleName(entity+" 검색");
        search.setToolTipText("현재 조회한 목록 검색");
        JPanel tools=LoopTheme.clearPanel(new BorderLayout(9,0));
        JPanel searchGroup=LoopTheme.clearPanel(new BorderLayout(9,0));
        JLabel searchLabel=LoopTheme.label("검색",12,false,LoopTheme.MUTED); searchLabel.setLabelFor(search);
        searchGroup.add(searchLabel,BorderLayout.WEST); searchGroup.add(search,BorderLayout.CENTER);
        tools.add(searchGroup,BorderLayout.CENTER);
        JPanel buttons=LoopTheme.clearPanel(new FlowLayout(FlowLayout.RIGHT,7,0)); buttons.add(refresh); buttons.add(add);
        tools.add(buttons,BorderLayout.EAST); toolbar.add(tools,BorderLayout.CENTER); data.add(toolbar,BorderLayout.NORTH);
        table.setName(prefix+"Table"); table.setRowSorter(sorter); table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setRowHeight(51); table.setShowGrid(false); table.setIntercellSpacing(new Dimension(0,0));
        table.setFillsViewportHeight(true); table.setBackground(Color.WHITE);
        table.setSelectionBackground(LoopTheme.INK); table.setSelectionForeground(Color.WHITE);
        table.getTableHeader().setReorderingAllowed(false); table.getTableHeader().setPreferredSize(new Dimension(0,43));
        table.getTableHeader().setDefaultRenderer(new DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable t,Object value,boolean s,boolean f,int row,int col) {
                super.getTableCellRendererComponent(t,value,false,false,row,col);
                setBackground(LoopTheme.PALE); setForeground(LoopTheme.MUTED); setBorder(new EmptyBorder(10,12,10,12)); return this;
            }
        });
        DefaultTableCellRenderer cells=new DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable t,Object value,boolean selected,boolean focus,int row,int col) {
                super.getTableCellRendererComponent(t,value,selected,false,row,col);
                setBackground(selected?LoopTheme.INK:Color.WHITE); setForeground(selected?Color.WHITE:LoopTheme.INK);
                setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0,0,1,0,new Color(237,237,237)),new EmptyBorder(10,12,10,12))); return this;
            }
        };
        table.setDefaultRenderer(Object.class,cells); table.setDefaultRenderer(Long.class,cells);
        JScrollPane scroll=new JScrollPane(table); scroll.setColumnHeaderView(table.getTableHeader()); LoopTheme.styleScrollPane(scroll);
        data.add(scroll,BorderLayout.CENTER); list.add(data,BorderLayout.CENTER);
        list.add(LoopTheme.label("행을 선택하면 오른쪽에서 수정할 수 있어요. 열 제목으로 정렬할 수 있습니다.",10,false,LoopTheme.MUTED),BorderLayout.SOUTH);
        content.add(list,BorderLayout.CENTER);
        editor=new EditorSurface(); editor.setLayout(new BorderLayout(0,24));
        JPanel formHeading=LoopTheme.clearPanel(new GridLayout(3,1,0,10));
        formHeading.add(LoopTheme.label("M A N A G E M E N T",9,true,LoopTheme.MUTED));
        formTitle.setFont(formTitle.getFont().deriveFont(Font.BOLD,22f)); formHeading.add(formTitle);
        formHeading.add(LoopTheme.label("필수 항목을 입력하고 저장해 주세요.",11,false,LoopTheme.MUTED));
        editor.add(formHeading,BorderLayout.NORTH); editor.add(fields,BorderLayout.CENTER);
        JPanel actions=LoopTheme.clearPanel(new GridLayout(2,1,0,9)); actions.add(save); actions.add(delete);
        delete.setForeground(new Color(162,60,60)); editor.add(actions,BorderLayout.SOUTH);
        JScrollPane editorScroll=new JScrollPane(editor); LoopTheme.styleScrollPane(editorScroll);
        editorScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        editorScroll.setPreferredSize(new Dimension(350,0)); content.add(editorScroll,BorderLayout.EAST); add(content,BorderLayout.CENTER);
        status.setName(prefix+"Status"); status.setFont(status.getFont().deriveFont(11f)); status.setForeground(LoopTheme.MUTED); add(status,BorderLayout.SOUTH);
        refresh.setName(prefix+"Refresh"); add.setName(prefix+"New"); save.setName(prefix+"Save"); delete.setName(prefix+"Delete");
        refresh.addActionListener(e->reload()); add.addActionListener(e->startNew()); save.addActionListener(e->save()); delete.addActionListener(e->delete());
        table.getSelectionModel().addListSelectionListener(e->{ if(!e.getValueIsAdjusting()&&!ignoreSelection) {
            int row=table.getSelectedRow(); select(row<0?null:model.rows.get(table.convertRowIndexToModel(row)));
        }});
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { filter(); } public void removeUpdate(DocumentEvent e) { filter(); } public void changedUpdate(DocumentEvent e) { filter(); }
        });
    }

    protected abstract Object key(R row);
    protected abstract Loaded<R> fetch() throws Exception;
    protected abstract Callable<R> saveOperation(R original);
    protected abstract void remove(R original) throws Exception;
    protected abstract void showRow(R row);
    protected abstract void enableFields(boolean enabled,R row);
    protected abstract String linkedMessage();
    protected boolean canSave() { return true; }
    protected final void initialize() { select(null); updateControls(); }
    protected final void columnWidths(int... widths) {
        for(int i=0;i<Math.min(widths.length,model.getColumnCount());i++) table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        if(model.getColumnClass(0)==Long.class) table.getColumnModel().getColumn(0).setMaxWidth(70);
    }
    protected final void addField(int row,String label,JComponent component,String name) {
        component.setName(name); JLabel caption=LoopTheme.label(label,12,true,LoopTheme.INK); caption.setLabelFor(component);
        GridBagConstraints g=new GridBagConstraints(); g.gridx=0; g.gridy=row*2; g.weightx=1; g.fill=GridBagConstraints.HORIZONTAL;
        g.insets=new Insets(row==0?0:17,0,8,0); fields.add(caption,g);
        g.gridy++; g.insets=new Insets(0,0,0,0); fields.add(component,g);
    }
    protected final void addHint(int gridRow,String text) {
        addHintLabel(gridRow,text);
    }
    protected final JLabel addHintLabel(int gridRow,String text) {
        GridBagConstraints g=new GridBagConstraints(); g.gridx=0; g.gridy=gridRow; g.weightx=1; g.weighty=1; g.fill=GridBagConstraints.HORIZONTAL; g.anchor=GridBagConstraints.NORTHWEST;
        g.insets=new Insets(15,0,0,0); JLabel hint=LoopTheme.label(text,10,false,LoopTheme.MUTED); fields.add(hint,g); return hint;
    }
    public final void reload() {
        if(busy) return;
        Object preferred=selected==null?null:key(selected);
        run(this::fetch,loaded->{ loaded.updateLookups().run(); connected=true; connection.setText("연결됨"); apply(loaded.rows(),preferred); message("조회 완료 · "+loaded.rows().size()+"개 항목"); },true);
    }
    protected final void startNew() {
        if(busy) return;
        ignoreSelection=true; table.clearSelection(); ignoreSelection=false; select(null);
    }
    private void select(R row) { selected=row; formTitle.setText(entity+(row==null?" 등록":" 수정")); save.setText(row==null?"등록하기":"수정 저장"); showRow(row); updateControls(); }
    private void save() {
        if(busy||!connected) return;
        R original=selected;
        Callable<R> operation;
        try { operation=saveOperation(original); } catch(IllegalArgumentException invalid) { error(invalid.getMessage()); return; }
        run(operation,saved->{
            List<R> rows=new ArrayList<>(model.rows); rows.removeIf(row->Objects.equals(key(row),key(saved))); rows.add(saved);
            ignoreSelection=true; search.setText(""); ignoreSelection=false;
            apply(rows,key(saved)); message(original==null?"등록 완료":"수정 완료");
        },false);
    }
    private void delete() {
        R original=selected; if(busy||!connected||original==null||!confirmDelete()) return;
        run(()->{ remove(original); return original; },deleted->{
            List<R> rows=new ArrayList<>(model.rows); rows.removeIf(row->Objects.equals(key(row),key(deleted))); apply(rows,null); message("삭제 완료");
        },false);
    }
    protected boolean confirmDelete() {
        return !GraphicsEnvironment.isHeadless() && JOptionPane.showConfirmDialog(this,"선택한 "+entity+" 항목을 삭제할까요?","삭제 확인",JOptionPane.YES_NO_OPTION,JOptionPane.WARNING_MESSAGE)==JOptionPane.YES_OPTION;
    }
    private void apply(List<R> rows,Object preferred) {
        ignoreSelection=true;
        try {
            model.rows=List.copyOf(rows); model.fireTableDataChanged(); table.clearSelection(); select(null);
            if(preferred!=null) for(int row=0;row<rows.size();row++) if(Objects.equals(key(rows.get(row)),preferred)) {
                int view=table.convertRowIndexToView(row);
                if(view>=0) { table.setRowSelectionInterval(view,view); table.scrollRectToVisible(table.getCellRect(view,0,true)); select(rows.get(row)); }
                break;
            }
        } finally { ignoreSelection=false; }
        count.setText(Integer.toString(rows.size()));
    }
    private void filter() {
        String query=search.getText().strip().toLowerCase(Locale.ROOT);
        sorter.setRowFilter(query.isEmpty()?null:new RowFilter<>() {
            public boolean include(Entry<? extends RowModel<R>,? extends Integer> entry) {
                for(int col=0;col<entry.getValueCount();col++) if(entry.getStringValue(col).toLowerCase(Locale.ROOT).contains(query)) return true;
                return false;
            }
        });
    }
    private <T> void run(Callable<T> work,Consumer<T> success,boolean reading) {
        busy=true; message("처리 중…"); updateControls();
        new SwingWorker<T,Void>() {
            protected T doInBackground() throws Exception { return work.call(); }
            protected void done() {
                try { success.accept(get()); }
                catch(InterruptedException interrupted) { Thread.currentThread().interrupt(); error("작업이 중단됐습니다. 새로 조회해 주세요."); }
                catch(ExecutionException failure) {
                    Throwable cause=failure.getCause();
                    if(reading || cause instanceof SQLException sql && ("40001".equals(sql.getSQLState()) || sql.getSQLState()!=null&&sql.getSQLState().startsWith("08") || sql.getErrorCode()==1013)) {
                        connected=false; connection.setText("조회 필요");
                    }
                    error(safeError(cause));
                } finally { busy=false; updateControls(); }
            }
        }.execute();
    }
    private String safeError(Throwable cause) {
        if(cause instanceof SQLException sql) {
            if("40001".equals(sql.getSQLState())) return "다른 작업에서 데이터가 바뀌었습니다. 새로 조회한 뒤 다시 시도해 주세요.";
            return switch(sql.getErrorCode()) {
                case 1 -> "같은 아이디 또는 고유 값이 이미 있습니다.";
                case 2292 -> linkedMessage();
                case 2291 -> "선택한 회원 또는 주제가 없습니다. 새로 조회해 주세요.";
                case 2290 -> "허용되지 않은 상태 값입니다. 다시 선택해 주세요.";
                case 12899,1438 -> "입력값이 DB의 허용 길이나 숫자 범위를 초과했습니다.";
                case 1400 -> "필수 입력 항목을 확인해 주세요.";
                case 54,30006 -> "다른 작업이 사용 중입니다. 잠시 후 다시 시도해 주세요.";
                default -> "DB 작업을 완료하지 못했습니다. 새로 조회해 주세요. (오류 코드: "+sql.getErrorCode()+")";
            };
        }
        if(cause instanceof IllegalArgumentException) return cause.getMessage();
        return "작업을 완료하지 못했습니다. 입력값을 확인하고 다시 조회해 주세요.";
    }
    private void updateControls() {
        refresh.setEnabled(!busy); add.setEnabled(!busy); table.setEnabled(!busy); search.setEnabled(!busy);
        save.setEnabled(!busy&&connected&&canSave()); delete.setEnabled(!busy&&connected&&selected!=null); enableFields(!busy,selected);
    }
    private void message(String text) { status.setText(text); status.setForeground(LoopTheme.MUTED); }
    protected void error(String text) {
        status.setText(text); status.setForeground(new Color(162,60,60));
        if(!GraphicsEnvironment.isHeadless()) JOptionPane.showMessageDialog(this,text,"작업 확인",JOptionPane.WARNING_MESSAGE);
    }
    private static final class EditorSurface extends LoopTheme.Surface implements Scrollable {
        EditorSurface() { super(18,24); setPreferredSize(new Dimension(350,640)); }
        public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        public int getScrollableUnitIncrement(Rectangle r,int o,int d) { return 20; }
        public int getScrollableBlockIncrement(Rectangle r,int o,int d) { return Math.max(20,r.height-40); }
        public boolean getScrollableTracksViewportWidth() { return true; }
        public boolean getScrollableTracksViewportHeight() { return getParent() instanceof JViewport v&&v.getHeight()>=getPreferredSize().height; }
    }
    private static final class RowModel<T> extends AbstractTableModel {
        private List<T> rows=List.of(); private final String[] columns; private final Class<?>[] types; private final Function<T,Object[]> values;
        RowModel(String[] columns,Class<?>[] types,Function<T,Object[]> values) { this.columns=columns;this.types=types;this.values=values; }
        public int getRowCount() { return rows.size(); } public int getColumnCount() { return columns.length; }
        public String getColumnName(int col) { return columns[col]; } public Class<?> getColumnClass(int col) { return types[col]; }
        public Object getValueAt(int row,int col) { return values.apply(rows.get(row))[col]; }
        public boolean isCellEditable(int row,int col) { return false; }
    }
}
