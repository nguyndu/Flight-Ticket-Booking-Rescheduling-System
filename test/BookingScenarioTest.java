import benchmark.BookingBenchmark;
import dsa.*;
import models.*;
import services.*;

import java.util.List;

/** Console tests for the TV2 part (no JUnit needed). Run: java -cp out BookingScenarioTest */
public class BookingScenarioTest {
    static int pass = 0, fail = 0;

    static void check(String name, boolean cond) {
        if (cond) pass++; else fail++;
        System.out.println((cond ? "PASS  " : "FAIL  ") + name);
    }

    public static void main(String[] args) {
        // ---- CustomHashMap + rehash
        CustomHashMap<String, Integer> m = new CustomHashMap<>();
        for (int i = 0; i < 1000; i++) m.put("k" + i, i);
        boolean allFound = true;
        for (int i = 0; i < 1000; i++) if (m.get("k" + i) == null || m.get("k" + i) != i) allFound = false;
        check("HashMap: all 1000 keys retrievable after several rehashes", allFound && m.size() == 1000);
        check("HashMap: rehash happened & load factor <= 0.75", m.rehashCount() > 0 && m.loadFactor() <= 0.75);
        m.put("k5", 99);
        check("HashMap: overwriting a key does not increase size", m.size() == 1000 && m.get("k5") == 99);
        check("HashMap: remove", m.remove("k7") == 7 && m.get("k7") == null && m.size() == 999);

        // ---- MinHeap priority order
        Passenger px = new Passenger("PX", "X", "0");
        WaitlistMinHeap h = new WaitlistMinHeap();
        WaitlistRequest eco1 = new WaitlistRequest(px, "F", 3), biz = new WaitlistRequest(px, "F", 1),
                eco2 = new WaitlistRequest(px, "F", 3), prem = new WaitlistRequest(px, "F", 2);
        h.insert(eco1); h.insert(biz); h.insert(eco2); h.insert(prem);
        check("Heap: Business -> Premium -> early Economy -> late Economy",
                h.extractMin() == biz && h.extractMin() == prem && h.extractMin() == eco1 && h.extractMin() == eco2);
        h.insert(eco1); h.insert(biz);
        check("Heap: remove by id", h.remove(eco1.getRequestId()) && h.size() == 1 && h.peek() == biz);

        // ---- Business scenario on the small flight VN101 (2x3 = 6 seats)
        FlightService fs = new FlightService();
        fs.loadDemoFlights();
        BookingService bs = new BookingService(fs::findFlightById);
        Passenger[] ps = new Passenger[8];
        for (int i = 0; i < 8; i++) ps[i] = bs.registerPassenger("Khach" + (i + 1), "09000" + i);
        check("registerPassenger returns the same object for the same phone", bs.registerPassenger("Khac", "090000") == ps[0]);

        BookingService.Result[] r = new BookingService.Result[6];
        for (int i = 0; i < 6; i++) r[i] = bs.bookTicket(ps[i], "VN101", 3, null);
        boolean allOk = true;
        for (BookingService.Result x : r) allOk &= x.success && x.ticket != null;
        check("Book all 6 tickets on VN101", allOk && bs.getTicketCount() == 6);

        BookingService.Result w1 = bs.bookTicket(ps[6], "VN101", 3, null);
        BookingService.Result w2 = bs.bookTicket(ps[7], "VN101", 1, null);
        check("Flight full -> goes to the waitlist", w1.waitlisted != null && w2.waitlisted != null && bs.getWaitlist("VN101").size() == 2);
        check("Waitlist: Business ranks before Economy even if registered later",
                bs.getWaitlist("VN101").get(0).getPassenger() == ps[7]);
        check("Requested seat already taken -> error", !bs.bookTicket(ps[6], "VN101", 3, "1A").success);

        Ticket moving = r[0].ticket;
        String oldSeat = moving.getSeatCode();
        BookingService.Result rs = bs.rescheduleTicket(moving.getTicketId(), "VN201", null);
        check("Reschedule to VN201 succeeds", rs.success && moving.getFlightId().equals("VN201"));
        check("Business passenger auto-promoted from the waitlist into the freed seat",
                rs.promotedTicket != null && rs.promotedTicket.getPassenger() == ps[7]
                        && rs.promotedTicket.getSeatCode().equals(oldSeat) && bs.getWaitlist("VN101").size() == 1);
        check("New seat on VN201 is reserved", !bs.getSeatMap("VN201").isAvailable(moving.getSeatCode()));

        String movedSeat = moving.getSeatCode();
        BookingService.Result un = bs.undoLastAction();
        check("Undo reschedule: ticket back on the old flight/seat", un.success && moving.getFlightId().equals("VN101") && moving.getSeatCode().equals(oldSeat));
        check("Undo reschedule: promoted ticket revoked & passenger back at the head of the waitlist",
                bs.getTicket(rs.promotedTicket.getTicketId()) == null && bs.getWaitlist("VN101").size() == 2
                        && bs.getWaitlist("VN101").get(0).getPassenger() == ps[7]);
        check("Undo reschedule: VN201 seat released", bs.getSeatMap("VN201").isAvailable(movedSeat));

        // Cancel -> promote -> undo
        BookingService.Result cx = bs.cancelTicket(r[1].ticket.getTicketId());
        check("Cancelling a ticket promotes a waiting passenger", cx.success && cx.promotedTicket != null && bs.getTicket(r[1].ticket.getTicketId()) == null);
        bs.undoLastAction();
        check("Undo cancel: ticket restored, waitlist restored",
                bs.getTicket(r[1].ticket.getTicketId()) != null && bs.getWaitlist("VN101").size() == 2);

        // Undo waitlist & undo booking
        bs.undoLastAction(); // LIFO: the next action is the WAITLIST entry of the Business passenger (ps[7])
        check("Undo waitlist entry: waitlist shrinks to 1", bs.getWaitlist("VN101").size() == 1);
        check("Rescheduling with an invalid/taken seat -> error", !bs.rescheduleTicket(r[2].ticket.getTicketId(), "VN102", "9Z").success);

        // Exhaust the undo stack
        int guard = 0;
        while (bs.getUndoDepth() > 0 && guard++ < 100) bs.undoLastAction();
        check("Undo everything -> no tickets left", bs.getTicketCount() == 0 && bs.getWaitlist("VN101").isEmpty());
        check("Undo on empty stack -> error", !bs.undoLastAction().success);

        // ---- Benchmark runs
        List<String[]> rows = BookingBenchmark.run(1000);
        check("Benchmark returns 3 result rows", rows.size() == 3);

        System.out.println("\nResult: " + pass + " PASS, " + fail + " FAIL");
        if (fail > 0) System.exit(1);
    }
}
