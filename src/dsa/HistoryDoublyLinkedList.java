package dsa;

import models.BookingAction;
import models.Ticket;
import models.WaitlistRequest;
import services.BookingService;

import java.util.ArrayList;
import java.util.List;

/**
 * Danh sách liên kết đôi (tự cài đặt) lưu chuỗi lịch sử đặt / đổi / hủy vé của MỘT hành khách.
 * Mỗi nút có con trỏ next (sang giao dịch mới hơn) và prev (về giao dịch cũ hơn).
 *
 *   thêm cuối addLast  : O(1) (giữ con trỏ tail)
 *   gỡ một nút remove  : O(1) (nhờ có prev nên không cần duyệt tìm nút đứng trước)
 *   duyệt tiến / lùi   : O(n) toàn bộ, O(1) mỗi bước next/prev
 *   bộ nhớ             : O(n)
 *
 * Lớp lồng {@link Registry} giữ một danh sách riêng cho từng passengerId và tự ghi lại các hành động
 * phát ra từ BookingService.addActionListener(...).
 */
public class HistoryDoublyLinkedList {

    // ------------------------------------------------------------------ một bản ghi lịch sử

    /** Một giao dịch trong lịch sử (bất biến). */
    public static class Entry {
        private final long timestamp;     // System.currentTimeMillis() lúc hành động xảy ra
        private final String type;        // BOOK / WAITLIST / RESCHEDULE / CANCEL / PROMOTED
        private final String reference;   // mã vé (TKxxxx) hoặc mã yêu cầu chờ (Wx)
        private final String description; // mô tả hiển thị cho người dùng

        public Entry(long timestamp, String type, String reference, String description) {
            this.timestamp = timestamp;
            this.type = type;
            this.reference = reference;
            this.description = description;
        }

        public long getTimestamp() { return timestamp; }
        public String getType() { return type; }
        public String getReference() { return reference; }
        public String getDescription() { return description; }

        @Override public String toString() { return type + " " + reference + ": " + description; }
    }

    // ------------------------------------------------------------------ nút

    /** Nút của danh sách liên kết đôi. */
    public static class Node {
        private final Entry entry;
        private Node prev, next;
        private boolean linked = true;   // false sau khi bị gỡ khỏi danh sách

        private Node(Entry entry) { this.entry = entry; }

        public Entry getEntry() { return entry; }
        /** Giao dịch MỚI hơn (null nếu đây là nút cuối). */
        public Node getNext() { return next; }
        /** Giao dịch CŨ hơn (null nếu đây là nút đầu). */
        public Node getPrev() { return prev; }
        /** true nếu nút vẫn còn nằm trong danh sách. */
        public boolean isLinked() { return linked; }
    }

    // ------------------------------------------------------------------ danh sách của một hành khách

    private final String passengerId;
    private String passengerName;
    private Node head, tail;
    private int size;

    public HistoryDoublyLinkedList(String passengerId) { this.passengerId = passengerId; }

    /** Thêm giao dịch vào cuối (mới nhất). O(1). Trả về nút vừa tạo. */
    public Node addLast(Entry e) {
        Node n = new Node(e);
        if (tail == null) {
            head = tail = n;
        } else {
            n.prev = tail;
            tail.next = n;
            tail = n;
        }
        size++;
        return n;
    }

    /** Gỡ một nút khỏi danh sách. O(1). Không làm gì nếu nút đã bị gỡ. */
    public void remove(Node n) {
        if (n == null || !n.linked) return;
        if (n.prev == null) head = n.next; else n.prev.next = n.next;
        if (n.next == null) tail = n.prev; else n.next.prev = n.prev;
        n.prev = n.next = null;
        n.linked = false;
        size--;
    }

    public Node head() { return head; }   // giao dịch cũ nhất
    public Node tail() { return tail; }   // giao dịch mới nhất
    public int size() { return size; }
    public boolean isEmpty() { return size == 0; }
    public String getPassengerId() { return passengerId; }
    public String getPassengerName() { return passengerName; }
    public void setPassengerName(String name) { this.passengerName = name; }

    /** Duyệt tiến bằng next: từ cũ nhất đến mới nhất. */
    public List<Entry> toListForward() {
        List<Entry> out = new ArrayList<>(size);
        for (Node n = head; n != null; n = n.next) out.add(n.entry);
        return out;
    }

    /** Duyệt lùi bằng prev: từ mới nhất về cũ nhất. */
    public List<Entry> toListBackward() {
        List<Entry> out = new ArrayList<>(size);
        for (Node n = tail; n != null; n = n.prev) out.add(n.entry);
        return out;
    }

    // ================================================================== Registry

    /**
     * Quản lý lịch sử của mọi hành khách: passengerId -> HistoryDoublyLinkedList (CustomHashMap, O(1)).
     * Đăng ký vào BookingService một lần; từ đó mỗi hành động mới được thêm vào cuối danh sách đúng người.
     *
     * Undo: BookingService.undoLastAction() không phát sự kiện, nên Registry đối chiếu độ sâu ngăn xếp
     * Undo (getUndoDepth) với số hành động nó đã ghi và gỡ đúng các nút của hành động bị hoàn tác
     * (O(1) mỗi nút nhờ danh sách liên kết đôi). Việc này chạy trong {@link #sync()} và trước mỗi lần ghi mới.
     */
    public static class Registry {
        /** Các nút do MỘT hành động tạo ra (có thể là 2 người: người thao tác + người được đẩy lên từ danh sách chờ). */
        private static class Batch {
            final List<HistoryDoublyLinkedList> lists = new ArrayList<>(2);
            final List<Node> nodes = new ArrayList<>(2);
        }

