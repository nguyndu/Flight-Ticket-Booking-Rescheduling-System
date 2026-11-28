package models;
public class Airport {
    private final String code, name, city;
    public Airport(String code, String name, String city) { this.code = code; this.name = name; this.city = city; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getCity() { return city; }
    @Override public boolean equals(Object o) { return o instanceof Airport a && a.code.equals(code); }
    @Override public int hashCode() { return code.hashCode(); }
    @Override public String toString() { return code; }
}
