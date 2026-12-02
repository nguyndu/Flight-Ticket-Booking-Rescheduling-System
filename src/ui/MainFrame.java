package ui;

import services.BookingService;
import services.FlightService;

import javax.swing.*;
import java.awt.*;

public class MainFrame extends JFrame {
    private final JTabbedPane tabs = new JTabbedPane();

    public MainFrame() {
        super("Hệ thống Đặt & Đổi vé máy bay (DSA)");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1000, 650);
        setLocationRelativeTo(null);

        FlightService flightService = new FlightService();
        flightService.loadDemoFlights();
        BookingService bookingService = new BookingService(flightService::findFlightById);

        tabs.addTab("Tab 1 - Tìm chuyến bay", new JPanel());
        tabs.addTab("Tab 2 - Đặt & Đổi vé", new BookingPanel(bookingService, flightService::getAllFlights));
        tabs.addTab("Tab 3 - Sơ đồ ghế", new JPanel());
        tabs.addTab("Tab 4 - Benchmark", new JPanel());
        add(tabs, BorderLayout.CENTER);
    }

    public void setTabPanel(int index, JPanel panel) {
        tabs.setComponentAt(index, panel);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new MainFrame().setVisible(true));
    }
}