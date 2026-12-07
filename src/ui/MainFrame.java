package ui;

import services.BookingService;
import services.FlightService;

import javax.swing.*;
import java.awt.*;

public class MainFrame extends JFrame {
    private final JTabbedPane tabs = new JTabbedPane();

    public MainFrame() {
        super("Flight Ticket Booking & Rescheduling System (DSA)");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1050, 680);
        setLocationRelativeTo(null);

        FlightService flightService = new FlightService();
        flightService.loadDemoFlights();
        BookingService bookingService = new BookingService(flightService::findFlightById);

        FlightSearchPanel searchPanel = new FlightSearchPanel(flightService);
        BookingPanel bookingPanel = new BookingPanel(bookingService, flightService::getAllFlights);

        tabs.addTab("Tab 1 - Flight Search", searchPanel);
        tabs.addTab("Tab 2 - Booking & Rescheduling", bookingPanel);
        tabs.addTab("Tab 3 - Seat Map & History", new JPanel());
        tabs.addTab("Tab 4 - Benchmark", new JPanel());
        tabs.addChangeListener(e -> {
            if (tabs.getSelectedIndex() == 0) {
                searchPanel.refreshView();
            } else if (tabs.getSelectedIndex() == 1) {
                bookingPanel.refreshAll();
            }
        });

        add(tabs, BorderLayout.CENTER);
    }

    public void setTabPanel(int index, JPanel panel) {
        tabs.setComponentAt(index, panel);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new MainFrame().setVisible(true));
    }
}