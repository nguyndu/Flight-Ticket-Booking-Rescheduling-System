package services;

import dsa.ActionStack;
import dsa.CustomHashMap;
import dsa.SeatMap;
import dsa.WaitlistMinHeap;
import models.*;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Business logic for Booking / Cancelling / Rescheduling / Undo / Waitlist (Member 2).
 *
 * Data structures:
 *  - CustomHashMap<ticketId, Ticket>          : O(1) ticket lookup
 *  - CustomHashMap<flightId, WaitlistMinHeap> : priority waitlist per flight
 *  - CustomHashMap<flightId, SeatMap>         : seat map (TV3's SeatMap) per flight
 *  - ActionStack                              : LIFO stack for Undo
 */
public class BookingService {

    /** Decouples this service from TV1's FlightService: only needs flight lookup by id. */
    public interface FlightLookup { Flight findFlight(String flightId); }

    /** Result of an operation (used by the GUI to display messages). */
    public static class Result {
        public final boolean success;
        public final String message;
        public final Ticket ticket;               // ticket created / rescheduled
        public final WaitlistRequest waitlisted;  // set if the passenger was put on the waitlist
        public final Ticket promotedTicket;       // ticket of the passenger promoted from the waitlist

        private Result(boolean ok, String msg, Ticket t, WaitlistRequest w, Ticket p) {
            success = ok; message = msg; ticket = t; waitlisted = w; promotedTicket = p;
        }
        static Result fail(String msg) { return new Result(false, msg, null, null, null); }
        static Result ok(String msg, Ticket t, Ticket promoted) { return new Result(true, msg, t, null, promoted); }
        static Result wait(String msg, WaitlistRequest w) { return new Result(true, msg, null, w, null); }
    }

    private final FlightLookup flights;
    private final CustomHashMap<String, Ticket> tickets = new CustomHashMap<>();
    private final CustomHashMap<String, WaitlistMinHeap> waitlists = new CustomHashMap<>();
    private final CustomHashMap<String, SeatMap> seatMaps = new CustomHashMap<>();
    private final CustomHashMap<String, Passenger> passengersByPhone = new CustomHashMap<>();
    private final ActionStack undoStack = new ActionStack();
    private final List<Consumer<BookingAction>> listeners = new ArrayList<>();
    private int ticketCounter = 1000;
    private int passengerCounter = 0;

    public BookingService(FlightLookup flights) { this.flights = flights; }
    public BookingService(FlightService flightService) { this(flightService::getFlightById); }

    // ---------------------------------------------------------------- passengers

    /** Returns the existing passenger (by phone) or creates a new one: O(1). */
    public Passenger registerPassenger(String name, String phone) {
        String key = (phone == null || phone.isBlank()) ? name.trim().toLowerCase() : phone.trim();
        Passenger p = passengersByPhone.get(key);
        if (p == null) {
            p = new Passenger("P" + (++passengerCounter), name.trim(), phone == null ? "" : phone.trim());
            passengersByPhone.put(key, p);
        }
        return p;
    }

    // ---------------------------------------------------------------- booking

    /**
     * Books a ticket. Seat available -> ticket created; flight full -> passenger goes to the waitlist.
     * @param preferredSeat desired seat (e.g. "3B") or null to let the system pick the first free seat.
     * Complexity: O(1) with a chosen seat; O(rows*cols) when auto-searching; O(log n) to push into the heap.
     */
    public Result bookTicket(Passenger passenger, String flightId, int seatClass, String preferredSeat) {
        if (passenger == null) return Result.fail("Missing passenger information.");
        if (seatClass < 1 || seatClass > 3) return Result.fail("Invalid seat class (1-3).");
        Flight flight = flights.findFlight(flightId);
        if (flight == null) return Result.fail("Flight not found: " + flightId);

        boolean hasPreferred = preferredSeat != null && !preferredSeat.isBlank();
        SeatMap map = getSeatMap(flightId);
        String seat = findFreeSeat(flight, map, preferredSeat);

        if (seat != null) {
            map.bookSeat(seat);
            Ticket t = newTicket(passenger, flightId, seat, seatClass);
            tickets.put(t.getTicketId(), t);
            record(new BookingAction(BookingAction.Type.BOOK, t.getTicketId()).neu(flightId, seat));
            return Result.ok("Booking successful: " + t, t, null);
        }
        if (hasPreferred) return Result.fail("Seat " + preferredSeat.trim().toUpperCase() + " is taken or does not exist.");

        WaitlistRequest req = new WaitlistRequest(passenger, flightId, seatClass);
        waitlistOf(flightId).insert(req);
        record(new BookingAction(BookingAction.Type.WAITLIST, req.getRequestId()).waitlist(req));
        return Result.wait("Flight " + flightId + " is full. Added to the waitlist: " + req, req);
    }

    // ---------------------------------------------------------------- rescheduling

    /**
     * Moves a ticket to a new flight/seat: O(1) ticket lookup -> reserve the new seat -> release the old seat ->
     * extractMin() from the old flight's waitlist to immediately give the freed seat to the highest-priority passenger.
     */
    public Result rescheduleTicket(String ticketId, String newFlightId, String preferredSeat) {
        Ticket t = tickets.get(ticketId == null ? "" : ticketId.trim());
        if (t == null) return Result.fail("Ticket not found: " + ticketId);
        if (t.getFlightId().equals(newFlightId)) return Result.fail("The ticket is already on flight " + newFlightId + ".");
        Flight nf = flights.findFlight(newFlightId);
        if (nf == null) return Result.fail("Flight not found: " + newFlightId);

        SeatMap newMap = getSeatMap(newFlightId);
        String newSeat = findFreeSeat(nf, newMap, preferredSeat);
        if (newSeat == null) {
            boolean hasPreferred = preferredSeat != null && !preferredSeat.isBlank();
            return Result.fail(hasPreferred ? "Seat " + preferredSeat.trim().toUpperCase() + " is taken or does not exist."
                                            : "Flight " + newFlightId + " is full; cannot reschedule.");
        }

        String oldFlight = t.getFlightId(), oldSeat = t.getSeatCode();
        newMap.bookSeat(newSeat);
        getSeatMap(oldFlight).releaseSeat(oldSeat);
        t.setFlightId(newFlightId);
        t.setSeatCode(newSeat);

        BookingAction action = new BookingAction(BookingAction.Type.RESCHEDULE, ticketId)
                .old(oldFlight, oldSeat).neu(newFlightId, newSeat);
        Ticket promoted = promoteFromWaitlist(oldFlight, oldSeat, action);
        record(action);

        String msg = "Reschedule successful: " + t;
        if (promoted != null) msg += "\nPromoted from waitlist: " + promoted;
        return Result.ok(msg, t, promoted);
    }

    // ---------------------------------------------------------------- cancelling

    public Result cancelTicket(String ticketId) {
        Ticket t = tickets.get(ticketId == null ? "" : ticketId.trim());
        if (t == null) return Result.fail("Ticket not found: " + ticketId);
        tickets.remove(t.getTicketId());
        t.setStatus(Ticket.Status.CANCELLED);
        getSeatMap(t.getFlightId()).releaseSeat(t.getSeatCode());

        BookingAction action = new BookingAction(BookingAction.Type.CANCEL, t.getTicketId())
                .old(t.getFlightId(), t.getSeatCode()).snapshot(t);
        Ticket promoted = promoteFromWaitlist(t.getFlightId(), t.getSeatCode(), action);
        record(action);

        String msg = "Ticket " + t.getTicketId() + " cancelled.";
        if (promoted != null) msg += "\nPromoted from waitlist: " + promoted;
        return Result.ok(msg, t, promoted);
    }

    // ---------------------------------------------------------------- undo

    /** Pops the latest action and restores the previous state (including reverting any waitlist promotion). */
    public Result undoLastAction() {
        BookingAction a = undoStack.pop();
        if (a == null) return Result.fail("Nothing to undo.");

        switch (a.getType()) {
            case BOOK -> {
                getSeatMap(a.getNewFlightId()).releaseSeat(a.getNewSeat());
                tickets.remove(a.getTicketId());
            }
            case WAITLIST -> waitlistOf(a.getWaitlistRequest().getFlightId()).remove(a.getWaitlistRequest().getRequestId());
            case CANCEL -> {
                revertPromotion(a);
                Ticket t = a.getTicketSnapshot();
                getSeatMap(a.getOldFlightId()).bookSeat(a.getOldSeat());
                t.setStatus(Ticket.Status.CONFIRMED);
                tickets.put(t.getTicketId(), t);
            }
            case RESCHEDULE -> {
                revertPromotion(a);
                Ticket t = tickets.get(a.getTicketId());
                getSeatMap(a.getNewFlightId()).releaseSeat(a.getNewSeat());
                getSeatMap(a.getOldFlightId()).bookSeat(a.getOldSeat());
                t.setFlightId(a.getOldFlightId());
                t.setSeatCode(a.getOldSeat());
            }
        }
        return Result.ok("Undone: " + a, null, null);
    }

    // ---------------------------------------------------------------- queries

    public Ticket getTicket(String ticketId) { return tickets.get(ticketId); }
    public List<Ticket> getAllTickets() { return tickets.values(); }
    public int getTicketCount() { return tickets.size(); }
    public int getUndoDepth() { return undoStack.size(); }

    /** Waitlist of a flight, in priority order. */
    public List<WaitlistRequest> getWaitlist(String flightId) {
        WaitlistMinHeap h = waitlists.get(flightId);
        return h == null ? new ArrayList<>() : h.toSortedList();
    }

    /** Seat map of a flight (TV3 uses it to draw the seat grid). Created lazily from the flight's dimensions. */
    public SeatMap getSeatMap(String flightId) {
        SeatMap m = seatMaps.get(flightId);
        if (m == null) {
            Flight f = flights.findFlight(flightId);
            if (f == null) throw new IllegalArgumentException("Flight does not exist: " + flightId);
            m = new SeatMap(f.getRows(), f.getCols());
            seatMaps.put(flightId, m);
        }
        return m;
    }

    /** Called by TV3 (FileService) when reloading tickets from tickets.csv. */
    public boolean restoreTicket(Ticket t) {
        if (!getSeatMap(t.getFlightId()).bookSeat(t.getSeatCode())) return false;
        tickets.put(t.getTicketId(), t);
        try { ticketCounter = Math.max(ticketCounter, Integer.parseInt(t.getTicketId().substring(2))); }
        catch (RuntimeException ignored) { }
        return true;
    }

    /** Called by TV3 (FileService) when reloading waitlist.csv. */
    public void restoreWaitlist(WaitlistRequest r) { waitlistOf(r.getFlightId()).insert(r); }

    /** TV3 registers here to record into HistoryDoublyLinkedList whenever a new action happens. */
    public void addActionListener(Consumer<BookingAction> l) { listeners.add(l); }

    // ---------------------------------------------------------------- internals

    private WaitlistMinHeap waitlistOf(String flightId) {
        WaitlistMinHeap h = waitlists.get(flightId);
        if (h == null) { h = new WaitlistMinHeap(); waitlists.put(flightId, h); }
        return h;
    }

    private Ticket newTicket(Passenger p, String flightId, String seat, int seatClass) {
        return new Ticket("TK" + (++ticketCounter), p, flightId, seat, seatClass);
    }

    private void record(BookingAction a) {
        undoStack.push(a);
        for (Consumer<BookingAction> l : listeners) l.accept(a);
    }

    /** A seat just became free -> extract the highest-priority passenger (extractMin) and assign that seat immediately. */
    private Ticket promoteFromWaitlist(String flightId, String freedSeat, BookingAction action) {
        WaitlistMinHeap heap = waitlists.get(flightId);
        if (heap == null || heap.isEmpty()) return null;
        WaitlistRequest req = heap.extractMin();
        getSeatMap(flightId).bookSeat(freedSeat);
        Ticket t = newTicket(req.getPassenger(), flightId, freedSeat, req.getSeatClass());
        tickets.put(t.getTicketId(), t);
        action.setPromoted(t, req);
        return t;
    }

    /** Reverts a promotion: revoke the ticket/seat and put the request back on the waitlist with its original score. */
    private void revertPromotion(BookingAction a) {
        Ticket p = a.getPromotedTicket();
        if (p == null) return;
        getSeatMap(p.getFlightId()).releaseSeat(p.getSeatCode());
        tickets.remove(p.getTicketId());
        waitlistOf(p.getFlightId()).insert(a.getPromotedRequest());
    }

    /** The chosen seat if free; otherwise the first free seat (row 1.., column A..). */
    private String findFreeSeat(Flight f, SeatMap map, String preferred) {
        if (preferred != null && !preferred.isBlank()) {
            String s = preferred.trim().toUpperCase();
            return map.isAvailable(s) ? s : null;
        }
        for (int r = 1; r <= f.getRows(); r++) {
            for (int c = 0; c < f.getCols(); c++) {
                String code = r + String.valueOf((char) ('A' + c));
                if (map.isAvailable(code)) return code;
            }
        }
        return null;
    }
}
