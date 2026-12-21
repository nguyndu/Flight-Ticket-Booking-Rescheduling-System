package ui;

import models.*;
import services.BookingService;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;
import java.util.function.Supplier;

/** Tab 2: Book, Reschedule, Cancel, Undo, and view the waitlist per flight. */
@SuppressWarnings({"serial"})
public class BookingPanel extends JPanel {
    // The panel only calls BookingService; all business rules live there (the GUI is a thin layer).
    private final BookingService booking;
    private final Supplier<List<Flight>> flightSource;

    // ---- Booking form inputs ----
    private final JTextField nameField = new JTextField(12), phoneField = new JTextField(12), seatField = new JTextField(5);
    private final JComboBox<FlightItem> bookFlight = new JComboBox<>();
    private final JComboBox<String> classBox = new JComboBox<>(new String[]{"1 - Business", "2 - Premium Economy", "3 - Economy"});

    // ---- Reschedule / cancel inputs ----
    private final JTextField ticketIdField = new JTextField(8), newSeatField = new JTextField(5);
    private final JComboBox<FlightItem> newFlight = new JComboBox<>();

    private final JComboBox<FlightItem> waitFlight = new JComboBox<>();
    // Read-only table models (isCellEditable returns false); they are refilled in refreshAll().
    private final DefaultTableModel ticketModel = new DefaultTableModel(
            new String[]{"Ticket", "Passenger", "Flight", "Seat", "Class"}, 0) { public boolean isCellEditable(int r, int c) { return false; } };
    private final DefaultTableModel waitModel = new DefaultTableModel(
            new String[]{"#", "Request", "Passenger", "Class", "Score"}, 0) { public boolean isCellEditable(int r, int c) { return false; } };
    private final JTable ticketTable = new JTable(ticketModel);
    private final JTextArea log = new JTextArea(6, 40);

    // Wraps a Flight so the combo boxes show readable text but still hold the real object.
    private static class FlightItem {
        final Flight f;
        FlightItem(Flight f) { this.f = f; }
        @Override public String toString() { return f.getFlightId() + "  " + f.getOrigin() + " -> " + f.getDestination(); }
    }

    /** @param flightSource e.g. flightService::getAllFlights (keeps this panel independent of TV1's class) */
    public BookingPanel(BookingService booking, Supplier<List<Flight>> flightSource) {
        this.booking = booking;
        this.flightSource = flightSource;
        // Layout: forms on top, tables in the middle, log at the bottom.
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        // Top area: the booking form and the reschedule/cancel form, side by side.
        JPanel top = new JPanel(new GridLayout(1, 2, 8, 0));
        top.add(buildBookForm());
        top.add(buildRescheduleForm());
        add(top, BorderLayout.NORTH);

        // Left: the ticket table. Right: the waitlist table with a flight selector above it.
        JScrollPane left = new JScrollPane(ticketTable);
        left.setBorder(BorderFactory.createTitledBorder("Tickets"));
        JPanel right = new JPanel(new BorderLayout());
        right.setBorder(BorderFactory.createTitledBorder("Waitlist (in priority order)"));
        right.add(waitFlight, BorderLayout.NORTH);
        right.add(new JScrollPane(new JTable(waitModel)), BorderLayout.CENTER);
        // The split pane lets the user drag the divider between the two tables.
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, right);
        split.setResizeWeight(0.55);
        add(split, BorderLayout.CENTER);

        // The log is output only.
        log.setEditable(false);
        JScrollPane logPane = new JScrollPane(log);
        logPane.setBorder(BorderFactory.createTitledBorder("Log"));
        add(logPane, BorderLayout.SOUTH);

        // Clicking a ticket row copies its id into the reschedule form.
        ticketTable.getSelectionModel().addListSelectionListener(e -> {
            int r = ticketTable.getSelectedRow();
            if (!e.getValueIsAdjusting() && r >= 0) ticketIdField.setText(String.valueOf(ticketModel.getValueAt(r, 0)));
        });
        // Choosing another flight in the waitlist combo reloads that flight's waitlist.
        waitFlight.addActionListener(e -> refreshWaitlist());

