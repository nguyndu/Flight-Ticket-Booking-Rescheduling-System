package dsa;
import models.Seat;
public class SeatMap {
    private final Seat[][] seats; private final int rows, cols;
    public SeatMap(int rows, int cols) {
        this.rows = rows; this.cols = cols; seats = new Seat[rows][cols];
        for (int r = 0; r < rows; r++) for (int c = 0; c < cols; c++) seats[r][c] = new Seat(r, c);
    }
    private Seat find(String code) {
        if (code == null || code.length() < 2) return null;
        try {
            int r = Integer.parseInt(code.substring(0, code.length() - 1)) - 1;
            int c = Character.toUpperCase(code.charAt(code.length() - 1)) - 'A';
            return (r >= 0 && r < rows && c >= 0 && c < cols) ? seats[r][c] : null;
        } catch (NumberFormatException e) { return null; }
    }
    public boolean isAvailable(String code) { Seat s = find(code); return s != null && !s.isBooked(); }
    public boolean bookSeat(String code) { Seat s = find(code); if (s == null || s.isBooked()) return false; s.setBooked(true); return true; }
    public boolean releaseSeat(String code) { Seat s = find(code); if (s == null || !s.isBooked()) return false; s.setBooked(false); return true; }
    public int getRows() { return rows; }
    public int getCols() { return cols; }
}