        private final BookingService booking;
        private final CustomHashMap<String, HistoryDoublyLinkedList> byPassenger = new CustomHashMap<>();
        private final List<Batch> batches = new ArrayList<>();   // khớp 1-1 với ngăn xếp Undo của BookingService

        public Registry(BookingService booking) {
            this.booking = booking;
            booking.addActionListener(this::onAction);
        }

        /** Danh sách lịch sử của hành khách, hoặc null nếu chưa có giao dịch nào. */
        public HistoryDoublyLinkedList get(String passengerId) {
            return passengerId == null ? null : byPassenger.get(passengerId);
        }

        /** passengerId của những hành khách đang có ít nhất một giao dịch, sắp theo số thứ tự (P2 trước P10). */
        public List<String> passengerIds() {
            List<String> ids = new ArrayList<>();
            for (String id : byPassenger.keys()) {
                HistoryDoublyLinkedList l = byPassenger.get(id);
                if (l != null && !l.isEmpty()) ids.add(id);
            }
            FlightSorter.mergeSort(ids, (x, y) -> {
                int c = Integer.compare(idNumber(x), idNumber(y));
                return c != 0 ? c : x.compareTo(y);
            });
            return ids;
        }

        /** Gỡ khỏi lịch sử những hành động đã bị Undo. Gọi trước khi đọc lịch sử để hiển thị. */
        public void sync() { dropUndone(booking.getUndoDepth()); }

        // ---- ghi nhận hành động mới (listener của BookingService)

        private void onAction(BookingAction a) {
            // record() đã push hành động này vào ngăn xếp Undo, nên depth - 1 là số hành động cũ còn hiệu lực.
            dropUndone(booking.getUndoDepth() - 1);

            Batch b = new Batch();
            String id = a.getTicketId();
            switch (a.getType()) {
                case BOOK -> add(b, personOf(a, null), a, "BOOK", id,
                        "Đặt vé " + id + " - chuyến " + a.getNewFlightId() + ", ghế " + a.getNewSeat());
                case WAITLIST -> {
                    WaitlistRequest r = a.getWaitlistRequest();
                    add(b, r.getPassenger().getPassengerId(), r.getPassenger().getName(), a, "WAITLIST", r.getRequestId(),
                            "Vào danh sách chờ " + r.getRequestId() + " - chuyến " + r.getFlightId()
                                    + ", hạng " + r.getSeatClass());
                }
                case RESCHEDULE -> add(b, personOf(a, null), a, "RESCHEDULE", id,
                        "Đổi vé " + id + ": " + a.getOldFlightId() + "/" + a.getOldSeat()
                                + " → " + a.getNewFlightId() + "/" + a.getNewSeat());
                case CANCEL -> add(b, personOf(a, a.getTicketSnapshot()), a, "CANCEL", id,
                        "Hủy vé " + id + " (" + a.getOldFlightId() + "/" + a.getOldSeat() + ")");
            }
            // Cancel/Reschedule có thể đẩy một hành khách từ danh sách chờ lên: ghi vào lịch sử của người đó.
            Ticket promoted = a.getPromotedTicket();
            if (promoted != null) {
                add(b, promoted.getPassenger().getPassengerId(), promoted.getPassenger().getName(), a, "PROMOTED",
                        promoted.getTicketId(), "Được xếp từ danh sách chờ lên vé " + promoted.getTicketId()
                                + " - chuyến " + promoted.getFlightId() + ", ghế " + promoted.getSeatCode());
            }
            batches.add(b);
        }

        /** passengerId của người thực hiện hành động; tra từ vé nếu hành động không mang sẵn id. */
        private String personOf(BookingAction a, Ticket fallback) {
            if (a.getPassengerId() != null) return a.getPassengerId();
            Ticket t = fallback != null ? fallback : booking.getTicket(a.getTicketId());
            return t == null ? null : t.getPassenger().getPassengerId();
        }

        private void add(Batch b, String passengerId, BookingAction a, String type, String ref, String text) {
            if (passengerId == null) return;
            Ticket t = a.getTicketSnapshot() != null ? a.getTicketSnapshot() : booking.getTicket(a.getTicketId());
            add(b, passengerId, t == null ? null : t.getPassenger().getName(), a, type, ref, text);
        }

        private void add(Batch b, String passengerId, String name, BookingAction a, String type, String ref, String text) {
            HistoryDoublyLinkedList list = byPassenger.get(passengerId);
            if (list == null) {
                list = new HistoryDoublyLinkedList(passengerId);
                byPassenger.put(passengerId, list);
            }
            if (name != null) list.setPassengerName(name);
            b.lists.add(list);
            b.nodes.add(list.addLast(new Entry(a.getTimestamp(), type, ref, text)));
        }

        /** Bỏ các batch ở cuối cho tới khi chỉ còn keep batch (Undo là LIFO nên luôn là các batch cuối). */
        private void dropUndone(int keep) {
            while (batches.size() > Math.max(keep, 0)) {
                Batch b = batches.remove(batches.size() - 1);
                for (int i = 0; i < b.nodes.size(); i++) b.lists.get(i).remove(b.nodes.get(i));
            }
        }

        private static int idNumber(String id) {
            try { return Integer.parseInt(id.replaceAll("\\D", "")); }
            catch (NumberFormatException e) { return Integer.MAX_VALUE; }
        }
    }
}
