package ui;

import dsa.CustomHashMap;
import dsa.HistoryDoublyLinkedList;
import dsa.HistoryDoublyLinkedList.Node;
import dsa.SeatMap;
import models.Flight;
import models.Seat;
import models.Ticket;
import services.BookingService;

import javax.swing.*;
import javax.swing.border.LineBorder;
import java.awt.*;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.function.Supplier;

/**
 * Tab 3: Flight seat map (Green = Available, Red = Booked with passengerId)
 * and passenger transaction history navigator (HistoryDoublyLinkedList).
 */
@SuppressWarnings("serial")
public class SeatHistoryPanel extends JPanel {
    private static final Color FREE = new Color(0x2E9E4F);
    private static final Color TAKEN = new Color(0xD64545);

    private final BookingService booking;
    private final Supplier<List<Flight>> flightSource;
    private final HistoryDoublyLinkedList.Registry history;

    private final JComboBox<FlightItem> flightBox = new JComboBox<>();
    private final JLabel summaryLabel = new JLabel(" ");
    private final JPanel gridPanel = new JPanel();

    private final JComboBox<PassengerItem> passengerBox = new JComboBox<>();
    private final JLabel headerLabel = new JLabel(" ");
    private final JLabel positionLabel = new JLabel(" ");
    private final JTextArea detailArea = new JTextArea(8, 28);
    private final JButton firstBtn = new JButton("|< First"), prevBtn = new JButton("< Prev"),
            nextBtn = new JButton("Next >"), lastBtn = new JButton("Last >|");

    private HistoryDoublyLinkedList current;
    private Node cursor;
    private boolean updating;

    private static class FlightItem {
        final Flight f;
        FlightItem(Flight f) { this.f = f; }
        @Override public String toString() {
            return f.getFlightId() + "  " + f.getOrigin().getCode() + " -> " + f.getDestination().getCode();
        }
    }

    private static class PassengerItem {
        final String id, name;
        PassengerItem(String id, String name) { this.id = id; this.name = name; }
        @Override public String toString() { return name == null ? id : id + " - " + name; }
    }

    public SeatHistoryPanel(BookingService booking, Supplier<List<Flight>> flightSource,
                            HistoryDoublyLinkedList.Registry history) {
        this.booking = booking;
        this.flightSource = flightSource;
        this.history = history;
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        top.add(new JLabel("Flight:"));
        top.add(flightBox);
        top.add(summaryLabel);
        top.add(legend(FREE, "Available"));
        top.add(legend(TAKEN, "Booked (with passengerId)"));
        add(top, BorderLayout.NORTH);

        JScrollPane seatScroll = new JScrollPane(gridPanel);
        seatScroll.setBorder(BorderFactory.createTitledBorder("Seat Map"));

        JPanel hist = new JPanel(new BorderLayout(6, 6));
        hist.setBorder(BorderFactory.createTitledBorder("Passenger Transaction History"));
        JPanel pick = new JPanel(new BorderLayout(6, 0));
        pick.add(new JLabel("Passenger:"), BorderLayout.WEST);
        pick.add(passengerBox, BorderLayout.CENTER);
        JPanel head = new JPanel(new GridLayout(3, 1));
        head.add(pick);
        head.add(headerLabel);
        head.add(positionLabel);
        hist.add(head, BorderLayout.NORTH);
        detailArea.setEditable(false);
        detailArea.setLineWrap(true);
        detailArea.setWrapStyleWord(true);
        hist.add(new JScrollPane(detailArea), BorderLayout.CENTER);
        JPanel nav = new JPanel(new GridLayout(1, 4, 4, 0));
        nav.add(firstBtn); nav.add(prevBtn); nav.add(nextBtn); nav.add(lastBtn);
        hist.add(nav, BorderLayout.SOUTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, seatScroll, hist);
        split.setResizeWeight(0.62);
        add(split, BorderLayout.CENTER);

        flightBox.addActionListener(e -> { if (!updating) drawSeats(); });
        passengerBox.addActionListener(e -> { if (!updating) selectPassenger(); });
        firstBtn.addActionListener(e -> move(current == null ? null : current.head()));
        lastBtn.addActionListener(e -> move(current == null ? null : current.tail()));
        prevBtn.addActionListener(e -> move(cursor == null ? null : cursor.getPrev()));
        nextBtn.addActionListener(e -> move(cursor == null ? null : cursor.getNext()));

        refresh();
    }

    private static JLabel legend(Color c, String text) {
        JLabel l = new JLabel(text);
        l.setIcon(new Icon() {
            public void paintIcon(Component comp, Graphics g, int x, int y) { g.setColor(c); g.fillRect(x, y, 14, 14); }
            public int getIconWidth() { return 14; }
            public int getIconHeight() { return 14; }
        });
        return l;
    }

