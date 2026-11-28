package ui;

import models.*;
import services.BookingService;
import services.FlightService;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;

/** Tab 2: Book, Reschedule, Cancel, Undo, and view the waitlist per flight. */
@SuppressWarnings({"serial"})
public class BookingPanel extends JPanel {
    private final BookingService booking;
    private final FlightService flightService;

    private final JTextField nameField = new JTextField(12), phoneField = new JTextField(12), seatField = new JTextField(5);
    private final JComboBox<FlightItem> bookFlight = new JComboBox<>();
    private final JComboBox<String> classBox = new JComboBox<>(new String[]{"1 - Business", "2 - Premium Economy", "3 - Economy"});

    private final JTextField ticketIdField = new JTextField(8), newSeatField = new JTextField(5);
    private final JComboBox<FlightItem> newFlight = new JComboBox<>();

    private final JComboBox<FlightItem> waitFlight = new JComboBox<>();
    private final DefaultTableModel ticketModel = new DefaultTableModel(
            new String[]{"Ticket", "Passenger", "Flight", "Seat", "Class"}, 0) { public boolean isCellEditable(int r, int c) { return false; } };
    private final DefaultTableModel waitModel = new DefaultTableModel(
            new String[]{"#", "Request", "Passenger", "Class", "Score"}, 0) { public boolean isCellEditable(int r, int c) { return false; } };
    private final JTable ticketTable = new JTable(ticketModel);
    private final JTextArea log = new JTextArea(6, 40);

    private static class FlightItem {
        final Flight f;
        FlightItem(Flight f) { this.f = f; }
        @Override public String toString() { return f.getFlightId() + "  " + f.getOrigin() + " -> " + f.getDestination(); }
    }

    public BookingPanel(BookingService booking, FlightService flightService) {
        this.booking = booking;
        this.flightService = flightService;
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JPanel top = new JPanel(new GridLayout(1, 2, 8, 0));
        top.add(buildBookForm());
        top.add(buildRescheduleForm());
        add(top, BorderLayout.NORTH);

        JScrollPane left = new JScrollPane(ticketTable);
        left.setBorder(BorderFactory.createTitledBorder("Tickets"));
        JPanel right = new JPanel(new BorderLayout());
        right.setBorder(BorderFactory.createTitledBorder("Waitlist (in priority order)"));
        right.add(waitFlight, BorderLayout.NORTH);
        right.add(new JScrollPane(new JTable(waitModel)), BorderLayout.CENTER);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, right);
        split.setResizeWeight(0.55);
        add(split, BorderLayout.CENTER);

        log.setEditable(false);
        JScrollPane logPane = new JScrollPane(log);
        logPane.setBorder(BorderFactory.createTitledBorder("Log"));
        add(logPane, BorderLayout.SOUTH);

        ticketTable.getSelectionModel().addListSelectionListener(e -> {
            int r = ticketTable.getSelectedRow();
            if (!e.getValueIsAdjusting() && r >= 0) ticketIdField.setText(String.valueOf(ticketModel.getValueAt(r, 0)));
        });
        waitFlight.addActionListener(e -> refreshWaitlist());

        reloadFlights();
        refreshAll();
    }

    private JPanel buildBookForm() {
        JPanel p = new JPanel(new GridLayout(0, 2, 4, 4));
        p.setBorder(BorderFactory.createTitledBorder("Book a ticket"));
        p.add(new JLabel("Full name:")); p.add(nameField);
        p.add(new JLabel("Phone:")); p.add(phoneField);
        p.add(new JLabel("Flight:")); p.add(bookFlight);
        p.add(new JLabel("Seat class:")); p.add(classBox);
        p.add(new JLabel("Seat (optional):")); p.add(seatField);
        JButton book = new JButton("Book");
        book.addActionListener(e -> onBook());
        JButton undo = new JButton("Undo");
        undo.addActionListener(e -> onUndo());
        p.add(book); p.add(undo);
        return p;
    }

    private JPanel buildRescheduleForm() {
        JPanel p = new JPanel(new GridLayout(0, 2, 4, 4));
        p.setBorder(BorderFactory.createTitledBorder("Reschedule / Cancel"));
        p.add(new JLabel("Ticket ID:")); p.add(ticketIdField);
        p.add(new JLabel("New flight:")); p.add(newFlight);
        p.add(new JLabel("New seat (optional):")); p.add(newSeatField);
        JButton resched = new JButton("Reschedule");
        resched.addActionListener(e -> onReschedule());
        JButton cancel = new JButton("Cancel ticket");
        cancel.addActionListener(e -> onCancel());
        p.add(resched); p.add(cancel);
        return p;
    }

    // ------------------------------------------------------------ actions

    private void onBook() {
        FlightItem fi = (FlightItem) bookFlight.getSelectedItem();
        if (fi == null || nameField.getText().isBlank()) { show("Please enter a name and choose a flight."); return; }
        Passenger p = booking.registerPassenger(nameField.getText(), phoneField.getText());
        show(booking.bookTicket(p, fi.f.getFlightId(), classBox.getSelectedIndex() + 1, seatField.getText()));
    }

    private void onReschedule() {
        FlightItem fi = (FlightItem) newFlight.getSelectedItem();
        if (fi == null) return;
        show(booking.rescheduleTicket(ticketIdField.getText(), fi.f.getFlightId(), newSeatField.getText()));
    }

    private void onCancel() { show(booking.cancelTicket(ticketIdField.getText())); }
    private void onUndo() { show(booking.undoLastAction()); }

    private void show(BookingService.Result r) { show((r.success ? "[OK] " : "[ERROR] ") + r.message); }

    private void show(String msg) {
        log.append(msg + "\n");
        log.setCaretPosition(log.getDocument().getLength());
        refreshAll();
    }

    // ------------------------------------------------------------ refresh

    /** Call again when the flight list changes (e.g. TV1 loads new data). */
    public void reloadFlights() {
        for (JComboBox<FlightItem> box : List.of(bookFlight, newFlight, waitFlight)) {
            box.removeAllItems();
            for (Flight f : flightService.getAllFlights()) box.addItem(new FlightItem(f));
        }
    }

    public void refreshAll() {
        ticketModel.setRowCount(0);
        for (Ticket t : booking.getAllTickets())
            ticketModel.addRow(new Object[]{t.getTicketId(), t.getPassenger().getName(), t.getFlightId(), t.getSeatCode(), t.getClassName()});
        refreshWaitlist();
    }

    private void refreshWaitlist() {
        waitModel.setRowCount(0);
        FlightItem fi = (FlightItem) waitFlight.getSelectedItem();
        if (fi == null) return;
        int rank = 1;
        for (WaitlistRequest w : booking.getWaitlist(fi.f.getFlightId()))
            waitModel.addRow(new Object[]{rank++, w.getRequestId(), w.getPassenger().getName(), w.getSeatClass(), w.getScore()});
    }
}