        // Fill the combo boxes and both tables once, at start-up.
        reloadFlights();
        refreshAll();
    }

    private JPanel buildBookForm() {
        // A form = a 2-column grid (label | field); rows are added in order.
        JPanel p = new JPanel(new GridLayout(0, 2, 4, 4));
        p.setBorder(BorderFactory.createTitledBorder("Book a ticket"));
        p.add(new JLabel("Full name:")); p.add(nameField);
        p.add(new JLabel("Phone:")); p.add(phoneField);
        p.add(new JLabel("Flight:")); p.add(bookFlight);
        p.add(new JLabel("Seat class:")); p.add(classBox);
        p.add(new JLabel("Seat (optional):")); p.add(seatField);
        // Each button only calls a handler method; the business logic lives in BookingService.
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
        // Reschedule needs a ticket id and a new flight; Cancel needs only the ticket id.
        JButton resched = new JButton("Reschedule");
        resched.addActionListener(e -> onReschedule());
        JButton cancel = new JButton("Cancel ticket");
        cancel.addActionListener(e -> onCancel());
        p.add(resched); p.add(cancel);
        return p;
    }

    // ------------------------------------------------------------ actions

    // Reads the form, finds or creates the passenger by phone, then asks the service to book.
    private void onBook() {
        FlightItem fi = (FlightItem) bookFlight.getSelectedItem();
        if (fi == null || nameField.getText().isBlank()) { show("Please enter a name and choose a flight."); return; }
        // The same phone number gives back the same Passenger object (and id).
        Passenger p = booking.registerPassenger(nameField.getText(), phoneField.getText());
        // classBox index 0..2 -> class 1..3. An empty seat field means 'choose the seat automatically'.
        show(booking.bookTicket(p, fi.f.getFlightId(), classBox.getSelectedIndex() + 1, seatField.getText()));
    }

    // Needs a ticket id and a new flight (seat optional); the service handles seats and waitlist promotion.
    private void onReschedule() {
        FlightItem fi = (FlightItem) newFlight.getSelectedItem();
        if (fi == null) return;
        show(booking.rescheduleTicket(ticketIdField.getText(), fi.f.getFlightId(), newSeatField.getText()));
    }

    // Cancel uses the ticket id field (fill it by clicking a ticket in the table).
    private void onCancel() { show(booking.cancelTicket(ticketIdField.getText())); }
    // Undo works on the last action, whichever form it came from (there is one shared stack).
    private void onUndo() { show(booking.undoLastAction()); }

    // Prefix the message with [OK] or [ERROR], append it to the log, then refresh the tables.
    private void show(BookingService.Result r) { show((r.success ? "[OK] " : "[ERROR] ") + r.message); }

    private void show(String msg) {
        // Add the line to the log and keep the view scrolled to the newest message.
        log.append(msg + "\n");
        log.setCaretPosition(log.getDocument().getLength());
        refreshAll();
    }

    // ------------------------------------------------------------ refresh

    /** Call again when the flight list changes (e.g. TV1 loads new data). */
    public void reloadFlights() {
        // Fill all three combo boxes from the same flight list.
        for (JComboBox<FlightItem> box : List.of(bookFlight, newFlight, waitFlight)) {
            box.removeAllItems();
            for (Flight f : flightSource.get()) box.addItem(new FlightItem(f));
        }
    }

    // Rebuild both tables from the service's current data (the GUI keeps no copy of its own).
    public void refreshAll() {
        // Clear the old rows first.
        ticketModel.setRowCount(0);
        for (Ticket t : booking.getAllTickets())
            ticketModel.addRow(new Object[]{t.getTicketId(), t.getPassenger().getName(), t.getFlightId(), t.getSeatCode(), t.getClassName()});
        refreshWaitlist();
    }

    // Shows the waitlist of the flight currently selected in the combo box.
    private void refreshWaitlist() {
        waitModel.setRowCount(0);
        FlightItem fi = (FlightItem) waitFlight.getSelectedItem();
        if (fi == null) return;
        // getWaitlist already returns requests in priority order, so rank = position in the list.
        int rank = 1;
        for (WaitlistRequest w : booking.getWaitlist(fi.f.getFlightId()))
            waitModel.addRow(new Object[]{rank++, w.getRequestId(), w.getPassenger().getName(), w.getSeatClass(), w.getScore()});
    }
}
