package models;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Waitlist request.
 * Score = (seat class x 10^9) + registration sequence number. A smaller score has higher priority.
 *
 * Note: the REGISTRATION SEQUENCE NUMBER (increasing, always < 10^9) is used instead of
 * System.currentTimeMillis(), because millis (~1.7 x 10^12) exceed 10^9 and would
 * break the priority of the seat class.
 */
public class WaitlistRequest {
    private static final AtomicLong SEQ = new AtomicLong(0);
    public static final long CLASS_WEIGHT = 1_000_000_000L;

    private final String requestId;
    private final Passenger passenger;
    private final String flightId;
    private final int seatClass;
    private final long sequence;

    public WaitlistRequest(Passenger passenger, String flightId, int seatClass) {
        this(passenger, flightId, seatClass, SEQ.incrementAndGet());
    }

    /** Used when restoring from a CSV file. */
    public WaitlistRequest(Passenger passenger, String flightId, int seatClass, long sequence) {
        this.passenger = passenger;
        this.flightId = flightId;
        this.seatClass = seatClass;
        this.sequence = sequence;
        this.requestId = "W" + sequence;
        SEQ.updateAndGet(cur -> Math.max(cur, sequence));
    }

    public String getRequestId() { return requestId; }
    public Passenger getPassenger() { return passenger; }
    public String getFlightId() { return flightId; }
    public int getSeatClass() { return seatClass; }
    public long getSequence() { return sequence; }
    public long getScore() { return seatClass * CLASS_WEIGHT + sequence; }

    public String toCsvLine() {
        return String.join(",", requestId, passenger.getPassengerId(), passenger.getName(),
                passenger.getPhone(), flightId, String.valueOf(seatClass), String.valueOf(sequence));
    }

    @Override public String toString() {
        return requestId + " | " + passenger.getName() + " | class " + seatClass + " | score=" + getScore();
    }
}
