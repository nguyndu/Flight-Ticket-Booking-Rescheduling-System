package dsa;

import models.BookingAction;
import models.Ticket;
import models.WaitlistRequest;
import services.BookingService;

import java.util.ArrayList;
import java.util.List;

/**
 * Custom Doubly Linked List storing the booking / rescheduling / cancellation history of ONE passenger.
 */
public class HistoryDoublyLinkedList {

    public static class Entry {
        private final long timestamp;
        private final String type;
        private final String reference;
        private final String description;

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

    public static class Node {
        private final Entry entry;
        private Node prev, next;
        private boolean linked = true;

        private Node(Entry entry) { this.entry = entry; }

        public Entry getEntry() { return entry; }
        public Node getNext() { return next; }
        public Node getPrev() { return prev; }
        public boolean isLinked() { return linked; }
    }

    private final String passengerId;
    private String passengerName;
    private Node head, tail;
    private int size;

    public HistoryDoublyLinkedList(String passengerId) { this.passengerId = passengerId; }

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

    public void remove(Node n) {
        if (n == null || !n.linked) return;
        if (n.prev == null) head = n.next; else n.prev.next = n.next;
        if (n.next == null) tail = n.prev; else n.next.prev = n.prev;
        n.prev = n.next = null;
        n.linked = false;
        size--;
    }

    public Node head() { return head; }
    public Node tail() { return tail; }
    public int size() { return size; }
    public boolean isEmpty() { return size == 0; }
    public String getPassengerId() { return passengerId; }
    public String getPassengerName() { return passengerName; }
    public void setPassengerName(String name) { this.passengerName = name; }

    public List<Entry> toListForward() {
        List<Entry> out = new ArrayList<>(size);
        for (Node n = head; n != null; n = n.next) out.add(n.entry);
        return out;
    }

    public List<Entry> toListBackward() {
        List<Entry> out = new ArrayList<>(size);
        for (Node n = tail; n != null; n = n.prev) out.add(n.entry);
        return out;
    }

    public static class Registry {
        private static class Batch {
            final List<HistoryDoublyLinkedList> lists = new ArrayList<>(2);
            final List<Node> nodes = new ArrayList<>(2);
        }

        private final BookingService booking;
        private final CustomHashMap<String, HistoryDoublyLinkedList> byPassenger = new CustomHashMap<>();
        private final List<Batch> batches = new ArrayList<>();

        public Registry(BookingService booking) {
            this.booking = booking;
            booking.addActionListener(this::onAction);
        }

        public HistoryDoublyLinkedList get(String passengerId) {
            return passengerId == null ? null : byPassenger.get(passengerId);
        }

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

        public void sync() { dropUndone(booking.getUndoDepth()); }

        private void onAction(BookingAction a) {
            dropUndone(booking.getUndoDepth() - 1);

            Batch b = new Batch();
            String id = a.getTicketId();
            switch (a.getType()) {
                case BOOK -> add(b, personOf(a, null), a, "BOOK", id,
                        "Booked ticket " + id + " - flight " + a.getNewFlightId() + ", seat " + a.getNewSeat());
                case WAITLIST -> {
                    WaitlistRequest r = a.getWaitlistRequest();
                    add(b, r.getPassenger().getPassengerId(), r.getPassenger().getName(), a, "WAITLIST", r.getRequestId(),
                            "Joined waitlist " + r.getRequestId() + " - flight " + r.getFlightId()
                                    + ", class " + r.getSeatClass());
                }
                case RESCHEDULE -> add(b, personOf(a, null), a, "RESCHEDULE", id,
                        "Rescheduled ticket " + id + ": " + a.getOldFlightId() + "/" + a.getOldSeat()
                                + " -> " + a.getNewFlightId() + "/" + a.getNewSeat());
                case CANCEL -> add(b, personOf(a, a.getTicketSnapshot()), a, "CANCEL", id,
                        "Cancelled ticket " + id + " (" + a.getOldFlightId() + "/" + a.getOldSeat() + ")");
            }
            Ticket promoted = a.getPromotedTicket();
            if (promoted != null) {
                add(b, promoted.getPassenger().getPassengerId(), promoted.getPassenger().getName(), a, "PROMOTED",
                        promoted.getTicketId(), "Promoted from waitlist to ticket " + promoted.getTicketId()
                                + " - flight " + promoted.getFlightId() + ", seat " + promoted.getSeatCode());
            }
            batches.add(b);
        }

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