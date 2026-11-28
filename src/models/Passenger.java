package models;

import java.util.Objects;

/** Passenger. passengerId is stable so TV3 can attach a HistoryDoublyLinkedList per passenger. */
public class Passenger {
    private final String passengerId;
    private String name;
    private String phone;

    public Passenger(String passengerId, String name, String phone) {
        this.passengerId = passengerId;
        this.name = name;
        this.phone = phone;
    }

    public String getPassengerId() { return passengerId; }
    public String getName() { return name; }
    public String getPhone() { return phone; }
    public void setName(String name) { this.name = name; }
    public void setPhone(String phone) { this.phone = phone; }

    @Override public boolean equals(Object o) {
        return o instanceof Passenger p && passengerId.equals(p.passengerId);
    }
    @Override public int hashCode() { return Objects.hash(passengerId); }
    @Override public String toString() { return name + " (" + passengerId + ")"; }
}
