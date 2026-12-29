package dsa;

import java.util.Comparator;
import java.util.List;
import java.util.ListIterator;
import java.util.Objects;

public class FlightSorter {

    /** Subarrays shorter than or equal to this threshold switch to insertion sort inside quickSort (lower constant overhead). */
    private static final int QUICK_CUTOFF = 16;

    // ------------------------------------------------------------------ Public API

    /** Insertion Sort - O(n^2), stable. Used as the baseline in benchmarks. */
    public static <T> void insertionSort(List<T> list, Comparator<? super T> cmp) {
        Object[] a = toArray(list, cmp);
        insertion(a, 0, a.length - 1, asObjectComparator(cmp));
        writeBack(list, a);
    }

    /** Merge Sort - O(n log n), stable (equal elements preserve their relative order). */
    public static <T> void mergeSort(List<T> list, Comparator<? super T> cmp) {
        Object[] a = toArray(list, cmp);
        if (a.length > 1) mergeSort(a, new Object[a.length], 0, a.length - 1, asObjectComparator(cmp));
        writeBack(list, a);
    }

    /** Quick Sort - O(n log n) average, unstable. */
    public static <T> void quickSort(List<T> list, Comparator<? super T> cmp) {
        Object[] a = toArray(list, cmp);
        quickSort(a, 0, a.length - 1, asObjectComparator(cmp));
        writeBack(list, a);
    }

    /** Heap Sort - O(n log n) in all cases, unstable, O(1) extra space. */
    public static <T> void heapSort(List<T> list, Comparator<? super T> cmp) {
        Object[] a = toArray(list, cmp);
        heapSort(a, asObjectComparator(cmp));
        writeBack(list, a);
    }

    // ------------------------------------------------------------------ Insertion Sort

    /** Sorts a[lo..hi] inclusive. Shifts strictly larger elements right and inserts the key into place. */
    private static void insertion(Object[] a, int lo, int hi, Comparator<Object> c) {
        for (int i = lo + 1; i <= hi; i++) {
            Object key = a[i];
            int j = i - 1;
            // Shift only when strictly greater (> 0) so equal elements never swap -> preserves stability.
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

    /** Merges two sorted halves a[lo..mid] and a[mid+1..hi]. */
    private static void merge(Object[] a, Object[] tmp, int lo, int mid, int hi, Comparator<Object> c) {
        System.arraycopy(a, lo, tmp, lo, hi - lo + 1);
        int i = lo, j = mid + 1, k = lo;
        while (i <= mid && j <= hi) {
            // Take from the right half only when strictly smaller; ties favor the left half -> preserves stability.
            if (c.compare(tmp[j], tmp[i]) < 0) a[k++] = tmp[j++];
            else a[k++] = tmp[i++];
        }
        // Copy remaining left-half elements. Any remaining right-half elements are already in place (k == j).
        while (i <= mid) a[k++] = tmp[i++];
    }

    // ------------------------------------------------------------------ Quick Sort

    /**
     * Pivot = median of (lo, mid, hi) to avoid worst-case behavior on already-sorted input.
     * Hoare-style partitioning (stops on elements equal to pivot) stays fast with duplicate keys (e.g., ticket prices).
     * Recurses on the SMALLER partition and loops on the larger one -> O(log n) stack depth.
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
            // After partitioning: a[lo..j] <= pivot <= a[i..hi]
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
        // Build max-heap bottom-up in O(n)
        for (int i = n / 2 - 1; i >= 0; i--) siftDown(a, i, n, c);
        // Repeatedly move the max element to the end: n times O(log n)
        for (int end = n - 1; end > 0; end--) {
            swap(a, 0, end);
            siftDown(a, 0, end, c);
        }
    }

    /** Sifts a[i] down into its proper position within the max-heap a[0..size-1]. */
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

    // ------------------------------------------------------------------ Utilities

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
        // Safe: the array only contains elements of type T extracted from the same list.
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