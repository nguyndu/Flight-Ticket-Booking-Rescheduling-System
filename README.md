# Flight Ticket Booking & Rescheduling System (DSA Java)

A desktop Java Swing application built with **custom Data Structures and Algorithms** (implemented from scratch without relying on Java's built-in collections for core DSA components). The system supports fast flight search, time-constrained connecting route finding, ticket booking and rescheduling, priority waitlist auto-promotion, undoable actions, interactive seat visualization, passenger transaction history, CSV persistence, and performance benchmarking.

---

## Key Features & Constraints

- **Flight Search & Range Queries (`FlightAVLTree`)**:
  - Self-balancing dual-index AVL Tree supporting $O(\log n)$ flight lookup/deletion by ID and $O(\log n + k)$ chronological departure time-range queries.
- **Connecting Route Finder (`FlightGraph`)**:
  - Directed Adjacency-List Graph supporting **BFS** (fewest stops) and **Time-Dependent Dijkstra** (cheapest or fastest itinerary) with Pareto arrival-time pruning.
  - Enforces a realistic **minimum 60-minute layover constraint** (`nextDeparture >= prevArrival + 60 min`) and prevents airport cycles.
- **Booking, Rescheduling, Priority Waitlist & Undo (`BookingService`)**:
  - **Capacity & Consistency**: Each seat on a flight can belong to at most one passenger at a time. When a flight is full, passengers are queued in a per-flight **Min-Heap** prioritized by seat class (`1 = Business`, `2 = Premium Economy`, `3 = Economy`) and registration sequence (`score = class * 10^9 + sequence`).
  - **Auto-Promotion**: Rescheduling or cancelling a ticket immediately frees the old seat and promotes the highest-priority waitlisted passenger via `extractMin()`.
  - **Full LIFO Undo**: Reverting an action restores seats, tickets, and even reverses waitlist promotions (returning the promoted passenger to the head of the waitlist with their original priority score).
- **Multi-Criteria Sorting (`FlightSorter`)**:
  - Custom implementations of **Merge Sort** ($O(n \log n)$, stable), **Quick Sort** (median-of-three + Hoare partitioning), **Heap Sort**, and **Insertion Sort** ($O(n^2)$ baseline).
- **Seat Map, Transaction History & CSV Persistence**:
  - **2D Seat Matrix (`SeatMap`)**: $O(1)$ seat lookup, booking, release, and available-seat counting.
  - **Passenger History (`HistoryDoublyLinkedList`)**: Per-passenger doubly linked list with $O(1)$ forward/backward navigation and automatic Undo synchronization.
  - **CSV Save/Load (`FileService`)**: Exports and restores `flights.csv`, `tickets.csv`, and `waitlist.csv` (UTF-8), preserving passenger IDs, comma-containing names, seat maps, and waitlist priority order.
- **4-Tab Java Swing GUI & Unified Benchmark Suite**:
  - Compare custom DSA implementations against naive baselines (`ArrayList`, `Insertion Sort`) across dataset sizes $N = 1{,}000,\; 10{,}000,\; 50{,}000$.

---

## Core DSA Complexity Summary

| Component | Key Operations | Time Complexity | Space Complexity |
| :--- | :--- | :--- | :--- |
| `FlightAVLTree` | `insert`, `delete`, `searchById` | $O(\log n)$ worst-case | $O(n)$ |
| `FlightAVLTree` | `searchByTimeRange` | $O(\log n + k)$ | $O(n)$ |
| `FlightGraph` | `findFewestStopsRoutes` (BFS) | $O(V + E)$ | $O(V + E)$ |
| `FlightGraph` | `findCheapestRoute` / `findFastestRoute` (Dijkstra) | $O((V + E)\log V)$ | $O(V + E)$ |
| `CustomHashMap` | `get`, `put`, `remove` (Separate Chaining + Rehash > 0.75) | $O(1)$ avg, $O(n)$ worst | $O(n + m)$ |
| `WaitlistMinHeap` | `insert`, `extractMin` / `peek` | $O(\log n)$ / $O(1)$ | $O(n)$ |
| `ActionStack` | `push`, `pop`, `peek` | $O(1)$ amortized | $O(n)$ |
| `FlightSorter` | `mergeSort` (stable) / `insertionSort` (baseline) | $O(n \log n)$ / $O(n^2)$ | $O(n)$ / $O(1)$ |
| `SeatMap` | `isAvailable`, `bookSeat`, `releaseSeat`, `getSeat` | $O(1)$ | $O(\text{rows} \times \text{cols})$ |
| `HistoryDoublyLinkedList` | `addLast`, `remove(node)`, `getNext`, `getPrev` | $O(1)$ | $O(n)$ |

---

## Project Structure

```text
src/
 ├── models/
 │    ├── Airport.java                 # Airport entity (code, name, city)
 │    ├── Flight.java                  # Flight entity with timestamp & >= 60m layover checks
 │    ├── Passenger.java               # Passenger entity with stable passengerId
 │    ├── Ticket.java                  # Confirmed/cancelled ticket with CSV serialization
 │    ├── WaitlistRequest.java         # Waitlist request (score = class * 10^9 + sequence)
 │    ├── BookingAction.java           # Action snapshot for Undo & History listeners
 │    └── Seat.java                    # Single seat cell (code, row, col, booked, passengerId)
 │
 ├── dsa/
 │    ├── FlightAVLTree.java           # Dual-index self-balancing AVL Tree
 │    ├── FlightGraph.java             # Directed Adjacency-List Graph (BFS & Dijkstra)
 │    ├── CustomHashMap.java           # Separate-Chaining Hash Table with dynamic rehashing
 │    ├── WaitlistMinHeap.java         # Binary Min-Heap Priority Queue
 │    ├── ActionStack.java             # Dynamic-Array LIFO Stack for Undo
 │    ├── FlightSorter.java            # Insertion, Merge, Quick (Hoare), and Heap Sort
 │    ├── SeatMap.java                 # 2D Seat Matrix with O(1) lookup & available count
 │    └── HistoryDoublyLinkedList.java # Per-passenger Doubly Linked List with Undo sync
 │
 ├── services/
 │    ├── FlightService.java           # Flight & route orchestration (AVL + Graph)
 │    ├── BookingService.java          # Booking, Rescheduling, Cancelling, Waitlist & Undo
 │    └── FileService.java             # UTF-8 CSV persistence (flights, tickets, waitlist)
 │
 ├── utils/
 │    └── DataGenerator.java           # 15 curated demo flights & random dataset generator
 │
 ├── benchmark/
 │    ├── FlightBenchmark.java         # FlightAVLTree vs ArrayList linear scan
 │    ├── BookingBenchmark.java        # CustomHashMap & WaitlistMinHeap vs ArrayList
 │    └── SortBenchmark.java           # Merge / Quick / Heap Sort vs Insertion Sort
 │
 └── ui/
      ├── MainFrame.java               # Main JFrame (4 Tabs + Save/Load CSV toolbar)
      ├── FlightSearchPanel.java       # Tab 1: Direct search, sorting, connecting routes
      ├── BookingPanel.java            # Tab 2: Book, Reschedule, Cancel, Undo, Waitlist
      ├── SeatHistoryPanel.java        # Tab 3: Interactive Seat Map & History Navigator
      └── BenchmarkPanel.java          # Tab 4: Unified Benchmark Runner (1k / 10k / 50k)

test/
 ├── FlightRouteTest.java              # Console tests for AVL Tree, Graph, and 60-min layover
 ├── BookingScenarioTest.java          # Console tests for HashMap, MinHeap, Booking, Undo
 └── TvScenarioTest.java               # Console tests for Sorters, SeatMap, History, CSV
```

---

## Build & Run

### Prerequisites
- **JDK 17 or higher** (no external libraries or Maven/Gradle required).

### Windows (PowerShell)
```powershell
mkdir out -Force
javac -encoding UTF-8 -d out (Get-ChildItem -Path src, test -Filter *.java -Recurse).FullName

# Launch the Swing GUI application
java -cp out ui.MainFrame
```

### macOS / Linux (Bash)
```bash
mkdir -p out
javac -encoding UTF-8 -d out $(find src test -name '*.java')

# Launch the Swing GUI application
java -cp out ui.MainFrame
```

### Running Console Tests & Benchmarks
```bash
# Run all 3 verification test suites
java -cp out FlightRouteTest
java -cp out BookingScenarioTest
java -cp out TvScenarioTest

# Run standalone console benchmarks (N = 1,000 / 10,000 / 50,000)
java -cp out benchmark.FlightBenchmark
java -cp out benchmark.BookingBenchmark
java -cp out benchmark.SortBenchmark
```

### Running in VS Code
1. Open the project root folder in VS Code (with the **Extension Pack for Java** installed).
2. Press `Ctrl + Shift + P` → **Java: Configure Classpath** → add `test` to **Sources** (alongside `src`).
3. Open `src/ui/MainFrame.java` (or any file in `test/`) and click **Run Java** above `main`.

---

## Quick Demo Walkthrough

1. **Tab 1 – Flight Search**:
   - Select Origin `PQC`, Destination `HAN`, check **Connecting routes (layover >= 60 min)**, and test **Cheapest (Dijkstra)** (`VJ502 -> VJ403`, 1,750,000 VND), **Fastest (Dijkstra)** (`VN501 -> VN102`, 360 min), and **Fewest Stops (BFS)** (returns 4 valid 1-stop routes while rejecting `< 60 min` traps like `VN301 -> VN401`).
2. **Tab 2 – Booking & Rescheduling**:
   - Book all 6 seats on `VN101` (2×3 demo cabin), then add an **Economy** passenger and a **Business** passenger to the waitlist.
   - Reschedule one `VN101` ticket to `VN201` → the **Business** passenger is automatically promoted into the freed seat. Click **Undo** to revert both the reschedule and the promotion.
3. **Tab 3 – Seat Map & History**:
   - Inspect the live color-coded seat grid (Green = Available, Red = Booked with `passengerId`) and click any red seat to browse that passenger's transaction history forward/backward (`First / Prev / Next / Last`).
4. **Tab 4 – Benchmark & CSV Toolbar**:
   - Click **Save CSV** / **Load CSV** on the top toolbar to persist and restore system state.
   - Select $N = 1{,}000$, $10{,}000$, or $50{,}000$ in Tab 4 and click **Run Benchmark** to compare custom DSA performance against baselines.
