package services;

import models.Airport;
import models.Flight;
import models.Passenger;
import models.Ticket;
import models.WaitlistRequest;
import dsa.FlightSorter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads/writes system state to 3 UTF-8 CSV files inside a directory:
 *   flights.csv   flights (including origin/destination airports and seat-map dimensions)
 *   tickets.csv   active tickets            (Ticket.toCsvLine())
 *   waitlist.csv  waitlist priority entries (WaitlistRequest.toCsvLine())
 *
 * Loading uses BookingService.restoreTicket(...) / restoreWaitlist(...) so seat maps,
 * available seat counters, ticket ID counters, and priority queues are reconstructed accurately.
 * Load into FRESH FlightService + BookingService instances.
 * Malformed rows do not abort the file: they are skipped and recorded in LoadReport.warnings.
 */
public final class FileService {
    public static final String FLIGHTS_FILE = "flights.csv";
    public static final String TICKETS_FILE = "tickets.csv";
    public static final String WAITLIST_FILE = "waitlist.csv";

    private static final String FLIGHTS_HEADER =
            "flightId,originCode,originName,originCity,destCode,destName,destCity,departureTime,durationMinutes,basePrice,rows,cols";
    private static final String TICKETS_HEADER = "ticketId,passengerId,name,phone,flightId,seat,class,status";
    private static final String WAITLIST_HEADER = "requestId,passengerId,name,phone,flightId,class,sequence";

    /** Rebuilds passenger IDs sequentially as P1, P2, ...; skips filling overly large gaps (corrupted files). */
    private static final int MAX_PASSENGER_ID_GAP = 100_000;

    private FileService() { }

    // ================================================================== Reports

    public static final class SaveReport {
        public final Path dir;
        public final int flights, tickets, waitlist;
        SaveReport(Path dir, int flights, int tickets, int waitlist) {
            this.dir = dir; this.flights = flights; this.tickets = tickets; this.waitlist = waitlist;
        }
    }

    public static final class LoadReport {
        public int flights, tickets, waitlist;
        public final List<String> warnings = new ArrayList<>();
        public boolean hasFlights() { return flights > 0; }
        @Override public String toString() {
            return flights + " flight(s), " + tickets + " ticket(s), " + waitlist + " waitlist request(s)"
                    + (warnings.isEmpty() ? "" : " (" + warnings.size() + " row(s) skipped)");
        }
    }

    // ================================================================== Save

    /** Writes flights.csv, tickets.csv, and waitlist.csv into dir (creates the directory if needed). */
    public static SaveReport save(Path dir, FlightService flightService, BookingService booking) throws IOException {
        List<Flight> flights = flightService.getAllFlights();

        List<String> flightLines = new ArrayList<>();
        flightLines.add(FLIGHTS_HEADER);
        for (Flight f : flights) {
            flightLines.add(String.join(",",
                    esc(f.getFlightId()),
                    esc(f.getOrigin().getCode()), esc(f.getOrigin().getName()), esc(f.getOrigin().getCity()),
                    esc(f.getDestination().getCode()), esc(f.getDestination().getName()), esc(f.getDestination().getCity()),
                    String.valueOf(f.getDepartureTime()), String.valueOf(f.getDurationMinutes()),
                    String.valueOf(f.getBasePrice()), String.valueOf(f.getRows()), String.valueOf(f.getCols())));
        }

        // Tickets: sorted by numeric ID (TK1002 before TK1010) for deterministic output across saves.
        List<Ticket> tickets = new ArrayList<>(booking.getAllTickets());
        FlightSorter.mergeSort(tickets, (a, b) -> {
            int c = Long.compare(numberOf(a.getTicketId()), numberOf(b.getTicketId()));
            return c != 0 ? c : a.getTicketId().compareTo(b.getTicketId());
        });
        List<String> ticketLines = new ArrayList<>();
        ticketLines.add(TICKETS_HEADER);
        for (Ticket t : tickets) ticketLines.add(t.toCsvLine());

        // Waitlist: per flight, in priority order (getWaitlist returns sorted requests).
        List<String> waitLines = new ArrayList<>();
        waitLines.add(WAITLIST_HEADER);
        int waitCount = 0;
        for (Flight f : flights) {
            for (WaitlistRequest r : booking.getWaitlist(f.getFlightId())) {
                waitLines.add(r.toCsvLine());
                waitCount++;
            }
        }

        Files.createDirectories(dir);
        Files.write(dir.resolve(FLIGHTS_FILE), flightLines, StandardCharsets.UTF_8);
        Files.write(dir.resolve(TICKETS_FILE), ticketLines, StandardCharsets.UTF_8);
        Files.write(dir.resolve(WAITLIST_FILE), waitLines, StandardCharsets.UTF_8);
        return new SaveReport(dir, flights.size(), tickets.size(), waitCount);
    }

