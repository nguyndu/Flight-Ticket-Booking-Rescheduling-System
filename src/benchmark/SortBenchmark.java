package benchmark;

import dsa.FlightSorter;
import models.Flight;
import utils.DataGenerator;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * TV3 benchmark: Merge / Quick / Heap Sort so với Insertion Sort (đối chứng O(n^2)) trên n chuyến bay
 * từ DataGenerator.generateRandomFlights(n), sắp theo giờ khởi hành.
 * BenchmarkPanel gọi run(n); mỗi dòng: {Measurement, Custom (ms), Baseline (ms), Speedup} - cùng định dạng với
 * BookingBenchmark và FlightBenchmark. Custom = thuật toán O(n log n), Baseline = Insertion Sort.
 */
public class SortBenchmark {
    private interface Sorter { void sort(List<Flight> l, Comparator<Flight> c); }

    private static final Comparator<Flight> BY_DEPARTURE = Comparator.comparingLong(Flight::getDepartureTime);

    public static List<String[]> run(int n) {
        List<String[]> rows = new ArrayList<>();
        List<Flight> random = DataGenerator.generateRandomFlights(n);   // dữ liệu ngẫu nhiên (seed cố định)
        // Dữ liệu đã sắp xếp sẵn: trường hợp tốt nhất của insertion sort, để so sánh công bằng.
        List<Flight> sorted = new ArrayList<>(random);
        FlightSorter.mergeSort(sorted, BY_DEPARTURE);

        // Số lần lặp nhiều hơn ở N nhỏ để giảm nhiễu; lấy lần nhanh nhất.
        int reps = n <= 1000 ? 5 : n <= 10000 ? 3 : 1;

        long insRandom = best(random, FlightSorter::insertionSort, reps);
        rows.add(row("Random n=" + n + ": Merge vs Insertion", best(random, FlightSorter::mergeSort, reps), insRandom));
        rows.add(row("Random n=" + n + ": Quick vs Insertion", best(random, FlightSorter::quickSort, reps), insRandom));
        rows.add(row("Random n=" + n + ": Heap vs Insertion", best(random, FlightSorter::heapSort, reps), insRandom));
        rows.add(row("Sorted n=" + n + ": Merge vs Insertion", best(sorted, FlightSorter::mergeSort, reps),
                best(sorted, FlightSorter::insertionSort, reps)));
        return rows;
    }

    /** Thời gian (ns) nhanh nhất qua reps lần; mỗi lần sắp trên bản sao mới (việc sao chép không tính giờ) và kiểm tra kết quả. */
    private static long best(List<Flight> data, Sorter s, int reps) {
        long best = Long.MAX_VALUE;
        for (int r = 0; r < reps; r++) {
            List<Flight> copy = new ArrayList<>(data);
            long t0 = System.nanoTime();
            s.sort(copy, BY_DEPARTURE);
            best = Math.min(best, System.nanoTime() - t0);
            for (int i = 1; i < copy.size(); i++)
                if (BY_DEPARTURE.compare(copy.get(i - 1), copy.get(i)) > 0)
                    throw new IllegalStateException("Sắp xếp sai tại vị trí " + i);
        }
        return best;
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
            System.out.printf("%-34s %14s %14s %8s%n", "Measurement", "Custom (ms)", "Insertion (ms)", "Speedup");
            for (String[] r : run(n)) System.out.printf("%-34s %14s %14s %8s%n", (Object[]) r);
        }
    }
}
