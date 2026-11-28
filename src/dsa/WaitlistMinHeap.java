package dsa;

import models.WaitlistRequest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Priority queue implemented as a Min-Heap on a dynamic array. Key: WaitlistRequest.getScore()
 * (smaller seat class = higher priority; within the same class, earlier registration wins).
 *
 * insert / extractMin: O(log n); peek: O(1); remove(id): O(n) search + O(log n) heap fix; space O(n).
 */
public class WaitlistMinHeap {
    private WaitlistRequest[] data = new WaitlistRequest[16];
    private int size;

    private boolean less(WaitlistRequest a, WaitlistRequest b) {
        long sa = a.getScore(), sb = b.getScore();
        if (sa != sb) return sa < sb;
        return a.getRequestId().compareTo(b.getRequestId()) < 0;
    }

    public void insert(WaitlistRequest r) {
        if (size == data.length) data = Arrays.copyOf(data, size * 2);
        data[size] = r;
        siftUp(size++);
    }

    public WaitlistRequest peek() { return size == 0 ? null : data[0]; }

    public WaitlistRequest extractMin() {
        if (size == 0) return null;
        WaitlistRequest min = data[0];
        data[0] = data[--size];
        data[size] = null;
        if (size > 0) siftDown(0);
        return min;
    }

    /** Removes a request by id (used when undoing an add-to-waitlist action). */
    public boolean remove(String requestId) {
        for (int i = 0; i < size; i++) {
            if (data[i].getRequestId().equals(requestId)) {
                WaitlistRequest last = data[--size];
                data[size] = null;
                if (i < size) {
                    data[i] = last;
                    siftUp(i);
                    siftDown(i);
                }
                return true;
            }
        }
        return false;
    }

    /** List in priority order (does not modify the heap): O(n log n). */
    public List<WaitlistRequest> toSortedList() {
        WaitlistMinHeap copy = new WaitlistMinHeap();
        copy.data = Arrays.copyOf(data, Math.max(1, size));
        copy.size = size;
        List<WaitlistRequest> out = new ArrayList<>(size);
        while (!copy.isEmpty()) out.add(copy.extractMin());
        return out;
    }

    private void siftUp(int i) {
        while (i > 0) {
            int p = (i - 1) / 2;
            if (!less(data[i], data[p])) break;
            swap(i, p);
            i = p;
        }
    }

    private void siftDown(int i) {
        while (true) {
            int l = 2 * i + 1, r = l + 1, m = i;
            if (l < size && less(data[l], data[m])) m = l;
            if (r < size && less(data[r], data[m])) m = r;
            if (m == i) return;
            swap(i, m);
            i = m;
        }
    }

    private void swap(int a, int b) { WaitlistRequest t = data[a]; data[a] = data[b]; data[b] = t; }

    public int size() { return size; }
    public boolean isEmpty() { return size == 0; }
}
