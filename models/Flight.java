package models;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

public class Flight {
    private static final DateTimeFormatter COMPACT_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmm");
    private static final DateTimeFormatter DISPLAY_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final String flightId;
    private final Airport origin;       
    private final Airport destination;   
    private final long departureTime;    
    private final int durationMinutes;  
    private double basePrice;            

    private final int rows;              
    private final int cols;              
    private final int totalSeats;
    private int availableSeats;

    public Flight(String flightId, Airport origin, Airport destination,
                  long departureTime, int durationMinutes, double basePrice,
                  int rows, int cols) {
        this.flightId = flightId.toUpperCase().trim();
        this.origin = origin;
        this.destination = destination;
        this.departureTime = departureTime;
        this.durationMinutes = durationMinutes;
        this.basePrice = basePrice;
        this.rows = rows;
        this.cols = cols;
        this.totalSeats = rows * cols;
        this.availableSeats = this.totalSeats;
    }

    public Flight(String flightId, Airport origin, Airport destination,
                  long departureTime, int durationMinutes, double basePrice) {
        this(flightId, origin, destination, departureTime, durationMinutes, basePrice, 10, 6);
    }


    public static LocalDateTime parseTimestamp(long timestamp) {
        return LocalDateTime.parse(String.valueOf(timestamp), COMPACT_FMT);
    }

    public static String formatTimestamp(long timestamp) {
        return parseTimestamp(timestamp).format(DISPLAY_FMT);
    }

    public long getArrivalTime() {
        LocalDateTime arrival = parseTimestamp(this.departureTime).plusMinutes(this.durationMinutes);
        return Long.parseLong(arrival.format(COMPACT_FMT));
    }

    public long getLayoverMinutesTo(Flight nextFlight) {
        LocalDateTime arrival = parseTimestamp(this.getArrivalTime());
        LocalDateTime nextDeparture = parseTimestamp(nextFlight.getDepartureTime());
        return ChronoUnit.MINUTES.between(arrival, nextDeparture);
    }

    public boolean canConnectTo(Flight nextFlight, int minLayoverMinutes) {
        if (!this.destination.equals(nextFlight.getOrigin())) {
            return false;
        }
        return getLayoverMinutesTo(nextFlight) >= minLayoverMinutes;
    }


    public boolean hasAvailableSeat() {
        return availableSeats > 0;
    }

    public boolean occupySeat() {
        if (availableSeats > 0) {
            availableSeats--;
            return true;
        }
        return false;
    }

    public void releaseSeat() {
        if (availableSeats < totalSeats) {
            availableSeats++;
        }
    }


    public String getFlightId() { return flightId; }
    public Airport getOrigin() { return origin; }
    public Airport getDestination() { return destination; }
    public long getDepartureTime() { return departureTime; }
    public int getDurationMinutes() { return durationMinutes; }
    public double getBasePrice() { return basePrice; }
    public void setBasePrice(double basePrice) { this.basePrice = basePrice; }
    public int getRows() { return rows; }
    public int getCols() { return cols; }
    public int getTotalSeats() { return totalSeats; }
    public int getAvailableSeats() { return availableSeats; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Flight)) return false;
        Flight flight = (Flight) o;
        return Objects.equals(flightId, flight.flightId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(flightId);
    }

    @Override
    public String toString() {
        return String.format("[%s] %s -> %s | From: %s | To: %s (%dp) | Price: %,.0f VND | Available Seats: %d/%d",
                flightId, origin.getCode(), destination.getCode(),
                formatTimestamp(departureTime), formatTimestamp(getArrivalTime()),
                durationMinutes, basePrice, availableSeats, totalSeats);
    }
}