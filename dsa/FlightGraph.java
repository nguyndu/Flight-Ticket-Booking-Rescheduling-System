package dsa;

import models.Flight;

import java.time.temporal.ChronoUnit;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Queue;

public class FlightGraph {

    private final CustomHashMap<String, List<Flight>> adjList = new CustomHashMap<>();
    private int edgeCount;

    public void addFlight(Flight flight) {
        if (flight == null) {
            return;
        }
        String origin = norm(flight.getOrigin().getCode());
        String dest = norm(flight.getDestination().getCode());

        List<Flight> outgoing = adjList.get(origin);
        if (outgoing == null) {
            outgoing = new ArrayList<>();
            adjList.put(origin, outgoing);
        }
        if (!adjList.containsKey(dest)) {
            adjList.put(dest, new ArrayList<>());
        }

        for (Flight existing : outgoing) {
            if (existing.getFlightId().equalsIgnoreCase(flight.getFlightId())) {
                return;
            }
        }
        outgoing.add(flight);
        edgeCount++;
    }

    public boolean removeFlight(Flight flight) {
        if (flight == null) {
            return false;
        }
        List<Flight> outgoing = adjList.get(norm(flight.getOrigin().getCode()));
        if (outgoing == null) {
            return false;
        }
        boolean removed = outgoing.removeIf(f -> f.getFlightId().equalsIgnoreCase(flight.getFlightId()));
        if (removed) {
            edgeCount--;
        }
        return removed;
    }

    public List<Flight> getOutgoingFlights(String airportCode) {
        List<Flight> outgoing = adjList.get(norm(airportCode));
        return outgoing == null ? new ArrayList<>() : new ArrayList<>(outgoing);
    }

    public void clear() {
        adjList.clear();
        edgeCount = 0;
    }

    public int getAirportCount() {
        return adjList.size();
    }

    public int getFlightCount() {
        return edgeCount;
    }

    public List<List<Flight>> findFewestStopsRoutes(String originCode, String destCode, int maxStops, int minLayoverMinutes) {
        List<List<Flight>> results = new ArrayList<>();
        String origin = norm(originCode);
        String dest = norm(destCode);
        if (origin.isEmpty() || dest.isEmpty() || origin.equals(dest) || maxStops < 0) {
            return results;
        }

        int maxLegs = maxStops + 1;
        Queue<List<Flight>> queue = new ArrayDeque<>();

        for (Flight first : getOutgoingFlights(origin)) {
            List<Flight> path = new ArrayList<>();
            path.add(first);
            queue.add(path);
        }

        int foundLegCount = -1;

        while (!queue.isEmpty()) {
            List<Flight> currentPath = queue.poll();
            int currentLegs = currentPath.size();

            if (foundLegCount != -1 && currentLegs > foundLegCount) {
                break;
            }

            Flight lastFlight = currentPath.get(currentLegs - 1);
            String currentAirport = norm(lastFlight.getDestination().getCode());

            if (currentAirport.equals(dest)) {
                foundLegCount = currentLegs;
                results.add(currentPath);
                continue;
            }

            if (currentLegs >= maxLegs) {
                continue;
            }

            for (Flight next : getOutgoingFlights(currentAirport)) {
                if (!lastFlight.canConnectTo(next, minLayoverMinutes)) {
                    continue;
                }
                String nextDest = norm(next.getDestination().getCode());
                if (hasVisitedAirport(currentPath, origin, nextDest)) {
                    continue;
                }
                List<Flight> nextPath = new ArrayList<>(currentPath);
                nextPath.add(next);
                queue.add(nextPath);
            }
        }

        return results;
    }

    public List<Flight> findCheapestRoute(String originCode, String destCode, int minLayoverMinutes) {
        String origin = norm(originCode);
        String dest = norm(destCode);
        if (origin.isEmpty() || dest.isEmpty() || origin.equals(dest)) {
            return new ArrayList<>();
        }

        StateMinHeap pq = new StateMinHeap();
        CustomHashMap<String, Long> earliestArrival = new CustomHashMap<>();

        for (Flight first : getOutgoingFlights(origin)) {
            List<Flight> path = new ArrayList<>();
            path.add(first);
            pq.insert(new RouteState(
                    norm(first.getDestination().getCode()),
                    first.getDepartureTime(),
                    first.getArrivalTime(),
                    first.getBasePrice(),
                    path
            ));
        }

        while (!pq.isEmpty()) {
            RouteState curr = pq.extractMin();
            if (curr.airport.equals(dest)) {
                return curr.path;
            }

            Long bestArr = earliestArrival.get(curr.airport);
            if (bestArr != null && bestArr <= curr.arrivalTime) {
                continue;
            }
            earliestArrival.put(curr.airport, curr.arrivalTime);

            Flight lastFlight = curr.path.get(curr.path.size() - 1);
            for (Flight next : getOutgoingFlights(curr.airport)) {
                if (!lastFlight.canConnectTo(next, minLayoverMinutes)) {
                    continue;
                }
                String nextDest = norm(next.getDestination().getCode());
                if (hasVisitedAirport(curr.path, origin, nextDest)) {
                    continue;
                }
                List<Flight> nextPath = new ArrayList<>(curr.path);
                nextPath.add(next);
                pq.insert(new RouteState(
                        nextDest,
                        curr.firstDepartureTime,
                        next.getArrivalTime(),
                        curr.metric + next.getBasePrice(),
                        nextPath
                ));
            }
        }

        return new ArrayList<>();
    }

