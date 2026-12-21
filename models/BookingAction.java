package models;

/**
 * Record of one action, used for Undo. Stores the full "previous state" of the action,
 * including any passenger promoted from the waitlist (promotedTicket/promotedRequest),
 * so Undo can restore the exact state.
 */
public class BookingAction {
    // BOOK = ticket created, WAITLIST = passenger queued, RESCHEDULE = ticket moved, CANCEL = ticket removed.
    public enum Type { BOOK, WAITLIST, RESCHEDULE, CANCEL }

    private final Type type;
    private final String ticketId;
    // Id of the passenger who performed / is affected by this action. TV3's action listener uses it to append
    // the action to the right passenger's HistoryDoublyLinkedList without looking the passenger up from the ticket.
    private String passengerId;
    // State BEFORE the action (this is what Undo restores).
    private String oldFlightId, oldSeat;
    // State AFTER the action.
    private String newFlightId, newSeat;
    private Ticket ticketSnapshot;           // CANCEL: the cancelled ticket
    private WaitlistRequest waitlistRequest; // WAITLIST: the request just added
    private Ticket promotedTicket;           // ticket created when a waiting passenger was promoted
    private WaitlistRequest promotedRequest; // waitlist request that was extracted
    // When the action happened (useful for display / debugging).
    private final long timestamp = System.currentTimeMillis();

    // Only the type and the ticket id are required; the other fields are filled through the fluent setters when relevant.
    public BookingAction(Type type, String ticketId) {
        this.type = type;
        this.ticketId = ticketId;
    }

    // Fluent setters so the service can build an action in one expression:
    // new BookingAction(...).old(..).neu(..)   ('neu' = 'new', which is a reserved word in Java).
    public BookingAction old(String flightId, String seat) { this.oldFlightId = flightId; this.oldSeat = seat; return this; }
    public BookingAction neu(String flightId, String seat) { this.newFlightId = flightId; this.newSeat = seat; return this; }
    public BookingAction snapshot(Ticket t) { this.ticketSnapshot = t; return this; }
    public BookingAction waitlist(WaitlistRequest r) { this.waitlistRequest = r; return this; }
    // Called when a waiting passenger is promoted. We keep BOTH the new ticket and the request taken from the heap,
    // because Undo needs both to reverse the promotion.
    public void setPromoted(Ticket t, WaitlistRequest r) { this.promotedTicket = t; this.promotedRequest = r; }

    // Chainable setter (returns this) so it can be used inside the fluent expression that builds an action:
    // new BookingAction(...).old(..).neu(..).setPassengerId(id)
    public BookingAction setPassengerId(String passengerId) { this.passengerId = passengerId; return this; }
    public String getPassengerId() { return passengerId; }

    public Type getType() { return type; }
    public String getTicketId() { return ticketId; }
    public String getOldFlightId() { return oldFlightId; }
    public String getOldSeat() { return oldSeat; }
    public String getNewFlightId() { return newFlightId; }
    public String getNewSeat() { return newSeat; }
    public Ticket getTicketSnapshot() { return ticketSnapshot; }
    public WaitlistRequest getWaitlistRequest() { return waitlistRequest; }
    public Ticket getPromotedTicket() { return promotedTicket; }
    public WaitlistRequest getPromotedRequest() { return promotedRequest; }
    public long getTimestamp() { return timestamp; }

    // Human-readable summary, shown in the 'Undone: ...' message.
    @Override public String toString() {
        return type + " " + ticketId
                + (oldFlightId != null ? " [" + oldFlightId + "/" + oldSeat + "]" : "")
                + (newFlightId != null ? " -> [" + newFlightId + "/" + newSeat + "]" : "")
                + (promotedTicket != null ? " (promoted " + promotedTicket.getPassenger().getName() + ")" : "");
    }
}
