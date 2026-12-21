package ui;

import dsa.FlightGraph;
import dsa.FlightSorter;
import models.Flight;
import services.FlightService;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.Comparator;
import java.util.List;


@SuppressWarnings("serial")
public class FlightSearchPanel extends JPanel {
    private final FlightService flightService;

    private final JComboBox<String> originBox = new JComboBox<>(new String[]{"ALL", "SGN", "HAN", "DAD", "CXR", "PQC"});
    private final JComboBox<String> destBox = new JComboBox<>(new String[]{"ALL", "SGN", "HAN", "DAD", "CXR", "PQC"});
    private final JTextField startTimeField = new JTextField("202611250000", 12);
    private final JTextField endTimeField = new JTextField("202611252359", 12);
    private final JComboBox<String> sortBox = new JComboBox<>(new String[]{
            "Departure Time (Earliest)",
            "Price (Lowest First)",
            "Price (Highest First)",
            "Duration (Shortest First)"
    });

    private final JCheckBox connectingCheck = new JCheckBox("Connecting routes (layover >= 60 min)");
    private final JComboBox<String> routeModeBox = new JComboBox<>(new String[]{
            "Cheapest (Dijkstra)",
            "Fastest (Dijkstra)",
            "Fewest Stops (BFS)"
    });

    private final DefaultTableModel tableModel = new DefaultTableModel(
            new String[]{"Flight / Route", "Path", "Departure", "Arrival", "Duration / Layover", "Price (VND)", "Available Seats"}, 0) {
        @Override
        public boolean isCellEditable(int r, int c) {
            return false;
        }
    };
    private final JTable resultTable = new JTable(tableModel);
    private final JLabel statusLabel = new JLabel("Ready.");

    public FlightSearchPanel(FlightService flightService) {
        this.flightService = flightService;
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        add(buildFilterPanel(), BorderLayout.NORTH);

        resultTable.setRowHeight(24);
        JScrollPane scrollPane = new JScrollPane(resultTable);
        scrollPane.setBorder(BorderFactory.createTitledBorder("Search Results"));
        add(scrollPane, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout());
        footer.setBorder(BorderFactory.createEmptyBorder(4, 4, 2, 4));
        footer.add(statusLabel, BorderLayout.WEST);
        add(footer, BorderLayout.SOUTH);

        routeModeBox.setEnabled(false);
        connectingCheck.addActionListener(e -> {
            boolean connecting = connectingCheck.isSelected();
            routeModeBox.setEnabled(connecting);
            startTimeField.setEnabled(!connecting);
            endTimeField.setEnabled(!connecting);
            sortBox.setEnabled(!connecting);
        });

        showAllFlights();
    }

    private JPanel buildFilterPanel() {
        JPanel container = new JPanel(new GridLayout(3, 1, 4, 6));
        container.setBorder(BorderFactory.createTitledBorder("Flight Search & Route Finder (AVL Tree & Graph)"));

        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        row1.add(new JLabel("Origin:"));
        row1.add(originBox);
        row1.add(new JLabel("Destination:"));
        row1.add(destBox);
        row1.add(new JLabel("From (YYYYMMDDHHmm):"));
        row1.add(startTimeField);
        row1.add(new JLabel("To:"));
        row1.add(endTimeField);

        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        row2.add(connectingCheck);
        row2.add(new JLabel("Algorithm:"));
        row2.add(routeModeBox);
        row2.add(new JLabel("Sort by:"));
        row2.add(sortBox);

        JPanel row3 = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        JButton searchBtn = new JButton("Search");
        JButton showAllBtn = new JButton("Show All Flights");
        JButton refreshBtn = new JButton("Refresh Seats");

        searchBtn.addActionListener(e -> onSearch());
        showAllBtn.addActionListener(e -> showAllFlights());
        refreshBtn.addActionListener(e -> refreshView());

        row3.add(searchBtn);
        row3.add(showAllBtn);
        row3.add(refreshBtn);

        container.add(row1);
        container.add(row2);
        container.add(row3);
        return container;
    }

    private void onSearch() {
        String origin = String.valueOf(originBox.getSelectedItem());
        String dest = String.valueOf(destBox.getSelectedItem());

        if (connectingCheck.isSelected()) {
            searchConnectingRoutes(origin, dest);
        } else {
            searchDirectFlights(origin, dest);
        }
    }