    public List<Flight> findFastestRoute(String originCode, String destCode, int minLayoverMinutes) {
        String origin = norm(originCode);
        String dest = norm(destCode);
        if (origin.isEmpty() || dest.isEmpty() || origin.equals(dest)) {
            return new ArrayList<>();
        }

        StateMinHeap pq = new StateMinHeap();
        CustomHashMap<String, List<long[]>> frontiers = new CustomHashMap<>();

        for (Flight first : getOutgoingFlights(origin)) {
            List<Flight> path = new ArrayList<>();
            path.add(first);
            pq.insert(new RouteState(
                    norm(first.getDestination().getCode()),
                    first.getDepartureTime(),
                    first.getArrivalTime(),
                    first.getDurationMinutes(),
                    path
            ));
        }

        while (!pq.isEmpty()) {
            RouteState curr = pq.extractMin();
            if (curr.airport.equals(dest)) {
                return curr.path;
            }

            List<long[]> frontier = frontiers.get(curr.airport);
            if (frontier == null) {
                frontier = new ArrayList<>();
                frontiers.put(curr.airport, frontier);
            }
            if (isDominatedDuration(frontier, curr.firstDepartureTime, curr.arrivalTime)) {
                continue;
            }
            frontier.add(new long[]{curr.firstDepartureTime, curr.arrivalTime});

            Flight lastFlight = curr.path.get(curr.path.size() - 1);
            for (Flight next : getOutgoingFlights(curr.airport)) {
                if (!lastFlight.canConnectTo(next, minLayoverMinutes)) {
                    continue;
                }
                String nextDest = norm(next.getDestination().getCode());
                if (hasVisitedAirport(curr.path, origin, nextDest)) {
                    continue;
                }
                List<Flight> nextPath = new ArrayList<>(curr.path);
                nextPath.add(next);
                long totalMinutes = ChronoUnit.MINUTES.between(
                        Flight.parseTimestamp(curr.firstDepartureTime),
                        Flight.parseTimestamp(next.getArrivalTime())
                );
                pq.insert(new RouteState(
                        nextDest,
                        curr.firstDepartureTime,
                        next.getArrivalTime(),
                        totalMinutes,
                        nextPath
                ));
            }
        }

        return new ArrayList<>();
    }

    public static double calculateTotalPrice(List<Flight> route) {
        double total = 0;
        for (Flight f : route) {
            total += f.getBasePrice();
        }
        return total;
    }

    public static long calculateTotalDurationMinutes(List<Flight> route) {
        if (route == null || route.isEmpty()) {
            return 0;
        }
        Flight first = route.get(0);
        Flight last = route.get(route.size() - 1);
        return ChronoUnit.MINUTES.between(
                Flight.parseTimestamp(first.getDepartureTime()),
                Flight.parseTimestamp(last.getArrivalTime())
        );
    }

    public static String formatRouteCodes(List<Flight> route) {
        if (route == null || route.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < route.size(); i++) {
            if (i > 0) sb.append(" -> ");
            sb.append(route.get(i).getFlightId());
        }
        return sb.toString();
    }

    public static String formatRoutePath(List<Flight> route) {
        if (route == null || route.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(route.get(0).getOrigin().getCode());
        for (Flight f : route) {
            sb.append(" -> ").append(f.getDestination().getCode());
        }
        return sb.toString();
    }

    private static String norm(String code) {
        return code == null ? "" : code.trim().toUpperCase();
    }

    private static boolean hasVisitedAirport(List<Flight> path, String origin, String candidate) {
        if (origin.equals(candidate)) {
            return true;
        }
        for (Flight f : path) {
            if (norm(f.getDestination().getCode()).equals(candidate)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isDominatedDuration(List<long[]> frontier, long dep, long arr) {
        for (long[] s : frontier) {
            if (s[0] >= dep && s[1] <= arr) {
                return true;
            }
        }
        return false;
    }

    private static class RouteState {
        final String airport;
        final long firstDepartureTime;
        final long arrivalTime;
        final double metric;
        final List<Flight> path;

        RouteState(String airport, long firstDepartureTime, long arrivalTime,
                   double metric, List<Flight> path) {
            this.airport = airport;
            this.firstDepartureTime = firstDepartureTime;
            this.arrivalTime = arrivalTime;
            this.metric = metric;
            this.path = path;
        }
    }

    private static class StateMinHeap {
        private RouteState[] data = new RouteState[16];
        private int size;

        void insert(RouteState state) {
            if (size == data.length) {
                data = Arrays.copyOf(data, size * 2);
            }
            data[size] = state;
            siftUp(size++);
        }

        RouteState extractMin() {
            if (size == 0) {
                return null;
            }
            RouteState min = data[0];
            data[0] = data[--size];
            data[size] = null;
            if (size > 0) {
                siftDown(0);
            }
            return min;
        }

        boolean isEmpty() {
            return size == 0;
        }

        private boolean less(RouteState a, RouteState b) {
            if (a.metric != b.metric) {
                return a.metric < b.metric;
            }
            if (a.arrivalTime != b.arrivalTime) {
                return a.arrivalTime < b.arrivalTime;
            }
            return a.path.size() < b.path.size();
        }

        private void siftUp(int i) {
            while (i > 0) {
                int p = (i - 1) / 2;
                if (!less(data[i], data[p])) {
                    break;
                }
                swap(i, p);
                i = p;
            }
        }

        private void siftDown(int i) {
            while (true) {
                int l = 2 * i + 1, r = l + 1, m = i;
                if (l < size && less(data[l], data[m])) m = l;
                if (r < size && less(data[r], data[m])) m = r;
                if (m == i) {
                    return;
                }
                swap(i, m);
                i = m;
            }
        }

        private void swap(int a, int b) {
            RouteState tmp = data[a];
            data[a] = data[b];
            data[b] = tmp;
        }
    }
}
