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
    // Heap stored in an array: children of index i are 2i+1 and 2i+2, the parent is (i-1)/2.
    // data[0] is always the highest-priority request.
    private WaitlistRequest[] data = new WaitlistRequest[16];
    // size = number of valid elements; the slots from index 'size' onward are unused (null).
    private int size;

    // Ordering rule: lower score first; ties are broken by requestId so the order is always deterministic.
    private boolean less(WaitlistRequest a, WaitlistRequest b) {
        long sa = a.getScore(), sb = b.getScore();
        if (sa != sb) return sa < sb;
        return a.getRequestId().compareTo(b.getRequestId()) < 0;
    }

    public void insert(WaitlistRequest r) {
        // Array is full: double its capacity (amortized O(1) per insert).
        if (size == data.length) data = Arrays.copyOf(data, size * 2);
        // Put the new request at the end, then bubble it up to restore the heap property.
        data[size] = r;
        // Use the current size as the index of the new element, then grow the size by one, then bubble the element up.
        siftUp(size++);
    }

    // Look at the best request without removing it: O(1), because it is always stored at index 0.
    public WaitlistRequest peek() { return size == 0 ? null : data[0]; }

    public WaitlistRequest extractMin() {
        if (size == 0) return null;
        // Remember the root: it is the highest-priority request, which we will return.
        WaitlistRequest min = data[0];
        // Move the last element to the root, shrink the heap, then sink the root down.
        data[0] = data[--size];
        data[size] = null;
        // If the heap is not empty, the element we moved to the root is probably too big for that position, so push it down.
        if (size > 0) siftDown(0);
        return min;
    }

    /** Removes a request by id (used when undoing an add-to-waitlist action). */
    public boolean remove(String requestId) {
        // Linear search by id: the heap is ordered by priority, not by id, so we cannot jump to the element directly.
        for (int i = 0; i < size; i++) {
            if (data[i].getRequestId().equals(requestId)) {
                // Cut the last element off the end of the array; it will fill the hole left by the removed element.
                WaitlistRequest last = data[--size];
                data[size] = null;
                // If the removed element WAS the last one there is nothing to fill.
                if (i < size) {
                    // Fill the hole with the last element; it may need to move up OR down.
                    data[i] = last;
                    // Fix the heap in both directions: the replacement may be better than its parent (go up)
                    // or worse than a child (go down). Only one of the two calls will actually move it.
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
        // Work on a copy so the real heap is untouched; extracting everything from the copy gives sorted order.
        WaitlistMinHeap copy = new WaitlistMinHeap();
        // Copy the array (minimum length 1 so the copy is never zero-length).
        copy.data = Arrays.copyOf(data, Math.max(1, size));
        copy.size = size;
        List<WaitlistRequest> out = new ArrayList<>(size);
        // Repeated extractMin returns the elements from best to worst - this is heap sort on the copy.
        while (!copy.isEmpty()) out.add(copy.extractMin());
        return out;
    }

    // Bubble up: swap with the parent while smaller than it. O(log n).
    private void siftUp(int i) {
        while (i > 0) {
            // p = index of the parent of node i.
            int p = (i - 1) / 2;
            // The parent is already better (or equal): the heap property holds, so stop.
            if (!less(data[i], data[p])) break;
            // The child is better than its parent: swap them and continue from the parent's old position.
            swap(i, p);
            i = p;
        }
    }

    // Sink down: swap with the smaller child until the heap property holds. O(log n).
    private void siftDown(int i) {
        while (true) {
            // m = index of the smallest among the node itself, its left child (l) and its right child (r).
            int l = 2 * i + 1, r = l + 1, m = i;
            // Left child exists (l < size) and is better than the current best -> it becomes the candidate.
            if (l < size && less(data[l], data[m])) m = l;
            // Same check for the right child.
            if (r < size && less(data[r], data[m])) m = r;
            // The node is already better than both children: done.
            if (m == i) return;
            // Swap with the better child and keep sinking from its position.
            swap(i, m);
            i = m;
        }
    }

    // Exchanges two slots of the array.
    private void swap(int a, int b) { WaitlistRequest t = data[a]; data[a] = data[b]; data[b] = t; }

    public int size() { return size; }
    public boolean isEmpty() { return size == 0; }
}
