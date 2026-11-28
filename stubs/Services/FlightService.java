package services;
import models.*;
import java.util.*;
public class FlightService {
    private final List<Flight> flights = new ArrayList<>();
    public FlightService() {
        Airport sgn = new Airport("SGN", "Tan Son Nhat", "HCMC"), han = new Airport("HAN", "Noi Bai", "Ha Noi"),
                dad = new Airport("DAD", "Da Nang", "Da Nang");
        flights.add(new Flight("VN101", sgn, han, 202611250800L, 130, 1500000, 2, 3));
        flights.add(new Flight("VN102", sgn, han, 202611250900L, 130, 1600000, 2, 3));
        flights.add(new Flight("VN201", sgn, han, 202611251000L, 130, 1400000, 10, 6));
        flights.add(new Flight("VN301", sgn, dad, 202611251100L, 80, 900000, 10, 6));
    }
    public List<Flight> getAllFlights() { return new ArrayList<>(flights); }
    public Flight getFlightById(String id) { for (Flight f : flights) if (f.getFlightId().equals(id)) return f; return null; }
}
