package dsa;

import models.BookingAction;
import java.util.Arrays;

/** LIFO stack (dynamic array) storing actions for Undo. push/pop/peek: amortized O(1); space O(n). */
public class ActionStack {
    private BookingAction[] data = new BookingAction[16];
    private int size;

    public void push(BookingAction a) {
        if (size == data.length) data = Arrays.copyOf(data, size * 2);
        data[size++] = a;
    }

    public BookingAction pop() {
        if (size == 0) return null;
        BookingAction a = data[--size];
        data[size] = null;
        return a;
    }

    public BookingAction peek() { return size == 0 ? null : data[size - 1]; }
    public int size() { return size; }
    public boolean isEmpty() { return size == 0; }
    public void clear() { Arrays.fill(data, 0, size, null); size = 0; }
}
