package dsa;

import java.util.Comparator;
import java.util.List;
import java.util.ListIterator;
import java.util.Objects;


public class FlightSorter {

    /** Đoạn con ngắn hơn ngưỡng này thì quickSort chuyển sang insertion sort (nhanh hơn do hằng số nhỏ). */
    private static final int QUICK_CUTOFF = 16;

    // ------------------------------------------------------------------ API công khai

    /** Insertion Sort - O(n^2), ổn định. Dùng làm đối chứng trong Benchmark. */
    public static <T> void insertionSort(List<T> list, Comparator<? super T> cmp) {
        Object[] a = toArray(list, cmp);
        insertion(a, 0, a.length - 1, asObjectComparator(cmp));
        writeBack(list, a);
    }

    /** Merge Sort - O(n log n), ổn định (phần tử bằng nhau giữ nguyên thứ tự ban đầu). */
    public static <T> void mergeSort(List<T> list, Comparator<? super T> cmp) {
        Object[] a = toArray(list, cmp);
        if (a.length > 1) mergeSort(a, new Object[a.length], 0, a.length - 1, asObjectComparator(cmp));
        writeBack(list, a);
    }

    /** Quick Sort - O(n log n) trung bình, không ổn định. */
    public static <T> void quickSort(List<T> list, Comparator<? super T> cmp) {
        Object[] a = toArray(list, cmp);
        quickSort(a, 0, a.length - 1, asObjectComparator(cmp));
        writeBack(list, a);
    }

    /** Heap Sort - O(n log n) mọi trường hợp, không ổn định, không cần bộ nhớ phụ. */
    public static <T> void heapSort(List<T> list, Comparator<? super T> cmp) {
        Object[] a = toArray(list, cmp);
        heapSort(a, asObjectComparator(cmp));
        writeBack(list, a);
    }

    // ------------------------------------------------------------------ Insertion Sort

    /** Sắp xếp a[lo..hi] (đóng hai đầu). Dịch các phần tử lớn hơn sang phải rồi chèn khoá vào chỗ trống. */
    private static void insertion(Object[] a, int lo, int hi, Comparator<Object> c) {
        for (int i = lo + 1; i <= hi; i++) {
            Object key = a[i];
            int j = i - 1;
            // Chỉ dịch khi phần tử đứng trước LỚN HƠN hẳn (> 0) => phần tử bằng nhau không bị đảo => ổn định.
            while (j >= lo && c.compare(a[j], key) > 0) {
                a[j + 1] = a[j];
                j--;
            }
            a[j + 1] = key;
        }
    }

    // ------------------------------------------------------------------ Merge Sort

    private static void mergeSort(Object[] a, Object[] tmp, int lo, int hi, Comparator<Object> c) {
        if (lo >= hi) return;
        int mid = lo + (hi - lo) / 2;
        mergeSort(a, tmp, lo, mid, c);
        mergeSort(a, tmp, mid + 1, hi, c);
        merge(a, tmp, lo, mid, hi, c);
    }

    /** Trộn hai nửa đã sắp xếp a[lo..mid] và a[mid+1..hi]. */
    private static void merge(Object[] a, Object[] tmp, int lo, int mid, int hi, Comparator<Object> c) {
        System.arraycopy(a, lo, tmp, lo, hi - lo + 1);
        int i = lo, j = mid + 1, k = lo;
        while (i <= mid && j <= hi) {
            // Chỉ lấy từ nửa phải khi nó NHỎ HƠN hẳn; bằng nhau thì lấy nửa trái trước => ổn định.
            if (c.compare(tmp[j], tmp[i]) < 0) a[k++] = tmp[j++];
            else a[k++] = tmp[i++];
        }
        // Nửa trái còn dư thì chép nốt. Nửa phải còn dư thì không cần: khi đó k == j nên chúng đã nằm đúng chỗ trong a.
        while (i <= mid) a[k++] = tmp[i++];
    }

    // ------------------------------------------------------------------ Quick Sort

    /**
     * Pivot = trung vị của (đầu, giữa, cuối) để tránh trường hợp xấu nhất trên dữ liệu đã sắp xếp.
     * Phân hoạch kiểu Hoare (dừng ở phần tử bằng pivot) nên vẫn nhanh khi có nhiều khoá trùng (vd. giá vé).
     * Đệ quy vào nửa NHỎ, lặp tiếp nửa lớn => độ sâu ngăn xếp O(log n).
     */
    private static void quickSort(Object[] a, int lo, int hi, Comparator<Object> c) {
        while (hi - lo + 1 > QUICK_CUTOFF) {
            int mid = lo + (hi - lo) / 2;
            if (c.compare(a[mid], a[lo]) < 0) swap(a, mid, lo);
            if (c.compare(a[hi], a[lo]) < 0) swap(a, hi, lo);
            if (c.compare(a[hi], a[mid]) < 0) swap(a, hi, mid);
            Object pivot = a[mid];

            int i = lo, j = hi;
            while (i <= j) {
                while (c.compare(a[i], pivot) < 0) i++;
                while (c.compare(a[j], pivot) > 0) j--;
                if (i <= j) {
                    swap(a, i, j);
                    i++;
                    j--;
                }
            }
            // Sau vòng lặp: a[lo..j] <= pivot <= a[i..hi]
            if (j - lo < hi - i) {
                quickSort(a, lo, j, c);
                lo = i;
            } else {
                quickSort(a, i, hi, c);
                hi = j;
            }
        }
        insertion(a, lo, hi, c);
    }

    // ------------------------------------------------------------------ Heap Sort

    private static void heapSort(Object[] a, Comparator<Object> c) {
        int n = a.length;
        // Dựng max-heap bottom-up: O(n)
        for (int i = n / 2 - 1; i >= 0; i--) siftDown(a, i, n, c);
        // Lần lượt đưa phần tử lớn nhất về cuối: n lần O(log n)
        for (int end = n - 1; end > 0; end--) {
            swap(a, 0, end);
            siftDown(a, 0, end, c);
        }
    }

    /** Đẩy a[i] xuống đúng chỗ trong max-heap gồm a[0..size-1]. */
    private static void siftDown(Object[] a, int i, int size, Comparator<Object> c) {
        Object x = a[i];
        while (true) {
            int child = 2 * i + 1;
            if (child >= size) break;
            if (child + 1 < size && c.compare(a[child + 1], a[child]) > 0) child++;
            if (c.compare(a[child], x) <= 0) break;
            a[i] = a[child];
            i = child;
        }
        a[i] = x;
    }

    // ------------------------------------------------------------------ tiện ích

    private static void swap(Object[] a, int i, int j) {
        Object t = a[i];
        a[i] = a[j];
        a[j] = t;
    }

    private static <T> Object[] toArray(List<T> list, Comparator<? super T> cmp) {
        Objects.requireNonNull(list, "list");
        Objects.requireNonNull(cmp, "cmp");
        return list.toArray();
    }

    @SuppressWarnings("unchecked")
    private static Comparator<Object> asObjectComparator(Comparator<?> cmp) {
        // An toàn: mảng chỉ chứa các phần tử kiểu T lấy từ chính list đó.
        return (Comparator<Object>) cmp;
    }

    @SuppressWarnings("unchecked")
    private static <T> void writeBack(List<T> list, Object[] a) {
        ListIterator<T> it = list.listIterator();
        for (Object o : a) {
            it.next();
            it.set((T) o);
        }
    }
}
