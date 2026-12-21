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
 * Đọc / ghi dữ liệu ra 3 tệp CSV (UTF-8) trong một thư mục:
 *   flights.csv   chuyến bay (kèm sân bay đi/đến và kích thước sơ đồ ghế)
 *   tickets.csv   vé đang hiệu lực            (Ticket.toCsvLine())
 *   waitlist.csv  yêu cầu trong danh sách chờ (WaitlistRequest.toCsvLine())
 *
 * Nạp dữ liệu dùng BookingService.restoreTicket(...) / restoreWaitlist(...) nên sơ đồ ghế, bộ đếm ghế trống của
 * chuyến bay, bộ đếm mã vé và hàng đợi ưu tiên được dựng lại đúng. Nên nạp vào FlightService + BookingService MỚI.
 * Dòng lỗi không làm hỏng cả tệp: bị bỏ qua và ghi vào LoadReport.warnings.
 */
public final class FileService {
    public static final String FLIGHTS_FILE = "flights.csv";
    public static final String TICKETS_FILE = "tickets.csv";
    public static final String WAITLIST_FILE = "waitlist.csv";

    private static final String FLIGHTS_HEADER =
            "flightId,originCode,originName,originCity,destCode,destName,destCity,departureTime,durationMinutes,basePrice,rows,cols";
    private static final String TICKETS_HEADER = "ticketId,passengerId,name,phone,flightId,seat,class,status";
    private static final String WAITLIST_HEADER = "requestId,passengerId,name,phone,flightId,class,sequence";

    /** Dựng lại id hành khách theo thứ tự P1, P2, ...; không điền khoảng trống quá lớn (tệp hỏng). */
    private static final int MAX_PASSENGER_ID_GAP = 100_000;

    private FileService() { }

