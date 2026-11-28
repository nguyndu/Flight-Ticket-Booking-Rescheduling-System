package models;

/**
 * Flight ticket. Seat class: 1 = Business, 2 = Premium Economy, 3 = Economy.
 * Seat code format: row number + column letter, e.g. "12A".
 */
public class Ticket {
    public enum Status { CONFIRMED, CANCELLED }

    private final String ticketId;
    private final Passenger passenger;
    private String flightId;
    private String seatCode;
    private final int seatClass;
    private Status status = Status.CONFIRMED;

    public Ticket(String ticketId, Passenger passenger, String flightId, String seatCode, int seatClass) {
        this.ticketId = ticketId;
        this.passenger = passenger;
        this.flightId = flightId;
        this.seatCode = seatCode;
        this.seatClass = seatClass;
    }

    public String getTicketId() { return ticketId; }
    public Passenger getPassenger() { return passenger; }
    public String getFlightId() { return flightId; }
    public String getSeatCode() { return seatCode; }
    public int getSeatClass() { return seatClass; }
    public Status getStatus() { return status; }
    public void setFlightId(String flightId) { this.flightId = flightId; }
    public void setSeatCode(String seatCode) { this.seatCode = seatCode; }
    public void setStatus(Status status) { this.status = status; }

    public String getClassName() {
        return switch (seatClass) {
            case 1 -> "Business";
            case 2 -> "Premium Economy";
            default -> "Economy";
        };
    }

    /** One CSV line for FileService (TV3): tickets.csv */
    public String toCsvLine() {
        return String.join(",", ticketId, passenger.getPassengerId(), passenger.getName(),
                passenger.getPhone(), flightId, seatCode, String.valueOf(seatClass), status.name());
    }

    @Override public String toString() {
        return ticketId + " | " + passenger.getName() + " | " + flightId + " | " + seatCode + " | " + getClassName();
    }
}
