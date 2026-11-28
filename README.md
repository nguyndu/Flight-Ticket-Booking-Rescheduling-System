# TV2 - Booking, Rescheduling & Waitlist Engine

## File layout (matches the work assignment)
src/models/    Passenger, Ticket, WaitlistRequest, BookingAction
src/dsa/       CustomHashMap, WaitlistMinHeap, ActionStack
src/services/  BookingService
src/ui/        BookingPanel            (Tab 2)
src/benchmark/ BookingBenchmark
test/          BookingScenarioTest     (console, 24 checks)
stubs/         FAKE versions of TV1/TV3 files, only for compiling/testing. DO NOT commit - use the real TV1/TV3 files.

## Assumptions about TV1 / TV3 files (rename if the real code differs)
TV1  Flight:        getFlightId(), getOrigin(), getDestination(), getRows(), getCols()
TV1  FlightService: getFlightById(String), getAllFlights() -> List<Flight>
TV3  SeatMap:       SeatMap(int rows, int cols), isAvailable(String), bookSeat(String), releaseSeat(String)
                    (seat code "12A"; isAvailable returns false for an invalid code)
BookingService depends on Flight only through the FlightLookup interface, so only one line changes if FlightService renames a method.

## Integration with TV3
- MainFrame:         tabs.addTab("Booking", new BookingPanel(bookingService, flightService));
- SeatHistoryPanel:  bookingService.getSeatMap(flightId) to draw the seat grid.
- HistoryDoublyLinkedList: bookingService.addActionListener(action -> ...) on every new action.
- FileService:       Ticket.toCsvLine(), WaitlistRequest.toCsvLine(); reload with restoreTicket()/restoreWaitlist().
- BenchmarkPanel:    BookingBenchmark.run(n) -> List<String[]> {measurement, custom ms, baseline ms, speedup}.

## Design notes
- Waitlist score = class x 10^9 + registration SEQUENCE NUMBER (not millis: millis ~1.7 x 10^12 > 10^9 would break class priority).
- Undo also reverts waitlist promotions (the promoted ticket is revoked and the passenger returns to the waitlist with the original score).
- cancelTicket also promotes from the waitlist and can be undone.

## Complexity
CustomHashMap get/put/remove: average O(1), worst O(n); rehash O(n); space O(n+m)
WaitlistMinHeap insert/extractMin O(log n), peek O(1), remove(id) O(n); space O(n)
ActionStack push/pop O(1)
bookTicket: O(1) with a chosen seat / O(rows x cols) auto seat search + O(log n) heap insert
rescheduleTicket: O(1) ticket lookup + O(rows x cols) seat search + O(log n) extractMin

## Build & run (JDK 17+)
javac -encoding UTF-8 -d out $(find src stubs test -name '*.java')
java -cp out BookingScenarioTest
java -cp out benchmark.BookingBenchmark