    // ================================================================== Load

    /**
     * Reads the 3 CSV files in dir and populates flightService / booking.
     * flights.csv is required (missing -> IOException); missing tickets.csv or waitlist.csv are treated as empty.
     */
    public static LoadReport load(Path dir, FlightService flightService, BookingService booking) throws IOException {
        LoadReport rep = new LoadReport();
        loadFlights(dir.resolve(FLIGHTS_FILE), flightService, rep);

        // Step 1: Parse raw ticket and waitlist rows to collect all passengers.
        List<TicketRow> ticketRows = readTicketRows(dir.resolve(TICKETS_FILE), rep);
        List<WaitRow> waitRows = readWaitRows(dir.resolve(WAITLIST_FILE), rep);

        // Step 2: Rebuild passengers preserving their original passengerId values.
        Map<String, Passenger> passengers = rebuildPassengers(ticketRows, waitRows, booking, rep);

        // Step 3: Restore tickets (restoreTicket books the seat, decrements free count, and updates ticket counter).
        Set<String> seenTickets = new HashSet<>();
        for (TicketRow r : ticketRows) {
            if (!seenTickets.add(r.ticketId)) { rep.warnings.add(r.where + ": duplicate ticket ID " + r.ticketId); continue; }
            if (flightService.findFlightById(r.flightId) == null) {
                rep.warnings.add(r.where + ": flight " + r.flightId + " does not exist"); continue;
            }
            Ticket t = new Ticket(r.ticketId, passengers.get(r.passengerId), r.flightId, r.seat, r.seatClass);
            try {
                if (booking.restoreTicket(t)) rep.tickets++;
                else rep.warnings.add(r.where + ": seat " + r.seat + " on " + r.flightId + " is already booked or does not exist");
            } catch (RuntimeException e) {
                rep.warnings.add(r.where + ": " + e.getMessage());
            }
        }

        // Step 4: Restore waitlists (keeping original sequence preserves exact priority order).
        Set<String> seenReq = new HashSet<>();
        for (WaitRow r : waitRows) {
            if (!seenReq.add(r.requestId)) { rep.warnings.add(r.where + ": duplicate request ID " + r.requestId); continue; }
            if (flightService.findFlightById(r.flightId) == null) {
                rep.warnings.add(r.where + ": flight " + r.flightId + " does not exist"); continue;
            }
            booking.restoreWaitlist(new WaitlistRequest(passengers.get(r.passengerId), r.flightId, r.seatClass, r.sequence));
            rep.waitlist++;
        }
        return rep;
    }

    // ---- flights.csv

