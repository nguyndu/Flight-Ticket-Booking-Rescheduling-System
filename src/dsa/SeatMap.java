package dsa;

import models.Seat;

public class SeatMap {
    private final Seat[][] seats;
    private final int rows;
    private final int cols;
    // Số ghế còn trống, cập nhật tại chỗ khi đặt/giải phóng ghế nên getAvailableCount() là O(1).
    private int availableCount;

    public SeatMap(int rows, int cols) {
        if (rows <= 0 || cols <= 0 || cols > 26)
            throw new IllegalArgumentException("rows > 0 và 1 <= cols <= 26");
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

    /** Giải phóng ghế. true nếu thành công. */
    public boolean releaseSeat(String code) {
        Seat s = find(code);
        if (s == null || !s.isBooked()) return false;
        s.release();
        availableCount++;
        return true;
    }

    /**
     * Ghế ở hàng row, cột col (đều tính từ 0, khớp Seat.getRow()/getCol()). Tab 3 dùng để đọc trạng thái
     * và passengerId của từng ô. Trả về null nếu toạ độ nằm ngoài sơ đồ. O(1).
     */
    public Seat getSeat(int row, int col) {
        if (row < 0 || row >= rows || col < 0 || col >= cols) return null;
        return seats[row][col];
    }

    /** Số ghế còn trống của chuyến bay. O(1). */
    public int getAvailableCount() { return availableCount; }

    public int getRows() { return rows; }
    public int getCols() { return cols; }
}