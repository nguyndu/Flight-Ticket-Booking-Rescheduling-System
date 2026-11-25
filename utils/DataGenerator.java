package utils;

import models.Airport;
import models.Flight;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class DataGenerator {
    private static final DateTimeFormatter COMPACT_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmm");

    public static Map<String, Airport> createSampleAirports() {
        Map<String, Airport> airports = new LinkedHashMap<>();
        airports.put("SGN", new Airport("SGN", "Tan Son Nhat", "Ho Chi Minh City"));
        airports.put("HAN", new Airport("HAN", "Noi Bai", "Ha Noi"));
        airports.put("DAD", new Airport("DAD", "Da Nang", "Da Nang"));
        airports.put("CXR", new Airport("CXR", "Cam Ranh", "Nha Trang"));
        airports.put("PQC", new Airport("PQC", "Phu Quoc", "Phu Quoc"));
        return airports;
    }

    public static List<Flight> loadDemoData() {
        Map<String, Airport> ap = createSampleAirports();
        List<Flight> flights = new ArrayList<>();

        flights.add(new Flight("VN101", ap.get("SGN"), ap.get("HAN"), 202611250800L, 125, 1_800_000, 2, 3));
        flights.add(new Flight("VN102", ap.get("SGN"), ap.get("HAN"), 202611251030L, 120, 2_100_000, 2, 3));
        flights.add(new Flight("VJ103", ap.get("SGN"), ap.get("HAN"), 202611251315L, 130, 1_450_000, 10, 6));
        flights.add(new Flight("QH104", ap.get("SGN"), ap.get("HAN"), 202611251600L, 125, 1_650_000, 10, 6));

        flights.add(new Flight("VN201", ap.get("HAN"), ap.get("SGN"), 202611250900L, 125, 1_850_000, 10, 6));
        flights.add(new Flight("VJ202", ap.get("HAN"), ap.get("SGN"), 202611251830L, 130, 1_500_000, 10, 6));

        flights.add(new Flight("VN301", ap.get("SGN"), ap.get("DAD"), 202611250730L, 80, 1_100_000, 10, 6)); 
        flights.add(new Flight("VJ302", ap.get("SGN"), ap.get("DAD"), 202611251400L, 85,   950_000, 10, 6)); 

        flights.add(new Flight("VN401", ap.get("DAD"), ap.get("HAN"), 202611250920L, 80,   900_000, 10, 6));
        flights.add(new Flight("QH402", ap.get("DAD"), ap.get("HAN"), 202611251015L, 80, 1_050_000, 10, 6));
        flights.add(new Flight("VJ403", ap.get("DAD"), ap.get("HAN"), 202611251700L, 85,   850_000, 10, 6));

        flights.add(new Flight("VN501", ap.get("PQC"), ap.get("SGN"), 202611250630L, 60,   800_000, 10, 6));
        flights.add(new Flight("VJ502", ap.get("PQC"), ap.get("DAD"), 202611250800L, 95,   900_000, 10, 6)); 

        flights.add(new Flight("VN601", ap.get("SGN"), ap.get("CXR"), 202611250915L, 65,   950_000, 10, 6));
        flights.add(new Flight("QH602", ap.get("CXR"), ap.get("HAN"), 202611251130L, 110, 1_250_000, 10, 6));

        return flights;
    }


    public static List<Flight> generateRandomFlights(int count) {
        List<Airport> airportList = new ArrayList<>(createSampleAirports().values());
        List<Flight> flights = new ArrayList<>(count);
        Random random = new Random(42);
        String[] airlines = {"VN", "VJ", "QH", "BL"};
        LocalDateTime baseDate = LocalDateTime.of(2026, 11, 25, 0, 0);

        for (int i = 1; i <= count; i++) {
            int originIdx = random.nextInt(airportList.size());
            int destIdx;
            do {
                destIdx = random.nextInt(airportList.size());
            } while (destIdx == originIdx);

            String airline = airlines[random.nextInt(airlines.length)];
            String flightId = String.format("%s%05d", airline, i);

            LocalDateTime dep = baseDate.plusMinutes(random.nextInt(43_200));
            long depTimestamp = Long.parseLong(dep.format(COMPACT_FMT));

            int duration = 60 + random.nextInt(91);
            double price = (8 + random.nextInt(23)) * 100_000.0;

            flights.add(new Flight(
                    flightId,
                    airportList.get(originIdx),
                    airportList.get(destIdx),
                    depTimestamp,
                    duration,
                    price
            ));
        }
        return flights;
    }
}