    private static void loadFlights(Path file, FlightService flightService, LoadReport rep) throws IOException {
        if (!Files.exists(file)) throw new IOException("File not found: " + file.getFileName() + " in " + file.getParent());
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        for (int i = 0; i < lines.size(); i++) {
            String line = clean(lines.get(i), i);
            if (line == null || line.startsWith("flightId,")) continue;
            String where = FLIGHTS_FILE + " line " + (i + 1);
            try {
                List<String> f = splitCsv(line);
                if (f.size() != 12) throw new IllegalArgumentException("expected 12 columns, found " + f.size());
                long dep = Long.parseLong(f.get(7).trim());
                Flight.parseTimestamp(dep);                       // validate yyyyMMddHHmm format
                int duration = Integer.parseInt(f.get(8).trim());
                double price = Double.parseDouble(f.get(9).trim());
                int rows = Integer.parseInt(f.get(10).trim());
                int cols = Integer.parseInt(f.get(11).trim());
                if (duration <= 0 || price < 0) throw new IllegalArgumentException("invalid duration or price");
                if (rows <= 0 || cols < 1 || cols > 26) throw new IllegalArgumentException("invalid seat layout " + rows + "x" + cols);

                Airport origin = new Airport(f.get(1), f.get(2), f.get(3));
                Airport dest = new Airport(f.get(4), f.get(5), f.get(6));
                Flight flight = new Flight(f.get(0), origin, dest, dep, duration, price, rows, cols);
                if (flightService.findFlightById(flight.getFlightId()) != null)
                    throw new IllegalArgumentException("duplicate flight ID " + flight.getFlightId());
                flightService.addFlight(flight);
                flightService.getAirports().putIfAbsent(origin.getCode(), origin);
                flightService.getAirports().putIfAbsent(dest.getCode(), dest);
                rep.flights++;
            } catch (RuntimeException e) {
                rep.warnings.add(where + ": " + e.getMessage());
            }
        }
    }

    // ---- tickets.csv / waitlist.csv (matches toCsvLine() format without surrounding quotes)

    private static final class TicketRow {
        String where, ticketId, passengerId, name, phone, flightId, seat; int seatClass;
    }

    private static final class WaitRow {
        String where, requestId, passengerId, name, phone, flightId; int seatClass; long sequence;
    }

    /**
     * Leading columns (id, passengerId) and trailing columns have fixed counts; the middle holds "name,phone".
     * Anchoring from the right ensures names containing commas (e.g., "Nguyen, Van A") are parsed correctly.
     */
    private static List<TicketRow> readTicketRows(Path file, LoadReport rep) throws IOException {
        List<TicketRow> out = new ArrayList<>();
        if (!Files.exists(file)) return out;
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        for (int i = 0; i < lines.size(); i++) {
            String line = clean(lines.get(i), i);
            if (line == null || line.startsWith("ticketId,")) continue;
            String where = TICKETS_FILE + " line " + (i + 1);
            try {
                String[] f = line.split(",", -1);
                int n = f.length;
                if (n < 8) throw new IllegalArgumentException("expected at least 8 columns, found " + n);
                TicketRow r = new TicketRow();
                r.where = where;
                r.ticketId = f[0].trim();
                r.passengerId = f[1].trim();
                r.name = String.join(",", java.util.Arrays.copyOfRange(f, 2, Math.max(2, n - 5))).trim();
                r.phone = f[n - 5].trim();
                r.flightId = f[n - 4].trim().toUpperCase();
                r.seat = f[n - 3].trim().toUpperCase();
                r.seatClass = Integer.parseInt(f[n - 2].trim());
                String status = f[n - 1].trim();
                if (r.ticketId.isEmpty() || r.passengerId.isEmpty()) throw new IllegalArgumentException("missing ticket ID or passenger ID");
                if (r.seatClass < 1 || r.seatClass > 3) throw new IllegalArgumentException("seat class must be 1-3");
                if (!status.equals(Ticket.Status.CONFIRMED.name())) continue;   // skip cancelled tickets
                out.add(r);
            } catch (RuntimeException e) {
                rep.warnings.add(where + ": " + e.getMessage());
            }
        }
        return out;
    }

    private static List<WaitRow> readWaitRows(Path file, LoadReport rep) throws IOException {
        List<WaitRow> out = new ArrayList<>();
        if (!Files.exists(file)) return out;
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        for (int i = 0; i < lines.size(); i++) {
            String line = clean(lines.get(i), i);
            if (line == null || line.startsWith("requestId,")) continue;
            String where = WAITLIST_FILE + " line " + (i + 1);
            try {
                String[] f = line.split(",", -1);
                int n = f.length;
                if (n < 7) throw new IllegalArgumentException("expected at least 7 columns, found " + n);
                WaitRow r = new WaitRow();
                r.where = where;
                r.requestId = f[0].trim();
                r.passengerId = f[1].trim();
                r.name = String.join(",", java.util.Arrays.copyOfRange(f, 2, Math.max(2, n - 4))).trim();
                r.phone = f[n - 4].trim();
                r.flightId = f[n - 3].trim().toUpperCase();
                r.seatClass = Integer.parseInt(f[n - 2].trim());
                r.sequence = Long.parseLong(f[n - 1].trim());
                if (r.requestId.isEmpty() || r.passengerId.isEmpty()) throw new IllegalArgumentException("missing request ID or passenger ID");
                if (r.seatClass < 1 || r.seatClass > 3) throw new IllegalArgumentException("seat class must be 1-3");
                if (r.sequence <= 0) throw new IllegalArgumentException("sequence must be > 0");
                out.add(r);
            } catch (RuntimeException e) {
                rep.warnings.add(where + ": " + e.getMessage());
            }
        }
        return out;
    }