    // ================================================================== báo cáo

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
            return flights + " chuyến bay, " + tickets + " vé, " + waitlist + " yêu cầu chờ"
                    + (warnings.isEmpty() ? "" : " (" + warnings.size() + " dòng bị bỏ qua)");
        }
    }

    // ================================================================== ghi

    /** Ghi flights.csv, tickets.csv, waitlist.csv vào dir (tự tạo thư mục nếu chưa có). */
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

        // Vé: sắp theo mã (TK1002 trước TK1010) để tệp ổn định giữa các lần lưu.
        List<Ticket> tickets = new ArrayList<>(booking.getAllTickets());
        FlightSorter.mergeSort(tickets, (a, b) -> {
            int c = Long.compare(numberOf(a.getTicketId()), numberOf(b.getTicketId()));
            return c != 0 ? c : a.getTicketId().compareTo(b.getTicketId());
        });
        List<String> ticketLines = new ArrayList<>();
        ticketLines.add(TICKETS_HEADER);
        for (Ticket t : tickets) ticketLines.add(t.toCsvLine());

        // Danh sách chờ: từng chuyến, theo thứ tự ưu tiên (getWaitlist trả về đã sắp).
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

    // ================================================================== đọc

    /**
     * Đọc 3 tệp trong dir và nạp vào flightService / booking.
     * flights.csv là bắt buộc (thiếu -> IOException); tickets.csv và waitlist.csv thiếu thì coi như rỗng.
     */
    public static LoadReport load(Path dir, FlightService flightService, BookingService booking) throws IOException {
        LoadReport rep = new LoadReport();
        loadFlights(dir.resolve(FLIGHTS_FILE), flightService, rep);

        // Bước 1: đọc thô vé và yêu cầu chờ để biết có những hành khách nào.
        List<TicketRow> ticketRows = readTicketRows(dir.resolve(TICKETS_FILE), rep);
        List<WaitRow> waitRows = readWaitRows(dir.resolve(WAITLIST_FILE), rep);

        // Bước 2: dựng lại hành khách với đúng passengerId cũ.
        Map<String, Passenger> passengers = rebuildPassengers(ticketRows, waitRows, booking, rep);

        // Bước 3: nạp vé (restoreTicket đặt lại ghế, giảm bộ đếm ghế trống, nâng bộ đếm mã vé).
        Set<String> seenTickets = new HashSet<>();
        for (TicketRow r : ticketRows) {
            if (!seenTickets.add(r.ticketId)) { rep.warnings.add(r.where + ": trùng mã vé " + r.ticketId); continue; }
            if (flightService.findFlightById(r.flightId) == null) {
                rep.warnings.add(r.where + ": chuyến bay " + r.flightId + " không tồn tại"); continue;
            }
            Ticket t = new Ticket(r.ticketId, passengers.get(r.passengerId), r.flightId, r.seat, r.seatClass);
            try {
                if (booking.restoreTicket(t)) rep.tickets++;
                else rep.warnings.add(r.where + ": ghế " + r.seat + " của " + r.flightId + " đã có người hoặc không tồn tại");
            } catch (RuntimeException e) {
                rep.warnings.add(r.where + ": " + e.getMessage());
            }
        }

        // Bước 4: nạp danh sách chờ (giữ nguyên sequence => giữ nguyên thứ tự ưu tiên ban đầu).
        Set<String> seenReq = new HashSet<>();
        for (WaitRow r : waitRows) {
            if (!seenReq.add(r.requestId)) { rep.warnings.add(r.where + ": trùng mã yêu cầu " + r.requestId); continue; }
            if (flightService.findFlightById(r.flightId) == null) {
                rep.warnings.add(r.where + ": chuyến bay " + r.flightId + " không tồn tại"); continue;
            }
            booking.restoreWaitlist(new WaitlistRequest(passengers.get(r.passengerId), r.flightId, r.seatClass, r.sequence));
            rep.waitlist++;
        }
        return rep;
    }

    // ---- flights.csv

    private static void loadFlights(Path file, FlightService flightService, LoadReport rep) throws IOException {
        if (!Files.exists(file)) throw new IOException("Không tìm thấy " + file.getFileName() + " trong " + file.getParent());
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        for (int i = 0; i < lines.size(); i++) {
            String line = clean(lines.get(i), i);
            if (line == null || line.startsWith("flightId,")) continue;
            String where = FLIGHTS_FILE + " dòng " + (i + 1);
            try {
                List<String> f = splitCsv(line);
                if (f.size() != 12) throw new IllegalArgumentException("cần 12 cột, có " + f.size());
                long dep = Long.parseLong(f.get(7).trim());
                Flight.parseTimestamp(dep);                       // kiểm tra định dạng yyyyMMddHHmm
                int duration = Integer.parseInt(f.get(8).trim());
                double price = Double.parseDouble(f.get(9).trim());
                int rows = Integer.parseInt(f.get(10).trim());
                int cols = Integer.parseInt(f.get(11).trim());
                if (duration <= 0 || price < 0) throw new IllegalArgumentException("thời lượng/giá không hợp lệ");
                if (rows <= 0 || cols < 1 || cols > 26) throw new IllegalArgumentException("sơ đồ ghế không hợp lệ " + rows + "x" + cols);

                Airport origin = new Airport(f.get(1), f.get(2), f.get(3));
                Airport dest = new Airport(f.get(4), f.get(5), f.get(6));
                Flight flight = new Flight(f.get(0), origin, dest, dep, duration, price, rows, cols);
                if (flightService.findFlightById(flight.getFlightId()) != null)
                    throw new IllegalArgumentException("trùng mã chuyến " + flight.getFlightId());
                flightService.addFlight(flight);
                flightService.getAirports().putIfAbsent(origin.getCode(), origin);
                flightService.getAirports().putIfAbsent(dest.getCode(), dest);
                rep.flights++;
            } catch (RuntimeException e) {
                rep.warnings.add(where + ": " + e.getMessage());
            }
        }
    }

    // ---- tickets.csv / waitlist.csv (định dạng của toCsvLine(), không có dấu nháy)

    private static final class TicketRow {
        String where, ticketId, passengerId, name, phone, flightId, seat; int seatClass;
    }

    private static final class WaitRow {
        String where, requestId, passengerId, name, phone, flightId; int seatClass; long sequence;
    }

    /**
     * Cột đầu (id, passengerId) và các cột cuối có số lượng cố định; phần giữa là "tên,điện thoại".
     * Neo từ cuối nên tên có dấu phẩy ("Nguyễn, Văn A") vẫn đọc đúng.
     */
    private static List<TicketRow> readTicketRows(Path file, LoadReport rep) throws IOException {
        List<TicketRow> out = new ArrayList<>();
        if (!Files.exists(file)) return out;
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        for (int i = 0; i < lines.size(); i++) {
            String line = clean(lines.get(i), i);
            if (line == null || line.startsWith("ticketId,")) continue;
            String where = TICKETS_FILE + " dòng " + (i + 1);
            try {
                String[] f = line.split(",", -1);
                int n = f.length;
                if (n < 8) throw new IllegalArgumentException("cần ít nhất 8 cột, có " + n);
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
                if (r.ticketId.isEmpty() || r.passengerId.isEmpty()) throw new IllegalArgumentException("thiếu mã vé/hành khách");
                if (r.seatClass < 1 || r.seatClass > 3) throw new IllegalArgumentException("hạng ghế phải là 1-3");
                if (!status.equals(Ticket.Status.CONFIRMED.name())) continue;   // vé đã hủy: không khôi phục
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
            String where = WAITLIST_FILE + " dòng " + (i + 1);
            try {
                String[] f = line.split(",", -1);
                int n = f.length;
                if (n < 7) throw new IllegalArgumentException("cần ít nhất 7 cột, có " + n);
                WaitRow r = new WaitRow();
                r.where = where;
                r.requestId = f[0].trim();
                r.passengerId = f[1].trim();
                r.name = String.join(",", java.util.Arrays.copyOfRange(f, 2, Math.max(2, n - 4))).trim();
                r.phone = f[n - 4].trim();
                r.flightId = f[n - 3].trim().toUpperCase();
                r.seatClass = Integer.parseInt(f[n - 2].trim());
                r.sequence = Long.parseLong(f[n - 1].trim());
                if (r.requestId.isEmpty() || r.passengerId.isEmpty()) throw new IllegalArgumentException("thiếu mã yêu cầu/hành khách");
                if (r.seatClass < 1 || r.seatClass > 3) throw new IllegalArgumentException("hạng ghế phải là 1-3");
                if (r.sequence <= 0) throw new IllegalArgumentException("sequence phải > 0");
                out.add(r);
            } catch (RuntimeException e) {
                rep.warnings.add(where + ": " + e.getMessage());
            }
        }
        return out;
    }

    /**
     * BookingService chỉ có registerPassenger(name, phone) và tự cấp P1, P2, ... theo thứ tự gọi.
     * Để mỗi người giữ ĐÚNG passengerId trong tệp (và người đặt mới sau này không trùng id), đăng ký theo thứ tự id
     * tăng dần và đăng ký "chỗ giữ" cho các số bị thiếu. Việc này cũng giúp nhận ra lại khách cũ theo số điện thoại.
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
        long counter = 0;   // số thứ tự lớn nhất mà BookingService đã cấp
        for (String id : ids) {
            String[] nv = info.get(id);
            long want = id.matches("P\\d+") ? numberOf(id) : -1;
            if (want > 0 && want - counter - 1 <= MAX_PASSENGER_ID_GAP) {
                while (counter < want - 1) {
                    counter++;
                    booking.registerPassenger("(giữ chỗ)", "__reserved_" + counter);
                }
                Passenger p = booking.registerPassenger(nv[0], nv[1]);
                counter = Math.max(counter, numberOf(p.getPassengerId()));
                if (!p.getPassengerId().equals(id))
                    rep.warnings.add("Hành khách " + id + " trùng số điện thoại/tên với " + p.getPassengerId() + " nên được gộp.");
                result.put(id, p);
            } else {
                // Id không theo dạng P<số> (hoặc quá xa): giữ nguyên id từ tệp, không đi qua bộ đếm.
                result.put(id, new Passenger(id, nv[0], nv[1]));
            }
        }
        return result;
    }

    // ================================================================== tiện ích CSV

    /** Bỏ BOM ở dòng đầu, bỏ dòng trống và dòng chú thích '#'. Trả về null nếu dòng cần bỏ qua. */
    private static String clean(String line, int index) {
        if (index == 0 && line.startsWith("﻿")) line = line.substring(1);
        String t = line.trim();
        return t.isEmpty() || t.startsWith("#") ? null : t;
    }

    /** Đặt trong dấu nháy nếu giá trị chứa dấu phẩy, nháy kép hoặc xuống dòng. */
    private static String esc(String s) {
        if (s == null) return "";
        if (s.indexOf(',') < 0 && s.indexOf('"') < 0 && s.indexOf('\n') < 0 && s.indexOf('\r') < 0) return s;
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    /** Tách một dòng CSV có hỗ trợ trường đặt trong dấu nháy kép. */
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

    /** Số trong mã ("TK1005" -> 1005, "P12" -> 12); Long.MAX_VALUE nếu không có số. */
    private static long numberOf(String id) {
        try { return Long.parseLong(id.replaceAll("\\D", "")); }
        catch (NumberFormatException e) { return Long.MAX_VALUE; }
    }
}
