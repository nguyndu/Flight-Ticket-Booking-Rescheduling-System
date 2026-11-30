package ui;

import javax.swing.*;
import java.awt.*;

/** Cửa sổ chính: JTabbedPane gồm 4 Tab trống. */
public class MainFrame extends JFrame {
    private final JTabbedPane tabs = new JTabbedPane();

    public MainFrame() {
        super("Hệ thống quản lý chuyến bay");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1000, 650);
        setLocationRelativeTo(null);

        tabs.addTab("Tab 1", new JPanel());
        tabs.addTab("Tab 2", new JPanel());
        tabs.addTab("Tab 3", new JPanel());
        tabs.addTab("Tab 4", new JPanel());
        add(tabs, BorderLayout.CENTER);
    }

    /** Cho phép các thành viên thay panel của tab sau này. */
    public void setTabPanel(int index, JPanel panel) { tabs.setComponentAt(index, panel); }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new MainFrame().setVisible(true));
    }
}