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
    // Global counter: gives every request a unique, increasing registration order (first come, first served).
    private static final AtomicLong SEQ = new AtomicLong(0);
    // Big weight so the seat class always dominates the sequence number (sequence stays below 10^9).
    public static final long CLASS_WEIGHT = 1_000_000_000L;

    private final String requestId;
    private final Passenger passenger;
    private final String flightId;
    private final int seatClass;
    private final long sequence;

    // Normal constructor: takes the next number from the global counter (incrementAndGet is thread-safe).
    public WaitlistRequest(Passenger passenger, String flightId, int seatClass) {
        this(passenger, flightId, seatClass, SEQ.incrementAndGet());
    }

    /** Used when restoring from a CSV file. */
    public WaitlistRequest(Passenger passenger, String flightId, int seatClass, long sequence) {
        this.passenger = passenger;
        this.flightId = flightId;
        this.seatClass = seatClass;
        this.sequence = sequence;
        // The request id comes from the sequence, e.g. "W7". It is unique because the sequence is unique.
        this.requestId = "W" + sequence;
        // Keep the counter ahead of any restored sequence so a new request never reuses an id.
        SEQ.updateAndGet(cur -> Math.max(cur, sequence));
    }

    public String getRequestId() { return requestId; }
    public Passenger getPassenger() { return passenger; }
    public String getFlightId() { return flightId; }
    public int getSeatClass() { return seatClass; }
    public long getSequence() { return sequence; }
    // Priority key for the min-heap: smaller = served first.
    // Example: Business #5 -> 1_000_000_005 beats Economy #1 -> 3_000_000_001.
    public long getScore() { return seatClass * CLASS_WEIGHT + sequence; }

    // One line for waitlist.csv. The sequence is saved too, so the original priority order is restored on reload.
    public String toCsvLine() {
        return String.join(",", requestId, passenger.getPassengerId(), passenger.getName(),
                passenger.getPhone(), flightId, String.valueOf(seatClass), String.valueOf(sequence));
    }

    @Override public String toString() {
        return requestId + " | " + passenger.getName() + " | class " + seatClass + " | score=" + getScore();
    }
}
