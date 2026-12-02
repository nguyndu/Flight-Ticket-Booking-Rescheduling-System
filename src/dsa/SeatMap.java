package dsa;

import models.Seat;

public class SeatMap {
    private final Seat[][] seats;
    private final int rows;
    private final int cols;

    public SeatMap(int rows, int cols) {
        if (rows <= 0 || cols <= 0 || cols > 26)
            throw new IllegalArgumentException("rows > 0 và 1 <= cols <= 26");
        this.rows = rows;
        this.cols = cols;
        this.seats = new Seat[rows][cols];
        for (int r = 0; r < rows; r++)
            for (int c = 0; c < cols; c++)
                seats[r][c] = new Seat((r + 1) + "" + (char) ('A' + c), r, c);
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
        return true;
    }

    public boolean bookSeat(String code) {
        return bookSeat(code, "BOOKED");
    }

    /** Giải phóng ghế. true nếu thành công. */
    public boolean releaseSeat(String code) {
        Seat s = find(code);
        if (s == null || !s.isBooked()) return false;
        s.release();
        return true;
    }

    public int getRows() { return rows; }
    public int getCols() { return cols; }
}