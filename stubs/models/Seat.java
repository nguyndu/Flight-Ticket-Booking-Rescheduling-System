package models;
public class Seat {
    private final int row, col; private boolean booked;
    public Seat(int row, int col) { this.row = row; this.col = col; }
    public boolean isBooked() { return booked; }
    public void setBooked(boolean b) { booked = b; }
    public int getRow() { return row; }
    public int getCol() { return col; }
}
