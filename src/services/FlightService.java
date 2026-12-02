package services;

import models.Airport;
import models.Flight;
import utils.DataGenerator;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class FlightService {
    public static final int MIN_LAYOVER_MINUTES = 60;

    private final Map<String, Airport> airports;
    private final List<Flight> flightList;

    public FlightService() {
        this.airports = DataGenerator.createSampleAirports();
        this.flightList = new ArrayList<>();
    }

    public void loadDemoFlights() {
        flightList.clear();
        for (Flight f : DataGenerator.loadDemoData()) {
            addFlight(f);
        }
    }

    public void addFlight(Flight flight) {
        if (flight != null && findFlightById(flight.getFlightId()) == null) {
            flightList.add(flight);
        }
    }

    public boolean removeFlight(String flightId) {
        return flightList.removeIf(f -> f.getFlightId().equalsIgnoreCase(flightId));
    }

    public List<Flight> getAllFlights() {
        return new ArrayList<>(flightList);
    }

    public Flight getFlightById(String flightId) {
        return findFlightById(flightId);
    }

    public Map<String, Airport> getAirports() {
        return airports;
    }

    public Flight findFlightById(String flightId) {
        if (flightId == null) return null;
        for (Flight f : flightList) {
            if (f.getFlightId().equalsIgnoreCase(flightId.trim())) {
                return f;
            }
        }
        return null;
    }

    public List<Flight> findFlightsByTimeRange(String originCode, String destCode, long startTime, long endTime) {
        List<Flight> result = new ArrayList<>();
        for (Flight f : flightList) {
            boolean matchRoute = f.getOrigin().getCode().equalsIgnoreCase(originCode)
                    && f.getDestination().getCode().equalsIgnoreCase(destCode);
            boolean matchTime = f.getDepartureTime() >= startTime
                    && f.getDepartureTime() <= endTime;
            if (matchRoute && matchTime) {
                result.add(f);
            }
        }
        return result;
    }

    public List<Flight> findCheapestConnectingRoute(String originCode, String destCode) {
        return new ArrayList<>();
    }

    public List<List<Flight>> findFewestStopsRoutes(String originCode, String destCode, int maxStops) {
        return new ArrayList<>();
    }
}