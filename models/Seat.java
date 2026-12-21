package models;

public class Seat {
    private final String code;
    private final int row;      // 0-based
    private final int col;      // 0-based
    private boolean booked;
    private String passengerId; // null if available

    public Seat(String code, int row, int col) {
        this.code = code;
        this.row = row;
        this.col = col;
    }

    public String getCode() { return code; }
    public int getRow() { return row; }
    public int getCol() { return col; }
    public boolean isBooked() { return booked; }
    public String getPassengerId() { return passengerId; }

    public void book(String passengerId) { this.booked = true; this.passengerId = passengerId; }
    public void release() { this.booked = false; this.passengerId = null; }

    @Override
    public String toString() {
        return code + (booked ? " [Booked: " + passengerId + "]" : " [Available]");
    }
}   