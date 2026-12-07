package benchmark;

import dsa.FlightAVLTree;
import models.Flight;
import utils.DataGenerator;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class FlightBenchmark {
    private static final int ID_QUERIES = 1000;
    private static final int RANGE_QUERIES = 200;
    private static final DateTimeFormatter COMPACT_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmm");
    private static volatile long sink; // prevents JIT dead-code elimination

    public static List<String[]> run(int n) {
        List<String[]> rows = new ArrayList<>();
        List<Flight> dataset = DataGenerator.generateRandomFlights(n);
        Random rnd = new Random(42);
        int qId = Math.min(ID_QUERIES, n);
        int qRange = Math.min(RANGE_QUERIES, n);

        long t0 = System.nanoTime();
        FlightAVLTree tree = new FlightAVLTree();
        for (Flight f : dataset) {
            tree.insert(f);
        }
        long avlBuild = System.nanoTime() - t0;

        t0 = System.nanoTime();
        List<Flight> list = new ArrayList<>(n);
        for (Flight f : dataset) {
            list.add(f);
        }
        long listBuild = System.nanoTime() - t0;
        rows.add(row("Build " + n + " flights (AVL/List)", avlBuild, listBuild));

        String[] queryIds = new String[qId];
        for (int i = 0; i < qId; i++) {
            queryIds[i] = dataset.get(rnd.nextInt(n)).getFlightId();
        }

        t0 = System.nanoTime();
        for (String id : queryIds) {
            Flight f = tree.searchById(id);
            if (f != null) sink += f.getDurationMinutes();
        }
        long avlIdTime = System.nanoTime() - t0;

        t0 = System.nanoTime();
        for (String id : queryIds) {
            for (Flight f : list) {
                if (f.getFlightId().equalsIgnoreCase(id)) {
                    sink += f.getDurationMinutes();
                    break;
                }
            }
        }
        long listIdTime = System.nanoTime() - t0;
        rows.add(row("Search " + qId + " flights by ID", avlIdTime, listIdTime));

        LocalDateTime baseDate = LocalDateTime.of(2026, 11, 25, 0, 0);
        long[] starts = new long[qRange];
        long[] ends = new long[qRange];
        for (int i = 0; i < qRange; i++) {
            int offsetMinutes = rnd.nextInt(42_840);
            LocalDateTime s = baseDate.plusMinutes(offsetMinutes);
            LocalDateTime e = s.plusMinutes(360);
            starts[i] = Long.parseLong(s.format(COMPACT_FMT));
            ends[i] = Long.parseLong(e.format(COMPACT_FMT));
        }

        t0 = System.nanoTime();
        for (int i = 0; i < qRange; i++) {
            sink += tree.searchByTimeRange(starts[i], ends[i]).size();
        }
        long avlRangeTime = System.nanoTime() - t0;

        t0 = System.nanoTime();
        for (int i = 0; i < qRange; i++) {
            long s = starts[i], e = ends[i];
            int count = 0;
            for (Flight f : list) {
                long dep = f.getDepartureTime();
                if (dep >= s && dep <= e) {
                    count++;
                }
            }
            sink += count;
        }
        long listRangeTime = System.nanoTime() - t0;
        rows.add(row("Range search x" + qRange + " (6h window)", avlRangeTime, listRangeTime));

        return rows;
    }

    private static String[] row(String name, long customNs, long baseNs) {
        double speed = customNs == 0 ? 0 : (double) baseNs / customNs;
        return new String[]{
                name,
                String.format("%.3f", customNs / 1e6),
                String.format("%.3f", baseNs / 1e6),
                String.format("%.1fx", speed)
        };
    }

    public static void main(String[] args) {
        run(1000);
        for (int n : new int[]{1000, 10000, 50000}) {
            System.out.println("=== N = " + n + " ===");
            System.out.printf("%-36s %14s %14s %8s%n", "Measurement", "AVL (ms)", "ArrayList (ms)", "Speedup");
            for (String[] r : run(n)) {
                System.out.printf("%-36s %14s %14s %8s%n", (Object[]) r);
            }
        }
    }
}