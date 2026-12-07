import benchmark.FlightBenchmark;
import dsa.FlightAVLTree;
import dsa.FlightGraph;
import models.Airport;
import models.Flight;
import services.FlightService;
import utils.DataGenerator;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

public class FlightRouteTest {
    static int pass = 0, fail = 0;

    static void check(String name, boolean cond) {
        if (cond) pass++; else fail++;
        System.out.println((cond ? "PASS  " : "FAIL  ") + name);
    }
    
    public static void main(String[] args) {
        FlightAVLTree avl = new FlightAVLTree();
        Map<String, Airport> ap = DataGenerator.createSampleAirports();
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyyMMddHHmm");
        LocalDateTime base = LocalDateTime.of(2026, 11, 25, 0, 0);
        for (int i = 1; i <= 1000; i++) {
            long dep = Long.parseLong(base.plusMinutes(i * 10L).format(fmt));
            avl.insert(new Flight(String.format("SQ%04d", i), ap.get("SGN"), ap.get("HAN"), dep, 120, 1_500_000));
        }
        check("AVL: 1000 ascending inserts stored cleanly", avl.size() == 1000);
        check("AVL: tree stays strictly balanced after ascending inserts", avl.isBalanced());
        check("AVL: height <= 15 for N=1000 (actual=" + avl.getHeight() + ")", avl.getHeight() <= 15);
        check("AVL: rotations performed (" + avl.getRotationCount() + ")", avl.getRotationCount() > 0);
        check("AVL: duplicate flightId rejected", !avl.insert(avl.searchById("SQ0500")));
        check("AVL: searchById finds flight case-insensitively",
                avl.searchById("sq0500") != null && avl.searchById("sq0500").getFlightId().equals("SQ0500"));
        check("AVL: searchById returns null for unknown ID", avl.searchById("UNKNOWN") == null);
        long rStart = Long.parseLong(base.plusMinutes(1000).format(fmt));
        long rEnd = Long.parseLong(base.plusMinutes(2000).format(fmt));
        List<Flight> rangeRes = avl.searchByTimeRange(rStart, rEnd);
        boolean sorted = true;
        for (int i = 1; i < rangeRes.size(); i++) {
            if (rangeRes.get(i - 1).getDepartureTime() > rangeRes.get(i).getDepartureTime()) {
                sorted = false;
            }
        }
        check("AVL: range search returns exact 101 flights sorted chronologically", rangeRes.size() == 101 && sorted);
        for (int i = 1; i <= 300; i++) {
            avl.delete(String.format("SQ%04d", i * 3));
        }
        check("AVL: delete 300 nodes keeps size=700 & balanced",
                avl.size() == 700 && avl.isBalanced() && avl.searchById("SQ0003") == null);
        FlightService fs = new FlightService();
        fs.loadDemoFlights();
        check("FlightService: 15 demo flights loaded into AVL & Graph",
                fs.getAllFlights().size() == 15 && fs.getFlightGraph().getFlightCount() == 15);
        check("FlightService: findFlightById and getFlightById match",
                fs.findFlightById("VN101") != null && fs.findFlightById("VN101") == fs.getFlightById("vn101"));
        List<Flight> sgnHanRange = fs.findFlightsByTimeRange("SGN", "HAN", 202611250800L, 202611251400L);
        check("AVL Range Search SGN->HAN [08:00..14:00] returns VN101, VN102, VJ103",
                sgnHanRange.size() == 3
                        && sgnHanRange.get(0).getFlightId().equals("VN101")
                        && sgnHanRange.get(1).getFlightId().equals("VN102")
                        && sgnHanRange.get(2).getFlightId().equals("VJ103"));
        Flight vn301 = fs.findFlightById("VN301");
        Flight vn401 = fs.findFlightById("VN401");
        Flight qh402 = fs.findFlightById("QH402");
        check("Layover: VN301 -> VN401 (30m) rejected", !vn301.canConnectTo(vn401, 60));
        check("Layover: VN301 -> QH402 (85m) accepted", vn301.canConnectTo(qh402, 60));
        List<Flight> cheapestPqcHan = fs.findCheapestConnectingRoute("PQC", "HAN");
        check("Dijkstra cheapest PQC->HAN = [VJ502, VJ403] (1,750,000 VND)",
                cheapestPqcHan.size() == 2
                        && cheapestPqcHan.get(0).getFlightId().equals("VJ502")
                        && cheapestPqcHan.get(1).getFlightId().equals("VJ403")
                        && FlightGraph.calculateTotalPrice(cheapestPqcHan) == 1_750_000.0);
        List<Flight> fastestPqcHan = fs.findFastestConnectingRoute("PQC", "HAN");
        check("Dijkstra fastest PQC->HAN = [VN501, VN102] (360 min total)",
                fastestPqcHan.size() == 2
                        && fastestPqcHan.get(0).getFlightId().equals("VN501")
                        && fastestPqcHan.get(1).getFlightId().equals("VN102")
                        && FlightGraph.calculateTotalDurationMinutes(fastestPqcHan) == 360L);
        List<List<Flight>> bfsPqcHan = fs.findFewestStopsRoutes("PQC", "HAN", 2);
        boolean allValidLayover = bfsPqcHan.size() == 4;
        for (List<Flight> route : bfsPqcHan) {
            if (route.size() != 2 || !route.get(0).canConnectTo(route.get(1), 60)) {
                allValidLayover = false;
            }
        }
        check("BFS fewest stops PQC->HAN finds 4 valid 1-stop routes (excludes <60m traps)", allValidLayover);
        List<Flight> cheapestSgnHan = fs.findCheapestConnectingRoute("SGN", "HAN");
        check("Dijkstra cheapest SGN->HAN picks direct VJ103 (1,450,000 VND)",
                cheapestSgnHan.size() == 1 && cheapestSgnHan.get(0).getFlightId().equals("VJ103"));

        check("Edge cases: same airport / unknown airport return empty route",
                fs.findCheapestConnectingRoute("SGN", "SGN").isEmpty()
                        && fs.findCheapestConnectingRoute("XXX", "HAN").isEmpty()
                        && fs.findFewestStopsRoutes("HAN", "PQC", 2).isEmpty());
        fs.removeFlight("VJ502");
        List<Flight> newCheapestPqcHan = fs.findCheapestConnectingRoute("PQC", "HAN");
        check("Remove VJ502 -> next cheapest PQC->HAN becomes [VN501, VJ103] (2,250,000 VND)",
                newCheapestPqcHan.size() == 2
                        && newCheapestPqcHan.get(0).getFlightId().equals("VN501")
                        && newCheapestPqcHan.get(1).getFlightId().equals("VJ103")
                        && FlightGraph.calculateTotalPrice(newCheapestPqcHan) == 2_250_000.0);
        List<String[]> benchRows = FlightBenchmark.run(1000);
        check("FlightBenchmark returns 3 measurement rows", benchRows.size() == 3);
        System.out.println("\nResult: " + pass + " PASS, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }
}