    /**
     * BookingService only exposes registerPassenger(name, phone) and auto-assigns P1, P2, ... sequentially.
     * To keep each passenger's exact passengerId from the CSV (and avoid future ID collisions), we register
     * passengers in ascending ID order and fill missing slots with placeholders. This also keeps phone lookup intact.
     */
    private static Map<String, Passenger> rebuildPassengers(List<TicketRow> tickets, List<WaitRow> waits,
                                                            BookingService booking, LoadReport rep) {
        Map<String, String[]> info = new HashMap<>();   // passengerId -> {name, phone}
        for (TicketRow r : tickets) info.putIfAbsent(r.passengerId, new String[]{r.name, r.phone});
        for (WaitRow r : waits) info.putIfAbsent(r.passengerId, new String[]{r.name, r.phone});

        List<String> ids = new ArrayList<>(info.keySet());
        FlightSorter.mergeSort(ids, (a, b) -> {
            int c = Long.compare(numberOf(a), numberOf(b));
            return c != 0 ? c : a.compareTo(b);
        });

        Map<String, Passenger> result = new HashMap<>();
        long counter = 0;   // highest sequence number issued by BookingService so far
        for (String id : ids) {
            String[] nv = info.get(id);
            long want = id.matches("P\\d+") ? numberOf(id) : -1;
            if (want > 0 && want - counter - 1 <= MAX_PASSENGER_ID_GAP) {
                while (counter < want - 1) {
                    counter++;
                    booking.registerPassenger("(reserved)", "__reserved_" + counter);
                }
                Passenger p = booking.registerPassenger(nv[0], nv[1]);
                counter = Math.max(counter, numberOf(p.getPassengerId()));
                if (!p.getPassengerId().equals(id))
                    rep.warnings.add("Passenger " + id + " shares phone/name with " + p.getPassengerId() + " and was merged.");
                result.put(id, p);
            } else {
                // Non-standard ID (not P<number>) or gap too large: preserve ID directly without advancing counter.
                result.put(id, new Passenger(id, nv[0], nv[1]));
            }
        }
        return result;
    }

    // ================================================================== CSV Utilities

    /** Strips UTF-8 BOM on line 0 and ignores blank or '#' comment lines. Returns null if the line should be skipped. */
    private static String clean(String line, int index) {
        if (index == 0 && line.startsWith("\uFEFF")) line = line.substring(1);
        String t = line.trim();
        return t.isEmpty() || t.startsWith("#") ? null : t;
    }

    /** Wraps value in quotes if it contains a comma, double quote, or newline. */
    private static String esc(String s) {
        if (s == null) return "";
        if (s.indexOf(',') < 0 && s.indexOf('"') < 0 && s.indexOf('\n') < 0 && s.indexOf('\r') < 0) return s;
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    /** Splits a CSV line while respecting double-quoted fields. */
    static List<String> splitCsv(String line) {
        List<String> out = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (quoted) {
                if (ch == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') { sb.append('"'); i++; }
                    else quoted = false;
                } else sb.append(ch);
            } else if (ch == '"') quoted = true;
            else if (ch == ',') { out.add(sb.toString()); sb.setLength(0); }
            else sb.append(ch);
        }
        out.add(sb.toString());
        return out;
    }

    /** Extracts the numeric part of an ID ("TK1005" -> 1005, "P12" -> 12); returns Long.MAX_VALUE if none. */
    private static long numberOf(String id) {
        try { return Long.parseLong(id.replaceAll("\\D", "")); }
        catch (NumberFormatException e) { return Long.MAX_VALUE; }
    }
}