package benchmark;

import dsa.CustomHashMap;
import dsa.WaitlistMinHeap;
import models.Passenger;
import models.Ticket;
import models.WaitlistRequest;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * TV2 benchmark: CustomHashMap vs ArrayList (ticket lookup) and WaitlistMinHeap vs ArrayList (taking the highest-priority element).
 * TV3 calls run(n) from BenchmarkPanel; each row: {Measurement, Custom structure (ms), Baseline (ms), Speedup}.
 */
public class BookingBenchmark {
    private static final int QUERIES = 1000;
    private static volatile long sink; // prevents the JIT from eliminating the code

    public static List<String[]> run(int n) {
        List<String[]> rows = new ArrayList<>();
        Random rnd = new Random(42);
        Passenger p = new Passenger("PB", "Bench", "0");
        int q = Math.min(QUERIES, n);

        // ---- Ticket lookup by ticketId
        List<Ticket> list = new ArrayList<>(n);
        Ticket[] pre = new Ticket[n];
        for (int i = 0; i < n; i++) pre[i] = new Ticket("TK" + i, p, "F", "1A", 3);
        long t0 = System.nanoTime();
        CustomHashMap<String, Ticket> map = new CustomHashMap<>();
        for (Ticket t : pre) map.put(t.getTicketId(), t);
        long hashBuild = System.nanoTime() - t0;
        t0 = System.nanoTime();
        for (Ticket t : pre) list.add(t);
        long listBuild = System.nanoTime() - t0;

        String[] keys = new String[q];
        for (int i = 0; i < q; i++) keys[i] = "TK" + rnd.nextInt(n);

        t0 = System.nanoTime();
        for (String k : keys) sink += map.get(k).getSeatClass();
        long hashLookup = System.nanoTime() - t0;
        t0 = System.nanoTime();
        for (String k : keys) for (Ticket t : list) if (t.getTicketId().equals(k)) { sink += t.getSeatClass(); break; }
        long listLookup = System.nanoTime() - t0;

        rows.add(row("Build " + n + " tickets (put/add)", hashBuild, listBuild));
        rows.add(row("Look up " + q + " tickets by ID", hashLookup, listLookup));

        // ---- Take the highest-priority passenger from the waitlist
        WaitlistRequest[] reqs = new WaitlistRequest[n];
        for (int i = 0; i < n; i++) reqs[i] = new WaitlistRequest(p, "F", 1 + rnd.nextInt(3));

        t0 = System.nanoTime();
        WaitlistMinHeap heap = new WaitlistMinHeap();
        for (WaitlistRequest r : reqs) heap.insert(r);
        for (int i = 0; i < q; i++) sink += heap.extractMin().getScore();
        long heapTime = System.nanoTime() - t0;

        t0 = System.nanoTime();
        List<WaitlistRequest> plain = new ArrayList<>(n);
        for (WaitlistRequest r : reqs) plain.add(r);
        for (int i = 0; i < q; i++) {
            int best = 0;
            for (int j = 1; j < plain.size(); j++) if (plain.get(j).getScore() < plain.get(best).getScore()) best = j;
            sink += plain.remove(best).getScore();
        }
        long plainTime = System.nanoTime() - t0;
        rows.add(row("Insert " + n + " + extractMin x" + q, heapTime, plainTime));
        return rows;
    }

    private static String[] row(String name, long customNs, long baseNs) {
        double speed = customNs == 0 ? 0 : (double) baseNs / customNs;
        return new String[]{name, String.format("%.3f", customNs / 1e6), String.format("%.3f", baseNs / 1e6),
                String.format("%.1fx", speed)};
    }

    public static void main(String[] args) {
        run(1000); // warm-up JIT
        for (int n : new int[]{1000, 10000, 50000}) {
            System.out.println("=== N = " + n + " ===");
            System.out.printf("%-34s %14s %14s %8s%n", "Measurement", "Custom (ms)", "Baseline (ms)", "Speedup");
            for (String[] r : run(n)) System.out.printf("%-34s %14s %14s %8s%n", (Object[]) r);
        }
    }
}
