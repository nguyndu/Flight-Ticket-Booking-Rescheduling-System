package models;
public class Flight {
    private final String flightId; private final Airport origin, destination;
    private final long departureTime; private final int durationMinutes; private final double basePrice;
    private final int rows, cols;
    public Flight(String id, Airport o, Airport d, long dep, int dur, double price, int rows, int cols) {
        this.flightId = id; origin = o; destination = d; departureTime = dep; durationMinutes = dur; basePrice = price;
        this.rows = rows; this.cols = cols;
    }
    public String getFlightId() { return flightId; }
    public Airport getOrigin() { return origin; }
    public Airport getDestination() { return destination; }
    public long getDepartureTime() { return departureTime; }
    public int getDurationMinutes() { return durationMinutes; }
    public double getBasePrice() { return basePrice; }
    public int getRows() { return rows; }
    public int getCols() { return cols; }
    @Override public String toString() { return flightId + " " + origin + "->" + destination; }
}
