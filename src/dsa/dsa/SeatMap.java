package dsa;

import models.Seat;

/**
 * 2D array seat map (rows x cols) providing O(1) lookup, booking, release, and available-seat count.
 */
public class SeatMap {
    private final Seat[][] seats;
    private final int rows;
    private final int cols;
    // Updated in place on book/release so getAvailableCount() runs in O(1).
    private int availableCount;

    public SeatMap(int rows, int cols) {
        if (rows <= 0 || cols <= 0 || cols > 26)
            throw new IllegalArgumentException("Invalid seat map dimensions: rows > 0 and 1 <= cols <= 26");
        this.rows = rows;
        this.cols = cols;
        this.seats = new Seat[rows][cols];
        for (int r = 0; r < rows; r++)
            for (int c = 0; c < cols; c++)
                seats[r][c] = new Seat((r + 1) + "" + (char) ('A' + c), r, c);
        this.availableCount = rows * cols;
    }

    private Seat find(String code) {
        if (code == null || code.length() < 2) return null;
        try {
            int row = Integer.parseInt(code.substring(0, code.length() - 1).trim()) - 1;
            int col = Character.toUpperCase(code.charAt(code.length() - 1)) - 'A';
            if (row < 0 || row >= rows || col < 0 || col >= cols) return null;
            return seats[row][col];
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public boolean isAvailable(String code) {
        Seat s = find(code);
        return s != null && !s.isBooked();
    }

    public boolean bookSeat(String code, String passengerId) {
        Seat s = find(code);
        if (s == null || s.isBooked() || passengerId == null || passengerId.trim().isEmpty()) return false;
        s.book(passengerId.trim());
        availableCount--;
        return true;
    }

    public boolean bookSeat(String code) {
        return bookSeat(code, "BOOKED");
    }

    /** Releases a booked seat. Returns true if successful. */
    public boolean releaseSeat(String code) {
        Seat s = find(code);
        if (s == null || !s.isBooked()) return false;
        s.release();
        availableCount++;
        return true;
    }

    /**
     * Returns the Seat at 0-based (row, col), or null if out of bounds. O(1).
     */
    public Seat getSeat(int row, int col) {
        if (row < 0 || row >= rows || col < 0 || col >= cols) return null;
        return seats[row][col];
    }

    /** Returns the number of available seats on this flight. O(1). */
    public int getAvailableCount() { return availableCount; }

    public int getRows() { return rows; }
    public int getCols() { return cols; }
}   