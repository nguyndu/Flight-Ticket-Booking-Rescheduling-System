package services;

import dsa.FlightAVLTree;
import dsa.FlightGraph;
import models.Airport;
import models.Flight;
import utils.DataGenerator;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class FlightService {
    public static final int MIN_LAYOVER_MINUTES = 60;

    private final Map<String, Airport> airports;
    private final FlightAVLTree flightTree;
    private final FlightGraph flightGraph;

    public FlightService() {
        this.airports = DataGenerator.createSampleAirports();
        this.flightTree = new FlightAVLTree();
        this.flightGraph = new FlightGraph();
    }

    public void loadDemoFlights() {
        flightTree.clear();
        flightGraph.clear();
        for (Flight f : DataGenerator.loadDemoData()) {
            addFlight(f);
        }
    }

    public void addFlight(Flight flight) {
        if (flight != null && flightTree.insert(flight)) {
            flightGraph.addFlight(flight);
        }
    }

    public boolean removeFlight(String flightId) {
        Flight existing = flightTree.searchById(flightId);
        if (existing == null) {
            return false;
        }
        flightTree.delete(existing.getFlightId());
        flightGraph.removeFlight(existing);
        return true;
    }

    public List<Flight> getAllFlights() {
        return flightTree.getAllFlights();
    }

    public Flight getFlightById(String flightId) {
        return findFlightById(flightId);
    }

    public Map<String, Airport> getAirports() {
        return airports;
    }

    public Flight findFlightById(String flightId) {
        return flightTree.searchById(flightId);
    }

    public List<Flight> findFlightsByTimeRange(long startTime, long endTime) {
        return flightTree.searchByTimeRange(startTime, endTime);
    }

    public List<Flight> findFlightsByTimeRange(String originCode, String destCode, long startTime, long endTime) {
        List<Flight> inRange = flightTree.searchByTimeRange(startTime, endTime);
        List<Flight> result = new ArrayList<>();

        boolean anyOrigin = isWildcard(originCode);
        boolean anyDest = isWildcard(destCode);

        for (Flight f : inRange) {
            boolean matchOrigin = anyOrigin || f.getOrigin().getCode().equalsIgnoreCase(originCode.trim());
            boolean matchDest = anyDest || f.getDestination().getCode().equalsIgnoreCase(destCode.trim());
            if (matchOrigin && matchDest) {
                result.add(f);
            }
        }
        return result;
    }

    public List<Flight> findCheapestConnectingRoute(String originCode, String destCode) {
        return flightGraph.findCheapestRoute(originCode, destCode, MIN_LAYOVER_MINUTES);
    }

    public List<Flight> findFastestConnectingRoute(String originCode, String destCode) {
        return flightGraph.findFastestRoute(originCode, destCode, MIN_LAYOVER_MINUTES);
    }

    public List<List<Flight>> findFewestStopsRoutes(String originCode, String destCode, int maxStops) {
        return flightGraph.findFewestStopsRoutes(originCode, destCode, maxStops, MIN_LAYOVER_MINUTES);
    }

    public FlightAVLTree getFlightTree() {
        return flightTree;
    }

    public FlightGraph getFlightGraph() {
        return flightGraph;
    }

    private static boolean isWildcard(String code) {
        return code == null || code.isBlank() || code.trim().equalsIgnoreCase("ALL");
    }
}