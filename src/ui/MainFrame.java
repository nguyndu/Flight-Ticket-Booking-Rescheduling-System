package ui;

import dsa.HistoryDoublyLinkedList;
import services.BookingService;
import services.FileService;
import services.FlightService;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

public class MainFrame extends JFrame {
    private final JTabbedPane tabs = new JTabbedPane();
    private final JLabel statusLabel = new JLabel("Sẵn sàng.");
    private File lastDir = new File("data");

    // Phiên làm việc hiện tại. Nạp CSV sẽ dựng phiên mới (service + panel mới) rồi thay vào các tab.
    private FlightService flightService;
    private BookingService bookingService;
    private HistoryDoublyLinkedList.Registry history;
    private FlightSearchPanel searchPanel;
    private BookingPanel bookingPanel;
    private SeatHistoryPanel seatHistoryPanel;
    private final BenchmarkPanel benchmarkPanel = new BenchmarkPanel();

    public MainFrame() {
        super("Hệ thống Đặt & Đổi vé máy bay (DSA)");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1100, 700);
        setLocationRelativeTo(null);

        // Thanh công cụ: Lưu / Tải CSV
        JButton saveBtn = new JButton("Lưu dữ liệu CSV");
        JButton loadBtn = new JButton("Tải dữ liệu CSV");
        saveBtn.addActionListener(e -> onSave());
        loadBtn.addActionListener(e -> onLoad());
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        bar.add(saveBtn);
        bar.add(loadBtn);
        bar.add(statusLabel);
        add(bar, BorderLayout.NORTH);

        FlightService fs = new FlightService();
        fs.loadDemoFlights();
        startSession(fs, new BookingService(fs::findFlightById));
        tabs.addTab("Tab 4 - Benchmark", benchmarkPanel);

        // Tự làm mới dữ liệu của tab vừa được chọn (các tab khác có thể đã làm thay đổi dữ liệu).
        tabs.addChangeListener(e -> refreshTab(tabs.getSelectedIndex()));
        add(tabs, BorderLayout.CENTER);
    }

    /** Dựng 3 tab dữ liệu trên cặp service cho trước (lần đầu thì thêm tab, các lần sau thì thay tab). */
    private void startSession(FlightService fs, BookingService bs) {
        flightService = fs;
        bookingService = bs;
        history = new HistoryDoublyLinkedList.Registry(bs);   // ghi lịch sử mọi hành động đặt/đổi/hủy
        searchPanel = new FlightSearchPanel(fs);
        bookingPanel = new BookingPanel(bs, fs::getAllFlights);
        seatHistoryPanel = new SeatHistoryPanel(bs, fs::getAllFlights, history);

        String[] titles = {"Tab 1 - Tìm chuyến bay", "Tab 2 - Đặt & Đổi vé", "Tab 3 - Sơ đồ ghế & Lịch sử"};
        JPanel[] panels = {searchPanel, bookingPanel, seatHistoryPanel};
        for (int i = 0; i < 3; i++) {
            if (tabs.getTabCount() > i) tabs.setComponentAt(i, panels[i]);
            else tabs.addTab(titles[i], panels[i]);
        }
    }

    private void refreshTab(int index) {
        switch (index) {
            case 0 -> searchPanel.refreshView();
            case 1 -> bookingPanel.refreshAll();
            case 2 -> seatHistoryPanel.refresh();
            default -> { }
        }
    }

    // ------------------------------------------------------------ Lưu / Tải

    private Path chooseDir(String title) {
        JFileChooser fc = new JFileChooser(lastDir.exists() ? lastDir : new File("."));
        fc.setDialogTitle(title);
        fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (fc.showDialog(this, "Chọn thư mục") != JFileChooser.APPROVE_OPTION) return null;
        lastDir = fc.getSelectedFile();
        return lastDir.toPath();
    }

    private void onSave() {
        Path dir = chooseDir("Chọn thư mục để lưu flights.csv, tickets.csv, waitlist.csv");
        if (dir == null) return;
        try {
            FileService.SaveReport r = FileService.save(dir, flightService, bookingService);
            statusLabel.setText("Đã lưu " + r.flights + " chuyến, " + r.tickets + " vé, " + r.waitlist + " yêu cầu chờ vào " + dir);
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Không lưu được: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void onLoad() {
        Path dir = chooseDir("Chọn thư mục chứa flights.csv, tickets.csv, waitlist.csv");
        if (dir == null) return;
        if (JOptionPane.showConfirmDialog(this, "Dữ liệu hiện tại (chuyến bay, vé, danh sách chờ, lịch sử) sẽ bị thay thế. Tiếp tục?",
                "Tải dữ liệu", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) return;
        // Nạp vào service MỚI; chỉ thay phiên hiện tại khi nạp thành công nên lỗi không làm mất dữ liệu đang có.
        FlightService fs = new FlightService();
        BookingService bs = new BookingService(fs::findFlightById);
        try {
            FileService.LoadReport r = FileService.load(dir, fs, bs);
            if (!r.hasFlights()) {
                JOptionPane.showMessageDialog(this, "flights.csv không có chuyến bay hợp lệ nào. Dữ liệu hiện tại được giữ nguyên.",
                        "Lỗi", JOptionPane.ERROR_MESSAGE);
                return;
            }
            startSession(fs, bs);
            refreshTab(tabs.getSelectedIndex());
            statusLabel.setText("Đã tải " + r + " từ " + dir);
            if (!r.warnings.isEmpty()) showWarnings(r.warnings);
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Không tải được: " + ex.getMessage(), "Lỗi", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void showWarnings(List<String> warnings) {
        StringBuilder sb = new StringBuilder();
        int shown = Math.min(warnings.size(), 15);
        for (int i = 0; i < shown; i++) sb.append("- ").append(warnings.get(i)).append('\n');
        if (warnings.size() > shown) sb.append("... và ").append(warnings.size() - shown).append(" cảnh báo khác.");
        JTextArea area = new JTextArea(sb.toString(), 12, 60);
        area.setEditable(false);
        JOptionPane.showMessageDialog(this, new JScrollPane(area), "Một số dòng bị bỏ qua", JOptionPane.WARNING_MESSAGE);
    }

    public void setTabPanel(int index, JPanel panel) {
        tabs.setComponentAt(index, panel);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new MainFrame().setVisible(true));
    }
}
