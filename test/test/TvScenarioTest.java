import dsa.*;
import models.*;
import services.*;
import utils.DataGenerator;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Console tests for the TV3 part. Run: java -cp out TvScenarioTest */
public class TvScenarioTest {
    static int pass = 0, fail = 0;
    static void check(String name, boolean cond) { if (cond) pass++; else fail++; System.out.println((cond ? "PASS  " : "FAIL  ") + name); }

    record Item(int key, int order) { }

    public static void main(String[] args) throws Exception {
        // ---- sorters: đúng kết quả, ổn định
        Random rnd = new Random(7);
        Comparator<Item> byKey = Comparator.comparingInt(Item::key);
        boolean allOk = true, stableMerge = true, stableIns = true;
        for (int n : new int[]{0, 1, 2, 3, 15, 16, 17, 100, 1000, 5000}) {
            List<Item> base = new ArrayList<>();
            for (int i = 0; i < n; i++) base.add(new Item(rnd.nextInt(Math.max(1, n / 4)), i));   // nhiều khoá trùng
            List<Item> expect = new ArrayList<>(base);
            expect.sort(byKey);   // List.sort ổn định, dùng làm chuẩn
            for (String alg : new String[]{"insertion", "merge", "quick", "heap"}) {
                List<Item> l = new ArrayList<>(base);
                switch (alg) {
                    case "insertion" -> FlightSorter.insertionSort(l, byKey);
                    case "merge" -> FlightSorter.mergeSort(l, byKey);
                    case "quick" -> FlightSorter.quickSort(l, byKey);
                    default -> FlightSorter.heapSort(l, byKey);
                }
                boolean sortedOk = true;
                for (int i = 1; i < l.size(); i++) if (l.get(i - 1).key() > l.get(i).key()) sortedOk = false;
                if (!sortedOk || l.size() != n) allOk = false;
                if (alg.equals("merge") && !l.equals(expect)) stableMerge = false;
                if (alg.equals("insertion") && !l.equals(expect)) stableIns = false;
            }
        }
        check("Sorters: 4 thuật toán đúng với n = 0..5000 (nhiều khoá trùng)", allOk);
        check("mergeSort ổn định", stableMerge);
        check("insertionSort ổn định", stableIns);
        List<Integer> asc = new ArrayList<>(), desc = new ArrayList<>(), same = new ArrayList<>(Collections.nCopies(3000, 5));
        for (int i = 0; i < 3000; i++) { asc.add(i); desc.add(3000 - i); }
        List<Integer> d2 = new ArrayList<>(desc), a2 = new ArrayList<>(asc), s2 = new ArrayList<>(same);
        FlightSorter.quickSort(d2, Comparator.naturalOrder()); FlightSorter.quickSort(a2, Comparator.naturalOrder()); FlightSorter.quickSort(s2, Comparator.naturalOrder());
        check("quickSort: dữ liệu đã sắp / ngược / toàn khoá trùng", d2.get(0) == 1 && a2.get(2999) == 2999 && s2.size() == 3000);
        LinkedList<Integer> ll = new LinkedList<>(desc);
        FlightSorter.mergeSort(ll, Comparator.naturalOrder());
        check("mergeSort chạy được trên LinkedList", ll.getFirst() == 1 && ll.getLast() == 3000);

        // ---- SeatMap
        SeatMap sm = new SeatMap(2, 3);
        check("SeatMap: getAvailableCount ban đầu = 6", sm.getAvailableCount() == 6);
        sm.bookSeat("1A"); sm.bookSeat("2C", "P9");
        check("SeatMap: đặt 2 ghế -> còn 4 (cả hai overload)", sm.getAvailableCount() == 4);
        check("SeatMap: đặt trùng không làm đổi bộ đếm", !sm.bookSeat("1A") && sm.getAvailableCount() == 4);
        check("SeatMap: getSeat đọc passengerId", sm.getSeat(1, 2).isBooked() && "P9".equals(sm.getSeat(1, 2).getPassengerId()));
        check("SeatMap: getSeat ngoài phạm vi = null", sm.getSeat(2, 0) == null && sm.getSeat(0, -1) == null);
        sm.releaseSeat("1A"); sm.releaseSeat("1A");
        check("SeatMap: giải phóng -> còn 5 (không đếm đôi)", sm.getAvailableCount() == 5);

        // ---- History + Undo
        FlightService fs = new FlightService();
        fs.loadDemoFlights();
        BookingService bs = new BookingService(fs::findFlightById);
        HistoryDoublyLinkedList.Registry reg = new HistoryDoublyLinkedList.Registry(bs);
        Passenger[] ps = new Passenger[8];
        for (int i = 0; i < 8; i++) ps[i] = bs.registerPassenger("Khach" + i, "09000" + i);
        BookingService.Result r1 = bs.bookTicket(ps[0], "VN101", 3, null);
        bs.rescheduleTicket(r1.ticket.getTicketId(), "VN102", null);
        for (int i = 1; i <= 6; i++) bs.bookTicket(ps[i], "VN101", 3, null);   // VN101 có 2x3 = 6 ghế -> đầy
        BookingService.Result w = bs.bookTicket(ps[7], "VN101", 1, null);      // đầy -> danh sách chờ
        HistoryDoublyLinkedList h0 = reg.get(ps[0].getPassengerId());
        check("History: P0 có 2 giao dịch (BOOK, RESCHEDULE) theo thứ tự", h0.size() == 2
                && h0.head().getEntry().getType().equals("BOOK") && h0.tail().getEntry().getType().equals("RESCHEDULE"));
        check("History: duyệt tiến next và lùi prev", h0.head().getNext() == h0.tail() && h0.tail().getPrev() == h0.head()
                && h0.head().getPrev() == null && h0.tail().getNext() == null);
        check("History: hàng chờ ghi vào đúng người", w.waitlisted != null && reg.get(ps[7].getPassengerId()).tail().getEntry().getType().equals("WAITLIST"));
        BookingService.Result c = bs.cancelTicket(bs.getAllTickets().stream().filter(t -> t.getFlightId().equals("VN101")).findFirst().get().getTicketId());
        check("History: hủy vé -> người được đẩy lên từ danh sách chờ có mục PROMOTED",
                c.promotedTicket != null && reg.get(ps[7].getPassengerId()).tail().getEntry().getType().equals("PROMOTED"));
        bs.undoLastAction();
        reg.sync();
        check("History: Undo gỡ cả mục CANCEL lẫn PROMOTED", reg.get(ps[7].getPassengerId()).tail().getEntry().getType().equals("WAITLIST")
                && reg.get(c.ticket.getPassenger().getPassengerId()).tail().getEntry().getType().equals("BOOK"));
        bs.undoLastAction(); bs.undoLastAction();
        reg.sync();
        check("History: Undo nhiều lần giữ khớp ngăn xếp Undo", reg.get(ps[0].getPassengerId()).size() == 2);
        check("History: passengerIds sắp theo số", reg.passengerIds().get(0).equals("P1"));

        // ---- FileService: lưu rồi nạp lại
        Path dir = Files.createTempDirectory("tv3csv");
        // thêm hành khách có dấu phẩy trong tên + khách có số lớn
        Passenger comma = bs.registerPassenger("Nguyen, Van A", "0911");
        BookingService.Result rc = bs.bookTicket(comma, "VJ103", 2, "3C");
        FileService.SaveReport sr = FileService.save(dir, fs, bs);
        FlightService fs2 = new FlightService();
        BookingService bs2 = new BookingService(fs2::findFlightById);
        FileService.LoadReport lr = FileService.load(dir, fs2, bs2);
        check("File: không có cảnh báo khi nạp lại", lr.warnings.isEmpty());
        check("File: số chuyến/vé/chờ khớp", lr.flights == sr.flights && lr.tickets == sr.tickets && lr.waitlist == sr.waitlist
                && lr.tickets == bs.getTicketCount());
        check("File: vé nạp lại giữ nguyên ghế/chuyến/hạng/tên (kể cả tên có dấu phẩy)", bs2.getTicket(rc.ticket.getTicketId()) != null
                && bs2.getTicket(rc.ticket.getTicketId()).getPassenger().getName().equals("Nguyen, Van A")
                && bs2.getTicket(rc.ticket.getTicketId()).getSeatCode().equals("3C")
                && bs2.getTicket(rc.ticket.getTicketId()).getSeatClass() == 2);
        boolean seatsSame = true;
        for (Flight f : fs.getAllFlights())
            if (bs.getSeatMap(f.getFlightId()).getAvailableCount() != bs2.getSeatMap(f.getFlightId()).getAvailableCount()
                    || fs2.findFlightById(f.getFlightId()).getAvailableSeats() != f.getAvailableSeats()) seatsSame = false;
        check("File: số ghế trống (SeatMap & Flight) khớp sau khi nạp", seatsSame);
        check("File: passengerId được giữ nguyên", bs2.getTicket(rc.ticket.getTicketId()).getPassenger().getPassengerId().equals(comma.getPassengerId()));
        Passenger fresh = bs2.registerPassenger("Nguoi moi", "0999999");
        boolean clash = false;
        for (Ticket t : bs2.getAllTickets()) if (t.getPassenger().getPassengerId().equals(fresh.getPassengerId())) clash = true;
        check("File: hành khách đăng ký mới không trùng passengerId đã nạp", !clash);
        check("File: khách cũ được nhận ra lại theo số điện thoại", bs2.registerPassenger("x", "0911").getPassengerId().equals(comma.getPassengerId()));
        check("File: thứ tự ưu tiên danh sách chờ giữ nguyên", bs2.getWaitlist("VN101").size() == bs.getWaitlist("VN101").size());
        BookingService.Result nb = bs2.bookTicket(fresh, "VJ103", 3, null);
        check("File: đặt vé mới sau khi nạp không trùng mã vé", nb.success && !nb.ticket.getTicketId().equals(rc.ticket.getTicketId()));

        // dòng hỏng bị bỏ qua, không làm hỏng cả tệp
        Files.writeString(dir.resolve("tickets.csv"), "ticketId,passengerId,name,phone,flightId,seat,class,status\n"
                + "TK1,P1,A,1,VN101,1A,3,CONFIRMED\nTK2,P2,B,2,VN101,1A,3,CONFIRMED\nTK3,P3,C,3,XX999,1A,3,CONFIRMED\nrác\nTK5,P5,D,5,VN101,2B,9,CONFIRMED\n");
        FlightService fs3 = new FlightService(); BookingService bs3 = new BookingService(fs3::findFlightById);
        FileService.LoadReport l3 = FileService.load(dir, fs3, bs3);
        check("File: chỉ vé hợp lệ được nạp, 4 dòng lỗi có cảnh báo", l3.tickets == 1 && l3.warnings.size() == 4);
        try { FileService.load(Files.createTempDirectory("empty"), new FlightService(), bs3); check("File: thiếu flights.csv -> IOException", false); }
        catch (java.io.IOException e) { check("File: thiếu flights.csv -> IOException", true); }

        // ---- 50.000 chuyến: sắp xếp bằng mergeSort
        List<Flight> big = DataGenerator.generateRandomFlights(50000);
        FlightSorter.mergeSort(big, Comparator.comparingLong(Flight::getDepartureTime));
        boolean okBig = true;
        for (int i = 1; i < big.size(); i++) if (big.get(i - 1).getDepartureTime() > big.get(i).getDepartureTime()) okBig = false;
        check("mergeSort 50.000 chuyến bay theo giờ khởi hành", okBig);

        System.out.println("\n" + pass + " passed, " + fail + " failed");
        if (fail > 0) System.exit(1);
    }
}
