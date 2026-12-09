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
 * Tab 3: sơ đồ ghế của một chuyến (Xanh = trống, Đỏ = đã đặt kèm passengerId)
 * và khung duyệt tiến/lùi lịch sử giao dịch của hành khách (HistoryDoublyLinkedList).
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
    private final JButton firstBtn = new JButton("|<  Đầu"), prevBtn = new JButton("<  Trước"),
            nextBtn = new JButton("Sau  >"), lastBtn = new JButton("Cuối  >|");

    private HistoryDoublyLinkedList current;   // lịch sử đang xem
    private Node cursor;                       // giao dịch đang hiển thị
    private boolean updating;                  // chặn listener khi đang nạp lại combo box

    private static class FlightItem {
        final Flight f;
        FlightItem(Flight f) { this.f = f; }
        @Override public String toString() { return f.getFlightId() + "  " + f.getOrigin().getCode() + " → " + f.getDestination().getCode(); }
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

        // --- phần trên: chọn chuyến + chú thích
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        top.add(new JLabel("Chuyến bay:"));
        top.add(flightBox);
        top.add(summaryLabel);
        top.add(legend(FREE, "Trống"));
        top.add(legend(TAKEN, "Đã đặt (kèm passengerId)"));
        add(top, BorderLayout.NORTH);

        // --- trái: lưới ghế
        JScrollPane seatScroll = new JScrollPane(gridPanel);
        seatScroll.setBorder(BorderFactory.createTitledBorder("Sơ đồ ghế"));

        // --- phải: lịch sử hành khách
        JPanel hist = new JPanel(new BorderLayout(6, 6));
        hist.setBorder(BorderFactory.createTitledBorder("Lịch sử giao dịch của hành khách"));
        JPanel pick = new JPanel(new BorderLayout(6, 0));
        pick.add(new JLabel("Hành khách:"), BorderLayout.WEST);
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

        // --- sự kiện
        flightBox.addActionListener(e -> { if (!updating) drawSeats(); });
        passengerBox.addActionListener(e -> { if (!updating) selectPassenger(); });
        firstBtn.addActionListener(e -> move(current == null ? null : current.head()));
        lastBtn.addActionListener(e -> move(current == null ? null : current.tail()));
        prevBtn.addActionListener(e -> move(cursor == null ? null : cursor.getPrev()));   // duyệt lùi: prev
        nextBtn.addActionListener(e -> move(cursor == null ? null : cursor.getNext()));   // duyệt tiến: next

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

    // ------------------------------------------------------------ làm mới (MainFrame gọi khi chuyển tab)

    /** Nạp lại danh sách chuyến, sơ đồ ghế và danh sách hành khách từ dữ liệu hiện tại. */
    public void refresh() {
        history.sync();   // gỡ khỏi lịch sử các giao dịch đã bị Undo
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

    // ------------------------------------------------------------ sơ đồ ghế

    private void drawSeats() {
        gridPanel.removeAll();
        FlightItem fi = (FlightItem) flightBox.getSelectedItem();
        if (fi == null) {
            summaryLabel.setText("Chưa có chuyến bay.");
        } else {
            SeatMap map = booking.getSeatMap(fi.f.getFlightId());
            summaryLabel.setText("Ghế trống: " + map.getAvailableCount() + "/" + (map.getRows() * map.getCols()) + "   ");

            // seatCode -> vé của chuyến này, để hiện tên trong tooltip (O(số vé), tính một lần mỗi lần vẽ).
            CustomHashMap<String, Ticket> bySeat = new CustomHashMap<>();
            for (Ticket t : booking.getAllTickets())
                if (t.getFlightId().equals(fi.f.getFlightId())) bySeat.put(t.getSeatCode(), t);

            boolean aisle = map.getCols() >= 4;
            int aisleAfter = map.getCols() / 2;                    // lối đi giữa các cột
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
                    : s.getCode() + " - " + t.getPassenger() + " - vé " + t.getTicketId() + " - " + t.getClassName());
            b.addActionListener(e -> showPassenger(s.getPassengerId()));
        } else {
            b.setBackground(FREE);
            b.setText(s.getCode());
            b.setToolTipText("Ghế " + s.getCode() + " - trống");
        }
        return b;
    }

    // ------------------------------------------------------------ lịch sử

    /** Bấm vào ghế đỏ: chọn hành khách ngồi đó trong khung lịch sử. */
    private void showPassenger(String passengerId) {
        for (int i = 0; i < passengerBox.getItemCount(); i++) {
            if (passengerBox.getItemAt(i).id.equals(passengerId)) {
                passengerBox.setSelectedIndex(i);   // kích hoạt selectPassenger()
                return;
            }
        }
        current = null;
        cursor = null;
        headerLabel.setText("Hành khách: " + passengerId);
        positionLabel.setText("Chưa có lịch sử (vé được nạp từ CSV)");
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
            headerLabel.setText(it == null ? "Chưa có hành khách nào có giao dịch." : "Hành khách: " + it.id);
            positionLabel.setText(" ");
            detailArea.setText("");
            updateButtons();
            return;
        }
        move(keep != null ? keep : list.tail());   // mặc định hiện giao dịch mới nhất
    }

    private void move(Node n) {
        if (n == null) return;
        cursor = n;
        int pos = 1;
        for (Node p = n.getPrev(); p != null; p = p.getPrev()) pos++;   // vị trí = số nút đứng trước + 1
        headerLabel.setText("Hành khách: " + current.getPassengerId()
                + (current.getPassengerName() == null ? "" : " - " + current.getPassengerName()));
        positionLabel.setText("Giao dịch " + pos + " / " + current.size());
        HistoryDoublyLinkedList.Entry e = n.getEntry();
        detailArea.setText("Thời gian: " + new SimpleDateFormat("dd/MM/yyyy HH:mm:ss").format(new Date(e.getTimestamp()))
                + "\nLoại: " + e.getType() + "\nMã: " + e.getReference() + "\n\n" + e.getDescription());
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
