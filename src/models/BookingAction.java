package models;

/**
 * Record of one action, used for Undo. Stores the full "previous state" of the action,
 * including any passenger promoted from the waitlist (promotedTicket/promotedRequest),
 * so Undo can restore the exact state.
 */
public class BookingAction {
    public enum Type { BOOK, WAITLIST, RESCHEDULE, CANCEL }

    private final Type type;
    private final String ticketId;
    private String oldFlightId, oldSeat;
    private String newFlightId, newSeat;
    private Ticket ticketSnapshot;           // CANCEL: the cancelled ticket
    private WaitlistRequest waitlistRequest; // WAITLIST: the request just added
    private Ticket promotedTicket;           // ticket created when a waiting passenger was promoted
    private WaitlistRequest promotedRequest; // waitlist request that was extracted
    private final long timestamp = System.currentTimeMillis();

    public BookingAction(Type type, String ticketId) {
        this.type = type;
        this.ticketId = ticketId;
    }

    public BookingAction old(String flightId, String seat) { this.oldFlightId = flightId; this.oldSeat = seat; return this; }
    public BookingAction neu(String flightId, String seat) { this.newFlightId = flightId; this.newSeat = seat; return this; }
    public BookingAction snapshot(Ticket t) { this.ticketSnapshot = t; return this; }
    public BookingAction waitlist(WaitlistRequest r) { this.waitlistRequest = r; return this; }
    public void setPromoted(Ticket t, WaitlistRequest r) { this.promotedTicket = t; this.promotedRequest = r; }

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

    @Override public String toString() {
        return type + " " + ticketId
                + (oldFlightId != null ? " [" + oldFlightId + "/" + oldSeat + "]" : "")
                + (newFlightId != null ? " -> [" + newFlightId + "/" + newSeat + "]" : "")
                + (promotedTicket != null ? " (promoted " + promotedTicket.getPassenger().getName() + ")" : "");
    }
}