    private void searchDirectFlights(String origin, String dest) {
        long startTime, endTime;
        try {
            startTime = Long.parseLong(startTimeField.getText().trim());
            endTime = Long.parseLong(endTimeField.getText().trim());
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this,
                    "Invalid timestamp format! Use YYYYMMDDHHmm (e.g., 202611250800).",
                    "Input Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        long t0 = System.nanoTime();
        List<Flight> flights = flightService.findFlightsByTimeRange(origin, dest, startTime, endTime);
        sortFlights(flights);
        double elapsedMs = (System.nanoTime() - t0) / 1e6;

        renderDirectFlights(flights);
        statusLabel.setText(String.format(
                "AVL Range Search: found %d flight(s) (%s -> %s) in %.3f ms.",
                flights.size(), origin, dest, elapsedMs));
    }

    private void searchConnectingRoutes(String origin, String dest) {
        if ("ALL".equals(origin) || "ALL".equals(dest) || origin.equals(dest)) {
            JOptionPane.showMessageDialog(this,
                    "Please select distinct specific Origin and Destination airports for connecting routes.",
                    "Missing Information", JOptionPane.WARNING_MESSAGE);
            return;
        }

        tableModel.setRowCount(0);
        int mode = routeModeBox.getSelectedIndex();
        long t0 = System.nanoTime();

        if (mode == 0) {
            List<Flight> route = flightService.findCheapestConnectingRoute(origin, dest);
            double elapsedMs = (System.nanoTime() - t0) / 1e6;
            if (!route.isEmpty()) addRouteRow(route);
            statusLabel.setText(String.format(
                    "Dijkstra (Cheapest, layover >= 60 min): %s in %.3f ms.",
                    route.isEmpty() ? "no valid route found" : "found 1 optimal route", elapsedMs));
        } else if (mode == 1) {
            List<Flight> route = flightService.findFastestConnectingRoute(origin, dest);
            double elapsedMs = (System.nanoTime() - t0) / 1e6;
            if (!route.isEmpty()) addRouteRow(route);
            statusLabel.setText(String.format(
                    "Dijkstra (Fastest, layover >= 60 min): %s in %.3f ms.",
                    route.isEmpty() ? "no valid route found" : "found 1 optimal route", elapsedMs));
        } else {
            List<List<Flight>> routes = flightService.findFewestStopsRoutes(origin, dest, 2);
            double elapsedMs = (System.nanoTime() - t0) / 1e6;
            for (List<Flight> route : routes) {
                addRouteRow(route);
            }
            statusLabel.setText(String.format(
                    "BFS (Fewest Stops, layover >= 60 min): found %d route(s) in %.3f ms.",
                    routes.size(), elapsedMs));
        }
    }

    public void showAllFlights() {
        List<Flight> all = flightService.getAllFlights();
        sortFlights(all);
        renderDirectFlights(all);
        statusLabel.setText(String.format(
                "Showing all %d flights in AVL Tree (height = %d).",
                all.size(), flightService.getFlightTree().getHeight()));
    }

    public void refreshView() {
        if (connectingCheck.isSelected()) {
            onSearch();
        } else {
            showAllFlights();
        }
    }

    private void sortFlights(List<Flight> flights) {
        Comparator<Flight> cmp = switch (sortBox.getSelectedIndex()) {
            case 1 -> Comparator.comparingDouble(Flight::getBasePrice)
                    .thenComparingLong(Flight::getDepartureTime);
            case 2 -> Comparator.comparingDouble(Flight::getBasePrice).reversed()
                    .thenComparingLong(Flight::getDepartureTime);
            case 3 -> Comparator.comparingInt(Flight::getDurationMinutes)
                    .thenComparingDouble(Flight::getBasePrice);
            default -> Comparator.comparingLong(Flight::getDepartureTime);
        };

        try {
            FlightSorter.mergeSort(flights, cmp);
        } catch (UnsupportedOperationException fallback) {
            flights.sort(cmp);
        }
    }

    private void renderDirectFlights(List<Flight> flights) {
        tableModel.setRowCount(0);
        for (Flight f : flights) {
            tableModel.addRow(new Object[]{
                    f.getFlightId(),
                    f.getOrigin().getCode() + " -> " + f.getDestination().getCode(),
                    Flight.formatTimestamp(f.getDepartureTime()),
                    Flight.formatTimestamp(f.getArrivalTime()),
                    f.getDurationMinutes() + " min",
                    String.format("%,.0f", f.getBasePrice()),
                    f.getAvailableSeats() + " / " + f.getTotalSeats()
            });
        }
    }

    private void addRouteRow(List<Flight> route) {
        Flight first = route.get(0);
        Flight last = route.get(route.size() - 1);
        long totalMin = FlightGraph.calculateTotalDurationMinutes(route);
        double totalPrice = FlightGraph.calculateTotalPrice(route);
        int stops = route.size() - 1;

        int minSeats = Integer.MAX_VALUE;
        StringBuilder detail = new StringBuilder(totalMin + " min");
        if (stops > 0) {
            detail.append(" (layover: ");
            for (int i = 0; i < stops; i++) {
                if (i > 0) detail.append(", ");
                detail.append(route.get(i).getLayoverMinutesTo(route.get(i + 1))).append("m");
            }
            detail.append(")");
        }
        for (Flight f : route) {
            minSeats = Math.min(minSeats, f.getAvailableSeats());
        }

        String stopLabel = (stops == 0) ? " (Direct)" : (stops == 1 ? " (1 stop)" : " (" + stops + " stops)");
        tableModel.addRow(new Object[]{
                FlightGraph.formatRouteCodes(route),
                FlightGraph.formatRoutePath(route) + stopLabel,
                Flight.formatTimestamp(first.getDepartureTime()),
                Flight.formatTimestamp(last.getArrivalTime()),
                detail.toString(),
                String.format("%,.0f", totalPrice),
                "Min " + minSeats + " seats"
        });
    }
}