    public void refresh() {
        history.sync();
        updating = true;
        try {
            String keepFlight = flightBox.getSelectedItem() == null ? null : ((FlightItem) flightBox.getSelectedItem()).f.getFlightId();
            flightBox.removeAllItems();
            FlightItem select = null;
            for (Flight f : flightSource.get()) {
                FlightItem it = new FlightItem(f);
                flightBox.addItem(it);
                if (f.getFlightId().equals(keepFlight)) select = it;
            }
            if (select != null) flightBox.setSelectedItem(select);

            String keepPassenger = passengerBox.getSelectedItem() == null ? null : ((PassengerItem) passengerBox.getSelectedItem()).id;
            passengerBox.removeAllItems();
            PassengerItem sel = null;
            for (String id : history.passengerIds()) {
                PassengerItem it = new PassengerItem(id, history.get(id).getPassengerName());
                passengerBox.addItem(it);
                if (id.equals(keepPassenger)) sel = it;
            }
            if (sel != null) passengerBox.setSelectedItem(sel);
        } finally {
            updating = false;
        }
        drawSeats();
        selectPassenger();
    }

    private void drawSeats() {
        gridPanel.removeAll();
        FlightItem fi = (FlightItem) flightBox.getSelectedItem();
        if (fi == null) {
            summaryLabel.setText("No flights available.");
        } else {
            SeatMap map = booking.getSeatMap(fi.f.getFlightId());
            summaryLabel.setText("Available: " + map.getAvailableCount() + "/" + (map.getRows() * map.getCols()) + "   ");

            CustomHashMap<String, Ticket> bySeat = new CustomHashMap<>();
            for (Ticket t : booking.getAllTickets())
                if (t.getFlightId().equals(fi.f.getFlightId())) bySeat.put(t.getSeatCode(), t);

            boolean aisle = map.getCols() >= 4;
            int aisleAfter = map.getCols() / 2;
            int gridCols = map.getCols() + (aisle ? 1 : 0);
            gridPanel.setLayout(new GridLayout(map.getRows(), gridCols, 4, 4));
            for (int r = 0; r < map.getRows(); r++) {
                for (int c = 0; c < map.getCols(); c++) {
                    if (aisle && c == aisleAfter) gridPanel.add(new JLabel());
                    gridPanel.add(seatButton(map.getSeat(r, c), bySeat));
                }
            }
        }
        gridPanel.revalidate();
        gridPanel.repaint();
    }

    private JButton seatButton(Seat s, CustomHashMap<String, Ticket> bySeat) {
        JButton b = new JButton();
        b.setPreferredSize(new Dimension(62, 44));
        b.setMargin(new Insets(1, 1, 1, 1));
        b.setOpaque(true);
        b.setContentAreaFilled(true);
        b.setForeground(Color.WHITE);
        b.setFocusPainted(false);
        b.setBorder(new LineBorder(Color.DARK_GRAY));
        if (s.isBooked()) {
            b.setBackground(TAKEN);
            b.setText("<html><center>" + s.getCode() + "<br><small>" + s.getPassengerId() + "</small></center></html>");
            Ticket t = bySeat.get(s.getCode());
            b.setToolTipText(t == null ? s.getCode() + " - " + s.getPassengerId()
                    : s.getCode() + " - " + t.getPassenger() + " - ticket " + t.getTicketId() + " - " + t.getClassName());
            b.addActionListener(e -> showPassenger(s.getPassengerId()));
        } else {
            b.setBackground(FREE);
            b.setText(s.getCode());
            b.setToolTipText("Seat " + s.getCode() + " - Available");
        }
        return b;
    }

    private void showPassenger(String passengerId) {
        for (int i = 0; i < passengerBox.getItemCount(); i++) {
            if (passengerBox.getItemAt(i).id.equals(passengerId)) {
                passengerBox.setSelectedIndex(i);
                return;
            }
        }
        current = null;
        cursor = null;
        headerLabel.setText("Passenger: " + passengerId);
        positionLabel.setText("No session history (ticket restored from CSV)");
        detailArea.setText("");
        updateButtons();
    }

    private void selectPassenger() {
        PassengerItem it = (PassengerItem) passengerBox.getSelectedItem();
        HistoryDoublyLinkedList list = it == null ? null : history.get(it.id);
        Node keep = (list != null && list == current && cursor != null && cursor.isLinked()) ? cursor : null;
        current = list;
        if (list == null || list.isEmpty()) {
            current = null;
            cursor = null;
            headerLabel.setText(it == null ? "No passenger transactions recorded yet." : "Passenger: " + it.id);
            positionLabel.setText(" ");
            detailArea.setText("");
            updateButtons();
            return;
        }
        move(keep != null ? keep : list.tail());
    }

    private void move(Node n) {
        if (n == null) return;
        cursor = n;
        int pos = 1;
        for (Node p = n.getPrev(); p != null; p = p.getPrev()) pos++;
        headerLabel.setText("Passenger: " + current.getPassengerId()
                + (current.getPassengerName() == null ? "" : " - " + current.getPassengerName()));
        positionLabel.setText("Transaction " + pos + " / " + current.size());
        HistoryDoublyLinkedList.Entry e = n.getEntry();
        detailArea.setText("Time: " + new SimpleDateFormat("dd/MM/yyyy HH:mm:ss").format(new Date(e.getTimestamp()))
                + "\nType: " + e.getType() + "\nReference: " + e.getReference() + "\n\n" + e.getDescription());
        detailArea.setCaretPosition(0);
        updateButtons();
    }

    private void updateButtons() {
        boolean has = current != null && cursor != null;
        prevBtn.setEnabled(has && cursor.getPrev() != null);
        firstBtn.setEnabled(prevBtn.isEnabled());
        nextBtn.setEnabled(has && cursor.getNext() != null);
        lastBtn.setEnabled(nextBtn.isEnabled());
    }
}