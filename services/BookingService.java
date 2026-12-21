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

        // Private constructor: results are created only through the factory methods fail / ok / wait below.
        private Result(boolean ok, String msg, Ticket t, WaitlistRequest w, Ticket p) {
            success = ok; message = msg; ticket = t; waitlisted = w; promotedTicket = p;
        }
        static Result fail(String msg) { return new Result(false, msg, null, null, null); }
        static Result ok(String msg, Ticket t, Ticket promoted) { return new Result(true, msg, t, null, promoted); }
        static Result wait(String msg, WaitlistRequest w) { return new Result(true, msg, null, w, null); }
    }

    // ---- State kept by the service ----
    // How to find a Flight by its id (provided by TV1's FlightService).
    private final FlightLookup flights;
    // ticketId -> Ticket. Only CONFIRMED tickets live here, which gives O(1) lookup.
    private final CustomHashMap<String, Ticket> tickets = new CustomHashMap<>();
    // flightId -> that flight's waitlist (one heap per flight).
    private final CustomHashMap<String, WaitlistMinHeap> waitlists = new CustomHashMap<>();
    // flightId -> seat grid (created lazily, see getSeatMap).
    private final CustomHashMap<String, SeatMap> seatMaps = new CustomHashMap<>();
    // phone -> Passenger, so the same person keeps the same passengerId across bookings.
    private final CustomHashMap<String, Passenger> passengersByPhone = new CustomHashMap<>();
    // Every successful action is pushed here; undoLastAction() pops the latest one (LIFO).
    private final ActionStack undoStack = new ActionStack();
    // Observers (e.g. TV3's history list) are notified after each recorded action.
    private final List<Consumer<BookingAction>> listeners = new ArrayList<>();
    // Counters for generated ids: TK1001, TK1002, ... and P1, P2, ...
    private int ticketCounter = 1000;
    private int passengerCounter = 0;

    // The flight lookup is injected (e.g. flightService::getFlightById), so this class never depends on TV1's FlightService class.
    public BookingService(FlightLookup flights) { this.flights = flights; }

    // ---------------------------------------------------------------- passengers

    /** Returns the existing passenger (by phone) or creates a new one: O(1). */
    public Passenger registerPassenger(String name, String phone) {
        // The phone number is the identity key; if it is empty, fall back to the lowercase name.
        String key = (phone == null || phone.isBlank()) ? name.trim().toLowerCase() : phone.trim();
        // O(1) hash lookup: reuse the passenger if this key is already known.
        Passenger p = passengersByPhone.get(key);
        // Unknown passenger: create one with the next id and remember it.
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
        // Normalise the id ("  vn101 " -> "VN101") so the CustomHashMap keys (flights, seat maps, waitlists) always match.
        flightId = normalizeFlightId(flightId);
        // Validate the input first, so a bad request never changes any state.
        if (passenger == null) return Result.fail("Missing passenger information.");
        if (seatClass < 1 || seatClass > 3) return Result.fail("Invalid seat class (1-3).");
        // Find the flight: we need its seat-grid size and we must reject unknown flight ids.
        Flight flight = flights.findFlight(flightId);
        if (flight == null) return Result.fail("Flight not found: " + flightId);

        // Step 1: choose a seat - the requested one, or the first free seat if none was requested.
        boolean hasPreferred = preferredSeat != null && !preferredSeat.isBlank();
        // Get (or lazily create) this flight's seat grid.
        SeatMap map = getSeatMap(flightId);
        String seat = findFreeSeat(flight, map, preferredSeat);

        // Step 2a: a seat exists -> reserve it, create the ticket, store it and remember the action for Undo.
        if (seat != null) {
            // Mark the seat as taken in the grid (O(1)).
            occupySeat(flightId, seat, passenger.getPassengerId());
            // Create the ticket with the next ticket id.
            Ticket t = newTicket(passenger, flightId, seat, seatClass);
            // Store it in the hash map so it can be found by id in O(1).
            tickets.put(t.getTicketId(), t);
            // Push an action so the user can Undo this booking.
            record(new BookingAction(BookingAction.Type.BOOK, t.getTicketId()).neu(flightId, seat)
                    .setPassengerId(passenger.getPassengerId()));
            return Result.ok("Booking successful: " + t, t, null);
        }
        // A specific seat was requested but is taken: do NOT silently waitlist the passenger, report the error instead.
        if (hasPreferred) return Result.fail("Seat " + preferredSeat.trim().toUpperCase() + " is taken or does not exist.");

        // Step 2b: no free seat at all -> queue the passenger on this flight's waitlist (min-heap).
        WaitlistRequest req = new WaitlistRequest(passenger, flightId, seatClass);
        // Insert into this flight's min-heap: O(log n).
        waitlistOf(flightId).insert(req);
        record(new BookingAction(BookingAction.Type.WAITLIST, req.getRequestId()).waitlist(req)
                .setPassengerId(passenger.getPassengerId()));
        return Result.wait("Flight " + flightId + " is full. Added to the waitlist: " + req, req);
    }

    // ---------------------------------------------------------------- rescheduling

    /**
     * Moves a ticket to a new flight/seat: O(1) ticket lookup -> reserve the new seat -> release the old seat ->
     * extractMin() from the old flight's waitlist to immediately give the freed seat to the highest-priority passenger.
     */
    public Result rescheduleTicket(String ticketId, String newFlightId, String preferredSeat) {
        // Same normalisation for the target flight (the old flight id is already normalised inside the ticket).
        newFlightId = normalizeFlightId(newFlightId);
        // 1. O(1) lookup of the ticket in the hash map.
        Ticket t = tickets.get(ticketId == null ? "" : ticketId.trim());
        if (t == null) return Result.fail("Ticket not found: " + ticketId);
        // Moving to the same flight makes no sense - reject it.
        if (t.getFlightId().equals(newFlightId)) return Result.fail("The ticket is already on flight " + newFlightId + ".");
        // Make sure the target flight exists.
        Flight nf = flights.findFlight(newFlightId);
        if (nf == null) return Result.fail("Flight not found: " + newFlightId);

        // 2. Find a seat on the NEW flight before touching anything, so a failure leaves the old ticket intact.
        SeatMap newMap = getSeatMap(newFlightId);
        String newSeat = findFreeSeat(nf, newMap, preferredSeat);
        // No seat available: fail NOW, before any change, so there is nothing to roll back.
        if (newSeat == null) {
            boolean hasPreferred = preferredSeat != null && !preferredSeat.isBlank();
            return Result.fail(hasPreferred ? "Seat " + preferredSeat.trim().toUpperCase() + " is taken or does not exist."
                                            : "Flight " + newFlightId + " is full; cannot reschedule.");
        }

        // 3. Commit: reserve the new seat, free the old one, and update the same Ticket object.
        String oldFlight = t.getFlightId(), oldSeat = t.getSeatCode();
        // Reserve the new seat first...
        occupySeat(newFlightId, newSeat, t.getPassenger().getPassengerId());
        // ...then free the old seat. This is the seat the waitlist can take.
        freeSeat(oldFlight, oldSeat);
        // Update the SAME Ticket object in place: the hash map already points to it, so no re-insertion is needed.
        t.setFlightId(newFlightId);
        t.setSeatCode(newSeat);

        // 4. Remember old/new seat so Undo can reverse this, then offer the freed seat to the waitlist.
        BookingAction action = new BookingAction(BookingAction.Type.RESCHEDULE, t.getTicketId())
                .old(oldFlight, oldSeat).neu(newFlightId, newSeat)
                .setPassengerId(t.getPassenger().getPassengerId());
        // If someone is waiting on the OLD flight, they get the freed seat right now (also stored in the action).
        Ticket promoted = promoteFromWaitlist(oldFlight, oldSeat, action);
        // Push AFTER the promotion is known, so the action holds everything Undo needs.
        record(action);

        // Build the message for the user, mentioning the promoted passenger if there is one.
        String msg = "Reschedule successful: " + t;
        if (promoted != null) msg += "\nPromoted from waitlist: " + promoted;
        return Result.ok(msg, t, promoted);
    }

    // ---------------------------------------------------------------- cancelling

    public Result cancelTicket(String ticketId) {
        Ticket t = tickets.get(ticketId == null ? "" : ticketId.trim());
        if (t == null) return Result.fail("Ticket not found: " + ticketId);
        // Remove from the map, mark it cancelled and free the seat. The Ticket object is kept inside the action for Undo.
        tickets.remove(t.getTicketId());
        // Mark it cancelled. The object is kept inside the action so Undo can bring it back.
        t.setStatus(Ticket.Status.CANCELLED);
        // Free the seat so the next waiting passenger can use it.
        freeSeat(t.getFlightId(), t.getSeatCode());

        BookingAction action = new BookingAction(BookingAction.Type.CANCEL, t.getTicketId())
                .old(t.getFlightId(), t.getSeatCode()).snapshot(t)
                .setPassengerId(t.getPassenger().getPassengerId());
        Ticket promoted = promoteFromWaitlist(t.getFlightId(), t.getSeatCode(), action);
        // Same as in rescheduleTicket: record after the promotion is known.
        record(action);

        String msg = "Ticket " + t.getTicketId() + " cancelled.";
        if (promoted != null) msg += "\nPromoted from waitlist: " + promoted;
        return Result.ok(msg, t, promoted);
    }

    // ---------------------------------------------------------------- undo

    /** Pops the latest action and restores the previous state (including reverting any waitlist promotion). */
    public Result undoLastAction() {
        // Take the most recent action (LIFO). null means there is nothing to undo.
        BookingAction a = undoStack.pop();
        if (a == null) return Result.fail("Nothing to undo.");

        // Each case reverses exactly what the original operation did.
        switch (a.getType()) {
            // Undo a booking: free the seat and delete the ticket.
            case BOOK -> {
                // Free the seat that this booking had taken.
                freeSeat(a.getNewFlightId(), a.getNewSeat());
                tickets.remove(a.getTicketId());
            }
            // Undo a waitlist entry: remove that request from the heap.
            case WAITLIST -> waitlistOf(a.getWaitlistRequest().getFlightId()).remove(a.getWaitlistRequest().getRequestId());
            // Undo a cancel: first take back any passenger promoted into that seat,
            // then re-book the seat and put the original ticket back.
            case CANCEL -> {
                // First take back the seat from the passenger who was promoted into it (if any).
                revertPromotion(a);
                // The ticket object that the cancel had removed.
                Ticket t = a.getTicketSnapshot();
                // Occupy the seat again for the restored ticket.
                occupySeat(a.getOldFlightId(), a.getOldSeat(), t.getPassenger().getPassengerId());
                // Mark it active again.
                t.setStatus(Ticket.Status.CONFIRMED);
                tickets.put(t.getTicketId(), t);
            }
            // Undo a reschedule: revert the promotion first (this frees the old seat again),
            // then move the ticket back to its old flight and seat.
            case RESCHEDULE -> {
                // Revert the promotion first: this frees the old seat again so we can take it back.
                revertPromotion(a);
                // The ticket is still in the map (a reschedule never removes it).
                Ticket t = tickets.get(a.getTicketId());
                // Free the seat on the new flight.
                freeSeat(a.getNewFlightId(), a.getNewSeat());
                // Take the old seat back.
                occupySeat(a.getOldFlightId(), a.getOldSeat(), t.getPassenger().getPassengerId());
                // Restore the old flight and seat on the same object.
                t.setFlightId(a.getOldFlightId());
                t.setSeatCode(a.getOldSeat());
            }
        }
        // Report what was undone.
        return Result.ok("Undone: " + a, null, null);
    }

    // ---------------------------------------------------------------- queries

    // Query methods used by the GUI and by the other members. They never modify any state.
    public Ticket getTicket(String ticketId) { return tickets.get(ticketId); }
    public List<Ticket> getAllTickets() { return tickets.values(); }
    public int getTicketCount() { return tickets.size(); }
    public int getUndoDepth() { return undoStack.size(); }

    /** Waitlist of a flight, in priority order. */
    public List<WaitlistRequest> getWaitlist(String flightId) {
        flightId = normalizeFlightId(flightId); // case/space-insensitive lookup
        // A flight nobody has waited on has no heap yet -> return an empty list.
        WaitlistMinHeap h = waitlists.get(flightId);
        return h == null ? new ArrayList<>() : h.toSortedList();
    }

    /** Seat map of a flight (TV3 uses it to draw the seat grid). Created lazily from the flight's dimensions. */
    public SeatMap getSeatMap(String flightId) {
        flightId = normalizeFlightId(flightId); // case/space-insensitive lookup
        // Lazy creation: build the grid from the flight's rows x cols the first time it is needed.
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
        // Occupy the seat again. If it is already taken, the CSV row is inconsistent, so refuse it.
        t.setFlightId(normalizeFlightId(t.getFlightId())); // ids read from a CSV file may have any case
        if (!occupySeat(t.getFlightId(), t.getSeatCode(), t.getPassenger().getPassengerId())) return false;
        tickets.put(t.getTicketId(), t);
        // Keep the id counter ahead of loaded ids (if TK1005 was loaded, the next new ticket is TK1006).
        try { ticketCounter = Math.max(ticketCounter, Integer.parseInt(t.getTicketId().substring(2))); }
        catch (RuntimeException ignored) { }
        return true;
    }

    /** Called by TV3 (FileService) when reloading waitlist.csv. */
    public void restoreWaitlist(WaitlistRequest r) { waitlistOf(normalizeFlightId(r.getFlightId())).insert(r); }

    /** TV3 registers here to record into HistoryDoublyLinkedList whenever a new action happens. */
    public void addActionListener(Consumer<BookingAction> l) { listeners.add(l); }

    // ---------------------------------------------------------------- internals

    /** "  vn101 " -> "VN101". Null becomes "" (which no flight has), so lookups simply fail instead of crashing. */
    private static String normalizeFlightId(String flightId) {
        return flightId == null ? "" : flightId.trim().toUpperCase();
    }

    /**
     * Single place that takes a seat: marks it in the SeatMap WITH the passenger id (so Tab 3 can show who sits there)
     * and decrements the Flight's free-seat counter (so Tab 1 shows the right number).
     * The counter is changed only if the SeatMap really accepted the seat, so the two can never drift apart.
     * @return false if the seat does not exist or is already taken
     */
    private boolean occupySeat(String flightId, String seat, String passengerId) {
        if (!getSeatMap(flightId).bookSeat(seat, passengerId)) return false;
        flights.findFlight(flightId).occupySeat();
        return true;
    }

    /** Mirror of occupySeat: frees the seat in the SeatMap and gives it back to the Flight's free-seat counter. */
    private void freeSeat(String flightId, String seat) {
        if (getSeatMap(flightId).releaseSeat(seat)) flights.findFlight(flightId).releaseSeat();
    }

    // Get-or-create helper: a flight's heap is created the first time somebody has to wait.
    private WaitlistMinHeap waitlistOf(String flightId) {
        WaitlistMinHeap h = waitlists.get(flightId);
        if (h == null) { h = new WaitlistMinHeap(); waitlists.put(flightId, h); }
        return h;
    }

    private Ticket newTicket(Passenger p, String flightId, String seat, int seatClass) {
        // Pre-increment: the first ticket created is TK1001.
        return new Ticket("TK" + (++ticketCounter), p, flightId, seat, seatClass);
    }

    private void record(BookingAction a) {
        // Remember the action so it can be undone later.
        undoStack.push(a);
        // Tell the observers (e.g. the history list) that a new action happened.
        for (Consumer<BookingAction> l : listeners) l.accept(a);
    }

    /** A seat just became free -> extract the highest-priority passenger (extractMin) and assign that seat immediately. */
    private Ticket promoteFromWaitlist(String flightId, String freedSeat, BookingAction action) {
        WaitlistMinHeap heap = waitlists.get(flightId);
        // Nobody is waiting on this flight - nothing to do.
        if (heap == null || heap.isEmpty()) return null;
        // extractMin = highest priority (best class, then earliest registration): O(log n).
        WaitlistRequest req = heap.extractMin();
        // The freed seat is taken immediately by the promoted passenger.
        occupySeat(flightId, freedSeat, req.getPassenger().getPassengerId());
        // Create a real ticket for the promoted passenger, keeping the class they asked for.
        Ticket t = newTicket(req.getPassenger(), flightId, freedSeat, req.getSeatClass());
        tickets.put(t.getTicketId(), t);
        // Store both the ticket and the request, so Undo can reverse the promotion.
        action.setPromoted(t, req);
        return t;
    }

    /** Reverts a promotion: revoke the ticket/seat and put the request back on the waitlist with its original score. */
    private void revertPromotion(BookingAction a) {
        Ticket p = a.getPromotedTicket();
        // No promotion happened in this action, nothing to revert.
        if (p == null) return;
        freeSeat(p.getFlightId(), p.getSeatCode());
        tickets.remove(p.getTicketId());
        // Re-insert the SAME request object: its score is unchanged, so it goes back to its original place in the queue.
        waitlistOf(p.getFlightId()).insert(a.getPromotedRequest());
    }

    /** The chosen seat if free; otherwise the first free seat (row 1.., column A..). */
    private String findFreeSeat(Flight f, SeatMap map, String preferred) {
        // A seat was requested: normalise the text (trim + uppercase) and accept it only if it is free.
        if (preferred != null && !preferred.isBlank()) {
            String s = preferred.trim().toUpperCase();
            return map.isAvailable(s) ? s : null;
        }
        // Scan row by row. Seat codes look like 1A, 1B, ... 2A, ... (column letter = 'A' + column index).
        for (int r = 1; r <= f.getRows(); r++) {
            for (int c = 0; c < f.getCols(); c++) {
                // Build the seat code: row number + column letter. Example: r = 3, c = 1 -> "3B".
                String code = r + String.valueOf((char) ('A' + c));
                // The first free seat wins.
                if (map.isAvailable(code)) return code;
            }
        }
        // The flight has no free seat at all.
        return null;
    }
}
