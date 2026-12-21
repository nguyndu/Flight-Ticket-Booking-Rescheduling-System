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
    private final JLabel statusLabel = new JLabel("Ready.");
    private File lastDir = new File("data");

    // Active session. Loading CSV builds fresh services/panels and swaps them into the tabs.
    private FlightService flightService;
    private BookingService bookingService;
    private HistoryDoublyLinkedList.Registry history;
    private FlightSearchPanel searchPanel;
    private BookingPanel bookingPanel;
    private SeatHistoryPanel seatHistoryPanel;
    private final BenchmarkPanel benchmarkPanel = new BenchmarkPanel();

    public MainFrame() {
        super("Flight Ticket Booking & Rescheduling System (DSA)");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1100, 700);
        setLocationRelativeTo(null);

        // Top toolbar: Save / Load CSV
        JButton saveBtn = new JButton("Save CSV");
        JButton loadBtn = new JButton("Load CSV");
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

        // Refresh the newly selected tab so cross-tab changes stay synchronized.
        tabs.addChangeListener(e -> refreshTab(tabs.getSelectedIndex()));
        add(tabs, BorderLayout.CENTER);
    }

    /** Builds the 3 data-bound tabs on the given service pair (adding on startup, swapping on CSV load). */
    private void startSession(FlightService fs, BookingService bs) {
        flightService = fs;
        bookingService = bs;
        history = new HistoryDoublyLinkedList.Registry(bs);   // records booking/rescheduling/cancellation history
        searchPanel = new FlightSearchPanel(fs);
        bookingPanel = new BookingPanel(bs, fs::getAllFlights);
        seatHistoryPanel = new SeatHistoryPanel(bs, fs::getAllFlights, history);

        String[] titles = {"Tab 1 - Flight Search", "Tab 2 - Booking & Rescheduling", "Tab 3 - Seat Map & History"};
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

    // ------------------------------------------------------------ Save / Load CSV

    private Path chooseDir(String title) {
        JFileChooser fc = new JFileChooser(lastDir.exists() ? lastDir : new File("."));
        fc.setDialogTitle(title);
        fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (fc.showDialog(this, "Select Folder") != JFileChooser.APPROVE_OPTION) return null;
        lastDir = fc.getSelectedFile();
        return lastDir.toPath();
    }

    private void onSave() {
        Path dir = chooseDir("Choose a folder to save flights.csv, tickets.csv, waitlist.csv");
        if (dir == null) return;
        try {
            FileService.SaveReport r = FileService.save(dir, flightService, bookingService);
            statusLabel.setText("Saved " + r.flights + " flight(s), " + r.tickets + " ticket(s), " + r.waitlist + " waitlist request(s) to " + dir);
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Save failed: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void onLoad() {
        Path dir = chooseDir("Choose a folder containing flights.csv, tickets.csv, waitlist.csv");
        if (dir == null) return;
        if (JOptionPane.showConfirmDialog(this, "Current data (flights, tickets, waitlist, history) will be replaced. Continue?",
                "Load CSV Data", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) return;
        // Load into NEW services so an error never corrupts the active session.
        FlightService fs = new FlightService();
        BookingService bs = new BookingService(fs::findFlightById);
        try {
            FileService.LoadReport r = FileService.load(dir, fs, bs);
            if (!r.hasFlights()) {
                JOptionPane.showMessageDialog(this, "flights.csv contains no valid flights. Current data was kept.",
                        "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            startSession(fs, bs);
            refreshTab(tabs.getSelectedIndex());
            statusLabel.setText("Loaded " + r + " from " + dir);
            if (!r.warnings.isEmpty()) showWarnings(r.warnings);
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Load failed: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void showWarnings(List<String> warnings) {
        StringBuilder sb = new StringBuilder();
        int shown = Math.min(warnings.size(), 15);
        for (int i = 0; i < shown; i++) sb.append("- ").append(warnings.get(i)).append('\n');
        if (warnings.size() > shown) sb.append("... and ").append(warnings.size() - shown).append(" more warning(s).");
        JTextArea area = new JTextArea(sb.toString(), 12, 60);
        area.setEditable(false);
        JOptionPane.showMessageDialog(this, new JScrollPane(area), "Some rows were skipped", JOptionPane.WARNING_MESSAGE);
    }

    public void setTabPanel(int index, JPanel panel) {
        tabs.setComponentAt(index, panel);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new MainFrame().setVisible(true));
    }
}