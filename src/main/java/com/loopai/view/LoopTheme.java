package com.loopai.view;

import javax.swing.*;
import javax.swing.border.AbstractBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.plaf.basic.BasicScrollBarUI;
import java.awt.*;
import java.awt.geom.Path2D;
import java.util.ArrayList;

/** Native Swing styling based on the existing LOOP AI website. */
public final class LoopTheme {
    public static final Color BACKGROUND = new Color(244, 244, 244);
    public static final Color INK = new Color(23, 23, 23);
    public static final Color MUTED = new Color(126, 126, 126);
    public static final Color LINE = new Color(222, 222, 222);
    public static final Color PALE = new Color(247, 247, 247);
    private LoopTheme() { }

    public static void install() {
        try { UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName()); }
        catch (Exception ignored) { }
        Font font = new Font("Malgun Gothic", Font.PLAIN, 13);
        for (Object key : new ArrayList<>(UIManager.getDefaults().keySet())) {
            if (UIManager.get(key) instanceof Font) UIManager.put(key, font);
        }
        UIManager.put("Panel.background", BACKGROUND);
        UIManager.put("Label.foreground", INK);
        UIManager.put("TextField.selectionBackground", new Color(225, 225, 225));
        UIManager.put("TextArea.selectionBackground", new Color(225, 225, 225));
        UIManager.put("TextField.inactiveForeground", MUTED);
        UIManager.put("TabbedPane.contentBorderInsets", new Insets(0, 0, 0, 0));
        UIManager.put("TabbedPane.tabAreaInsets", new Insets(0, 0, 0, 0));
        UIManager.put("TabbedPane.selectedTabPadInsets", new Insets(0, 0, 0, 0));
    }

    public static JLabel label(String text, int size, boolean bold, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(new Font("Malgun Gothic", bold ? Font.BOLD : Font.PLAIN, size));
        label.setForeground(color);
        return label;
    }
    public static JPanel clearPanel(LayoutManager layout) {
        JPanel panel = new JPanel(layout); panel.setOpaque(false); return panel;
    }
    public static class Surface extends JPanel {
        private final int radius;
        public Surface(int radius, int padding) {
            this.radius = radius;
            setOpaque(false); setBackground(Color.WHITE);
            setBorder(new EmptyBorder(padding, padding, padding, padding));
        }
        @Override protected void paintComponent(Graphics original) {
            Graphics2D g = smooth(original);
            g.setColor(getBackground());
            g.fillRoundRect(0, 0, getWidth()-1, getHeight()-1, radius*2, radius*2);
            g.setColor(LINE);
            g.drawRoundRect(0, 0, getWidth()-1, getHeight()-1, radius*2, radius*2);
            g.dispose(); super.paintComponent(original);
        }
    }
    public static class Button extends JButton {
        private final boolean primary;
        public Button(String text, boolean primary) {
            super(text); this.primary = primary;
            setUI(new BasicButtonUI()); setOpaque(false); setContentAreaFilled(false);
            setBorderPainted(false); setFocusPainted(false); setRolloverEnabled(true);
            setBorder(new EmptyBorder(12,17,12,17));
            setFont(new Font("Malgun Gothic",Font.BOLD,12));
            setForeground(primary ? Color.WHITE : INK);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }
        @Override public void setSelected(boolean selected) {
            super.setSelected(selected); setForeground(primary || selected ? Color.WHITE : INK);
        }
        @Override protected void paintComponent(Graphics original) {
            Graphics2D g = smooth(original);
            boolean dark = primary || isSelected();
            Color fill = dark ? INK : Color.WHITE;
            if (!isEnabled()) fill = dark ? new Color(211,211,211) : PALE;
            else if (getModel().isPressed()) fill = dark ? new Color(65,65,65) : new Color(233,233,233);
            else if (getModel().isRollover()) fill = dark ? new Color(46,46,46) : PALE;
            g.setColor(fill); g.fillRoundRect(0,0,getWidth()-1,getHeight()-1,20,20);
            g.setColor(dark ? fill : LINE); g.drawRoundRect(0,0,getWidth()-1,getHeight()-1,20,20);
            if (hasFocus() && isEnabled()) {
                g.setColor(new Color(155,155,155));
                g.drawRoundRect(2,2,getWidth()-5,getHeight()-5,17,17);
            }
            g.dispose(); super.paintComponent(original);
        }
    }
    public static class Field extends JTextField {
        public Field() {
            setOpaque(false); setBackground(Color.WHITE); setForeground(INK);
            setDisabledTextColor(MUTED); setBorder(new FieldBorder());
            addFocusListener(new java.awt.event.FocusAdapter() {
                public void focusGained(java.awt.event.FocusEvent e) { repaint(); }
                public void focusLost(java.awt.event.FocusEvent e) { repaint(); }
            });
        }
        @Override protected void paintComponent(Graphics original) {
            Graphics2D g = smooth(original);
            g.setColor(isEnabled() ? Color.WHITE : PALE);
            g.fillRoundRect(0,0,getWidth()-1,getHeight()-1,20,20);
            g.dispose(); super.paintComponent(original);
        }
    }
    public static final class FieldBorder extends AbstractBorder {
        @Override public Insets getBorderInsets(Component c) { return new Insets(12,14,12,14); }
        @Override public Insets getBorderInsets(Component c, Insets insets) { insets.set(12,14,12,14); return insets; }
        @Override public void paintBorder(Component c, Graphics original,int x,int y,int width,int height) {
            Graphics2D g = smooth(original); g.setColor(c.hasFocus() ? INK : new Color(210,210,210));
            g.drawRoundRect(x,y,width-1,height-1,20,20); g.dispose();
        }
    }
    public static class Badge extends JLabel {
        public Badge(String text) {
            super(text); setOpaque(false); setBorder(new EmptyBorder(6,10,6,10));
            setFont(new Font("Malgun Gothic",Font.PLAIN,11)); setForeground(MUTED);
        }
        @Override protected void paintComponent(Graphics original) {
            Graphics2D g = smooth(original); g.setColor(PALE);
            g.fillRoundRect(0,0,getWidth()-1,getHeight()-1,24,24);
            g.setColor(LINE); g.drawRoundRect(0,0,getWidth()-1,getHeight()-1,24,24);
            g.dispose(); super.paintComponent(original);
        }
    }
    /** Vector approximation of the reference logo; no remote asset loading at runtime. */
    public static final class Logo implements Icon {
        private final int size;
        public Logo(int size) { this.size = size; }
        public int getIconWidth() { return size; }
        public int getIconHeight() { return size; }
        public void paintIcon(Component c,Graphics original,int x,int y) {
            Graphics2D g = smooth(original); g.translate(x,y); g.scale(size/56.0,size/56.0);
            g.setColor(INK); g.fillRoundRect(0,0,56,56,28,28);
            Path2D.Double path = new Path2D.Double();
            path.moveTo(28,28); path.curveTo(20,18,16,15,11,20);
            path.curveTo(2,29,12,43,22,34); path.curveTo(27,30,29,26,34,22);
            path.curveTo(44,13,54,27,45,36); path.curveTo(40,41,36,38,28,28);
            g.setColor(Color.WHITE); g.setStroke(new BasicStroke(3.1f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
            g.draw(path); g.dispose();
        }
    }
    public static void styleScrollPane(JScrollPane pane) {
        pane.setOpaque(false); pane.getViewport().setOpaque(false);
        pane.setBorder(BorderFactory.createEmptyBorder());
        pane.getVerticalScrollBar().setPreferredSize(new Dimension(7,0));
        pane.getVerticalScrollBar().setUnitIncrement(20);
        pane.getVerticalScrollBar().setUI(new BasicScrollBarUI() {
            @Override protected JButton createDecreaseButton(int orientation) { return emptyButton(); }
            @Override protected JButton createIncreaseButton(int orientation) { return emptyButton(); }
            @Override protected void paintTrack(Graphics g,JComponent c,Rectangle bounds) { }
            @Override protected void paintThumb(Graphics original,JComponent c,Rectangle bounds) {
                Graphics2D g = smooth(original); g.setColor(new Color(205,205,205));
                g.fillRoundRect(bounds.x+1,bounds.y+2,Math.max(3,bounds.width-2),Math.max(3,bounds.height-4),6,6);
                g.dispose();
            }
            private JButton emptyButton() {
                JButton button = new JButton(); button.setPreferredSize(new Dimension(0,0));
                button.setMinimumSize(new Dimension(0,0)); button.setMaximumSize(new Dimension(0,0)); return button;
            }
        });
    }
    private static Graphics2D smooth(Graphics original) {
        Graphics2D g = (Graphics2D)original.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        return g;
    }
}
