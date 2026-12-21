import benchmark.BookingBenchmark;
import dsa.*;
import models.*;
import services.*;

import java.util.List;

/** Console tests for the TV2 part (no JUnit needed). Run: java -cp out BookingScenarioTest */
public class BookingScenarioTest {
    // Tiny test harness (counters + check helper) instead of JUnit, so the test runs with plain java.
    static int pass = 0, fail = 0;

    // Counts the result and prints PASS/FAIL together with the test name.
    static void check(String name, boolean cond) {
        if (cond) pass++; else fail++;
        System.out.println((cond ? "PASS  " : "FAIL  ") + name);
    }

    public static void main(String[] args) {
        // ---- CustomHashMap + rehash
        // Insert 1000 keys: the table starts with 16 buckets, so this forces several rehashes.
        CustomHashMap<String, Integer> m = new CustomHashMap<>();
        for (int i = 0; i < 1000; i++) m.put("k" + i, i);
        // Every key must still be found after the table has been rebuilt several times.
        boolean allFound = true;
        for (int i = 0; i < 1000; i++) if (m.get("k" + i) == null || m.get("k" + i) != i) allFound = false;
        check("HashMap: all 1000 keys retrievable after several rehashes", allFound && m.size() == 1000);
        check("HashMap: rehash happened & load factor <= 0.75", m.rehashCount() > 0 && m.loadFactor() <= 0.75);
        m.put("k5", 99);
        check("HashMap: overwriting a key does not increase size", m.size() == 1000 && m.get("k5") == 99);
        check("HashMap: remove", m.remove("k7") == 7 && m.get("k7") == null && m.size() == 999);

        // ---- MinHeap priority order
        // Dummy passenger: the heap only looks at the class and the sequence number.
        Passenger px = new Passenger("PX", "X", "0");
        // Insert in mixed order; extractMin must return them sorted by (class, registration order).
        WaitlistMinHeap h = new WaitlistMinHeap();
        // Created in this order: eco1 (Economy), biz (Business), eco2 (Economy), prem (Premium).
        // Sequence numbers increase in creation order, so eco1 is earlier than eco2.
        WaitlistRequest eco1 = new WaitlistRequest(px, "F", 3), biz = new WaitlistRequest(px, "F", 1),
                eco2 = new WaitlistRequest(px, "F", 3), prem = new WaitlistRequest(px, "F", 2);
        h.insert(eco1); h.insert(biz); h.insert(eco2); h.insert(prem);
        check("Heap: Business -> Premium -> early Economy -> late Economy",
                h.extractMin() == biz && h.extractMin() == prem && h.extractMin() == eco1 && h.extractMin() == eco2);
        h.insert(eco1); h.insert(biz);
        check("Heap: remove by id", h.remove(eco1.getRequestId()) && h.size() == 1 && h.peek() == biz);

        // ---- Business scenario on the small flight VN101 (2x3 = 6 seats)
        // Uses TV1's real FlightService and its demo data (VN101 / VN102 have 2x3 seats, VN201 is a big flight).
        FlightService fs = new FlightService();
        fs.loadDemoFlights();
        // fs::findFlightById is a method reference that satisfies BookingService.FlightLookup (flight id -> Flight).
        BookingService bs = new BookingService(fs::findFlightById);
        // Record every action the service reports: used to check that each action carries the passengerId.
        java.util.List<BookingAction> seen = new java.util.ArrayList<>();
        bs.addActionListener(seen::add);
        // 8 passengers: 6 fill the plane, the other 2 (one Economy, one Business) must go to the waitlist.
        // Phone numbers 090000..090007 are unique, so every passenger is a different person.
        Passenger[] ps = new Passenger[8];
        for (int i = 0; i < 8; i++) ps[i] = bs.registerPassenger("Khach" + (i + 1), "09000" + i);
        check("registerPassenger returns the same object for the same phone", bs.registerPassenger("Khac", "090000") == ps[0]);

        // Keep the results: their tickets are used again in later steps.
        BookingService.Result[] r = new BookingService.Result[6];
        for (int i = 0; i < 6; i++) r[i] = bs.bookTicket(ps[i], "VN101", 3, null);
        boolean allOk = true;
        for (BookingService.Result x : r) allOk &= x.success && x.ticket != null;
        check("Book all 6 tickets on VN101", allOk && bs.getTicketCount() == 6);
        check("Flight free-seat counter synced: VN101 has no free seat after 6 bookings",
                !fs.findFlightById("VN101").hasAvailableSeat());
        check("BOOK action carries the passengerId", seen.size() == 6
                && seen.get(0).getType() == BookingAction.Type.BOOK && ps[0].getPassengerId().equals(seen.get(0).getPassengerId()));

        // Seats are full: passenger 7 (Economy) then passenger 8 (Business) join the waitlist.
        // Business must rank first even though it registered later.
        BookingService.Result w1 = bs.bookTicket(ps[6], "VN101", 3, null);
        BookingService.Result w2 = bs.bookTicket(ps[7], "VN101", 1, null);
        check("Flight full -> goes to the waitlist", w1.waitlisted != null && w2.waitlisted != null && bs.getWaitlist("VN101").size() == 2);
        check("Waitlist: Business ranks before Economy even if registered later",
                bs.getWaitlist("VN101").get(0).getPassenger() == ps[7]);
        check("WAITLIST action carries the passengerId", seen.get(7).getType() == BookingAction.Type.WAITLIST
                && ps[7].getPassengerId().equals(seen.get(7).getPassengerId()));
        check("Requested seat already taken -> error", !bs.bookTicket(ps[6], "VN101", 3, "1A").success);

        // Move the first passenger to VN201: their old VN101 seat should go straight to the head of the waitlist
        // (the Business passenger).
        Ticket moving = r[0].ticket;
        // Remember the old seat to check that the promoted passenger receives exactly this seat.
        String oldSeat = moving.getSeatCode();
        // null = no seat preference, so the seat on VN201 is chosen automatically.
        BookingService.Result rs = bs.rescheduleTicket(moving.getTicketId(), "VN201", null);
        check("Reschedule to VN201 succeeds", rs.success && moving.getFlightId().equals("VN201"));
        check("RESCHEDULE action carries the passengerId",
                seen.get(seen.size() - 1).getType() == BookingAction.Type.RESCHEDULE
                        && moving.getPassenger().getPassengerId().equals(seen.get(seen.size() - 1).getPassengerId()));
        check("Business passenger auto-promoted from the waitlist into the freed seat",
                rs.promotedTicket != null && rs.promotedTicket.getPassenger() == ps[7]
                        && rs.promotedTicket.getSeatCode().equals(oldSeat) && bs.getWaitlist("VN101").size() == 1);
        check("New seat on VN201 is reserved", !bs.getSeatMap("VN201").isAvailable(moving.getSeatCode()));

        // Undo must put everything back: the ticket, the old seat, and the promoted passenger's place in the waitlist.
        String movedSeat = moving.getSeatCode();
        BookingService.Result un = bs.undoLastAction();
        check("Undo reschedule: ticket back on the old flight/seat", un.success && moving.getFlightId().equals("VN101") && moving.getSeatCode().equals(oldSeat));
        check("Undo reschedule: promoted ticket revoked & passenger back at the head of the waitlist",
                bs.getTicket(rs.promotedTicket.getTicketId()) == null && bs.getWaitlist("VN101").size() == 2
                        && bs.getWaitlist("VN101").get(0).getPassenger() == ps[7]);
        check("Undo reschedule: VN201 seat released", bs.getSeatMap("VN201").isAvailable(movedSeat));

        // Cancel -> promote -> undo
        // Cancelling also frees a seat, so the waitlist head is promoted; Undo must reverse that as well.
        BookingService.Result cx = bs.cancelTicket(r[1].ticket.getTicketId());
        check("Cancelling a ticket promotes a waiting passenger", cx.success && cx.promotedTicket != null && bs.getTicket(r[1].ticket.getTicketId()) == null);
        bs.undoLastAction();
        check("Undo cancel: ticket restored, waitlist restored",
                bs.getTicket(r[1].ticket.getTicketId()) != null && bs.getWaitlist("VN101").size() == 2);

        // Undo waitlist & undo booking
        bs.undoLastAction(); // LIFO: the next action is the WAITLIST entry of the Business passenger (ps[7])
        check("Undo waitlist entry: waitlist shrinks to 1", bs.getWaitlist("VN101").size() == 1);

        // Flight ids are normalised (trim + upper case) in bookTicket / getSeatMap / getWaitlist.
        check("Flight id is normalised: getSeatMap/getWaitlist accept ' vn101 '",
                bs.getSeatMap(" vn101 ") == bs.getSeatMap("VN101") && bs.getWaitlist(" vn101 ").size() == bs.getWaitlist("VN101").size());
        BookingService.Result lower = bs.bookTicket(ps[2], " vn201 ", 3, null);
        check("bookTicket accepts ' vn201 ' and stores the normalised id", lower.success && lower.ticket.getFlightId().equals("VN201"));
        check("Rescheduling with an invalid/taken seat -> error", !bs.rescheduleTicket(r[2].ticket.getTicketId(), "VN102", "9Z").success);

        // Exhaust the undo stack
        // Undo everything; the guard prevents an endless loop if a bug leaves the stack non-empty.
        int guard = 0;
        while (bs.getUndoDepth() > 0 && guard++ < 100) bs.undoLastAction();
        check("After undoing everything VN101 has free seats again (counter synced on release)",
                fs.findFlightById("VN101").hasAvailableSeat());
        check("Undo everything -> no tickets left", bs.getTicketCount() == 0 && bs.getWaitlist("VN101").isEmpty());
        check("Undo on empty stack -> error", !bs.undoLastAction().success);

        // ---- Benchmark runs
        // Smoke test only: checks that the benchmark runs. Real timing is done in BookingBenchmark.main.
        List<String[]> rows = BookingBenchmark.run(1000);
        check("Benchmark returns 3 result rows", rows.size() == 3);

        System.out.println("\nResult: " + pass + " PASS, " + fail + " FAIL");
        // A non-zero exit code lets scripts / CI detect failures.
        if (fail > 0) System.exit(1);
    }
}
