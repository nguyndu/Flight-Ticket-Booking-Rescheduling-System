package models;

import java.util.Objects;

/** Passenger. passengerId is stable so TV3 can attach a HistoryDoublyLinkedList per passenger. */
public class Passenger {
    // Unique, immutable id (e.g. "P1"). TV3 uses it to link a passenger to history records.
    private final String passengerId;
    private String name;
    private String phone;

    // Constructor: the id is fixed once created; name and phone can be changed later through the setters.
    public Passenger(String passengerId, String name, String phone) {
        this.passengerId = passengerId;
        this.name = name;
        this.phone = phone;
    }

    // Getters / setters: plain access to the fields, no extra logic.
    public String getPassengerId() { return passengerId; }
    public String getName() { return name; }
    public String getPhone() { return phone; }
    public void setName(String name) { this.name = name; }
    public void setPhone(String phone) { this.phone = phone; }

    // Two passengers are the same person if their ids match (name/phone may be edited later).
    @Override public boolean equals(Object o) {
        return o instanceof Passenger p && passengerId.equals(p.passengerId);
    }
    // hashCode must stay consistent with equals (same id -> same hash code) so hash-based collections work.
    @Override public int hashCode() { return Objects.hash(passengerId); }
    // Shown in the GUI and logs, e.g. "Khach1 (P1)".
    @Override public String toString() { return name + " (" + passengerId + ")"; }
}
