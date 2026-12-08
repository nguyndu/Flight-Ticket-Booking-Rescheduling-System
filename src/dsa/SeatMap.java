package dsa;

import models.Seat;

package dsa;

import models.BookingAction;
import java.util.Arrays;

/** LIFO stack (dynamic array) storing actions for Undo. push/pop/peek: amortized O(1); space O(n). */
public class ActionStack {
    // 'size' is also the index where the next push goes, so the top of the stack is data[size - 1].
    private BookingAction[] data = new BookingAction[16];
    private int size;

    public void push(BookingAction a) {
        if (size == data.length) data = Arrays.copyOf(data, size * 2);
        // Store at index 'size', then increase size: the new element is now the top.
        data[size++] = a;
    }

    public BookingAction pop() {
        // Empty stack: nothing to pop. Return null so the caller can show 'Nothing to undo'.
        if (size == 0) return null;
        // Decrease size first: data[size] is now the old top, which we return.
        BookingAction a = data[--size];
        // Clear the slot so the popped action can be garbage-collected.
        data[size] = null;
        return a;
    }

    // Look at the top element without removing it.
    public BookingAction peek() { return size == 0 ? null : data[size - 1]; }
    public int size() { return size; }
    public boolean isEmpty() { return size == 0; }
    // Forget all stored actions.
    public void clear() { Arrays.fill(data, 0, size, null); size = 0; }
}

import models.BookingAction;
import java.util.Arrays;

/**
 * LIFO stack (dynamic array) storing actions for Undo. push/pop/peek: amortized
 * O(1); space O(n).
 */
public class ActionStack {
    // 'size' is also the index where the next push goes, so the top of the stack is
    // data[size - 1].
    private BookingAction[] data = new BookingAction[16];
    private int size;

    public void push(BookingAction a) {
        if (size == data.length)
            data = Arrays.copyOf(data, size * 2);
        // Store at index 'size', then increase size: the new element is now the top.
        data[size++] = a;
    }

    public BookingAction pop() {
        // Empty stack: nothing to pop. Return null so the caller can show 'Nothing to
        // undo'.
        if (size == 0)
            return null;
        // Decrease size first: data[size] is now the old top, which we return.
        BookingAction a = data[--size];
        // Clear the slot so the popped action can be garbage-collected.
        data[size] = null;
        return a;
    }

    // Look at the top element without removing it.
    public BookingAction peek() {
        return size == 0 ? null : data[size - 1];
    }

    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    // Forget all stored actions.
    public void clear() {
        Arrays.fill(data, 0, size, null);
        size = 0;
    }
}
