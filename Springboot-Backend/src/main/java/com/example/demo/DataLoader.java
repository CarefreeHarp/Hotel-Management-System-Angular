package com.example.demo;

import com.example.demo.entities.User;
import com.example.demo.entities.Administrator;
import com.example.demo.entities.ChatMessage;
import com.example.demo.entities.Client;
import com.example.demo.entities.Folio;
import com.example.demo.entities.FolioItem;
import com.example.demo.entities.Notification;
import com.example.demo.entities.Operator;
import com.example.demo.entities.Payment;
import com.example.demo.entities.Rating;
import com.example.demo.entities.Refund;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.Room;
import com.example.demo.entities.RoomType;
import com.example.demo.entities.Service;
import com.example.demo.entities.Subscription;
import com.example.demo.entities.Worker;
import com.example.demo.entities.enums.ActivationStatus;
import com.example.demo.entities.enums.ChatSender;
import com.example.demo.entities.enums.FolioStatus;
import com.example.demo.entities.enums.FolioConcept;
import com.example.demo.entities.enums.NotificationAudience;
import com.example.demo.entities.enums.NotificationType;
import com.example.demo.entities.enums.PaymentStatus;
import com.example.demo.entities.enums.RefundReason;
import com.example.demo.entities.enums.ReservationStatus;
import com.example.demo.entities.enums.RoomStatus;
import com.example.demo.entities.enums.SubscriptionStatus;
import com.example.demo.entities.enums.WorkerType;
import com.example.demo.repository.ClientRepository;
import com.example.demo.repository.FolioRepository;
import com.example.demo.repository.ReservationRepository;
import com.example.demo.repository.RoomRepository;
import com.example.demo.repository.RoomTypeRepository;
import com.example.demo.repository.ServiceRepository;
import com.example.demo.service.DecorationCalendar;
import com.example.demo.service.GuestOrigins;
import com.example.demo.service.SubscriptionService;
import com.example.demo.service.TimeService;
import jakarta.persistence.EntityManager;
import com.example.demo.service.RoleService;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

// Los perfiles de aplicación cargan los ejemplos iniciales. Las pruebas mantienen sus propios datos.
@Component
@Profile({"default", "postgres"})
// La carga completa participa en una transacción. Las entidades persistidas siguen administradas durante el seeding.
@Transactional
public class DataLoader implements CommandLineRunner {
    private final TimeService timeService;
    private final PasswordEncoder passwords;
    private final RoleService roles;

    private final RoomTypeRepository roomTypeRepository;

    private final ClientRepository clientRepository;

    private final RoomRepository roomRepository;

    private final ServiceRepository serviceRepository;

    private final ReservationRepository reservationRepository;

    private final FolioRepository folioRepository;

    private final EntityManager entityManager;

    public DataLoader(
        TimeService timeService,
        RoomTypeRepository roomTypeRepository,
        ClientRepository clientRepository,
        RoomRepository roomRepository,
        ServiceRepository serviceRepository,
        ReservationRepository reservationRepository,
        FolioRepository folioRepository,
        EntityManager entityManager,
        PasswordEncoder passwords,
        RoleService roles
    ) {
        this.timeService = timeService;
        this.roomTypeRepository = roomTypeRepository;
        this.clientRepository = clientRepository;
        this.roomRepository = roomRepository;
        this.serviceRepository = serviceRepository;
        this.reservationRepository = reservationRepository;
        this.folioRepository = folioRepository;
        this.entityManager = entityManager;
        this.passwords = passwords;
        this.roles = roles;
    }

    /** Crea catálogos, personas y reservas en una sola transacción, respetando sus dependencias. */
    @Override
    public void run(String... args) {
        roles.ensureRoles();

        // PostgreSQL conserva datos entre reinicios. Si hay registros, solo se aplican
        // las ampliaciones previstas. El perfil local recrea las tablas antes de esta carga.
        if (roomTypeRepository.count() > 0 || clientRepository.count() > 0
                || roomRepository.count() > 0 || serviceRepository.count() > 0
                || reservationRepository.count() > 0 || folioRepository.count() > 0
                || entityManager
                    .createQuery("SELECT COUNT(a) FROM Administrator a", Long.class)
                    .getSingleResult() > 0
                || entityManager
                    .createQuery("SELECT COUNT(o) FROM Operator o", Long.class)
                    .getSingleResult() > 0) {
            migrateRoomInventory();
            seedDecemberFloorExamples();
            seedJanuaryFloorExamples();
            return;
        }

        seedRoomInventory();
        seedClientExamples();
        seedServiceExamples();
        seedStaffExamples();
        seedReservationHistory();
        seedFrontDeskExamples();
        seedSubscriptionExamples();
        seedDecemberFloorExamples();
        // Se agregan al final para conservar los identificadores de los ejemplos anteriores.
        seedGuestOriginExamples();
        seedChatExamples();
        seedDevicersSubscriptionExample();
        seedJanuaryFloorExamples();
        // Solo una base nueva recibe estos estados para conservar las tareas ya cerradas al reiniciar.
        for (int roomNumber : List.of(4401, 4501)) {
            roomRepository
                .findByNumber(roomNumber)
                .orElseThrow()
                .setStatus(RoomStatus.MAINTENANCE);
        }
    }

    private void seedRoomInventory() {
        RoomType standardRoom = saveRoomType(
                "Standard Room",
                "A 32 m² room with one double bed, a private bathroom and a 43-inch TV.",
                new BigDecimal("250000"),
                32,
                0,
                1,
                1,
                43,
                "https://images.unsplash.com/photo-1631049307264-da0ec9d70304",
                List.of("https://images.unsplash.com/photo-1600566753086-00f18fb6b3ea",
                        "https://images.unsplash.com/photo-1566665797739-1674de7a421a"));

        RoomType deluxeRoom = saveRoomType(
                "Deluxe Room",
                "A 40 m² room with one double bed, one single bed, a bathroom and a 50-inch TV.",
                new BigDecimal("390000"),
                40,
                1,
                1,
                1,
                50,
                "https://images.unsplash.com/photo-1590490360182-c33d57733427",
                List.of("https://images.unsplash.com/photo-1616486338812-3dadae4b4ace",
                        "https://images.unsplash.com/photo-1600210492486-724fe5c67fb0"));

        RoomType executiveRoom = saveRoomType(
                "Executive Room",
                "A 50 m² room with one double bed, two single beds, a bathroom and a 55-inch TV.",
                new BigDecimal("530000"),
                50,
                2,
                1,
                1,
                55,
                "https://images.unsplash.com/photo-1582719478250-c89cae4dc85b",
                List.of("https://images.unsplash.com/photo-1618773928121-c32242e63f39",
                        "https://images.unsplash.com/photo-1595576508898-0ad5c879a061"));

        RoomType suite = saveRoomType(
                "Suite",
                "A 76 m² suite with two double beds, one single bed, two bathrooms and a 65-inch TV.",
                new BigDecimal("750000"),
                76,
                1,
                2,
                2,
                65,
                "https://images.unsplash.com/photo-1566665797739-1674de7a421a",
                List.of("https://images.unsplash.com/photo-1564078516393-cf04bd966897",
                        "https://images.unsplash.com/photo-1584132967334-10e028bd69f7"));

        RoomType penthouse = saveRoomType(
                "Penthouse",
                "A 140 m² penthouse with two double beds, two single beds, three bathrooms and a 75-inch TV.",
                new BigDecimal("950000"),
                140,
                2,
                2,
                3,
                75,
                "https://images.unsplash.com/photo-1600566753086-00f18fb6b3ea",
                List.of("https://images.unsplash.com/photo-1600607687920-4e2a09cf159d",
                        "https://images.unsplash.com/photo-1600607687939-ce8a6c25118c"));

        seedRoomExamples(
            standardRoom,
            deluxeRoom,
            executiveRoom,
            suite,
            penthouse
        );
        addExecutiveRoomsToSuiteFloors(executiveRoom);
    }

    /** Los ejemplos se guardan en orden estable para conservar sus identificadores de demostración. */
    private void seedClientExamples() {
        // Países ficticios de los titulares. Mia y James no lo informaron (ZZ).
        Client emma = saveClient("Emma", "Thompson", "1001001001", "3001001001",
                "emma.thompson@example.com", "Emma2026!",
                "https://images.unsplash.com/photo-1494790108377-be9c29b29330", "GB");
        emma.getUser()
            .setPreferredLanguage("es");
        // El 25 de diciembre permite probar la prioridad del saludo de cumpleaños sobre el de Navidad.
        DecorationCalendar.applyBirthday(
            emma.getUser(),
            12,
            25
        );
        saveClient("Liam", "Anderson", "1001001002", "3001001002",
                "liam.anderson@example.com", "Liam2026!",
                "https://images.unsplash.com/photo-1500648767791-00dcc994a43e", "US");
        saveClient("Olivia", "Martinez", "1001001003", "3001001003",
                "olivia.martinez@example.com", "Olivia2026!",
                "https://images.unsplash.com/photo-1534528741775-53994a69daeb", "CO");
        saveClient("Noah", "Williams", "1001001004", "3001001004",
                "noah.williams@example.com", "Noah2026!",
                "https://images.unsplash.com/photo-1506794778202-cad84cf45f1d", "AU");
        saveClient("Ava", "Robinson", "1001001005", "3001001005",
                "ava.robinson@example.com", "Ava2026!",
                "https://images.unsplash.com/photo-1517841905240-472988babdf9", "CA");
        saveClient("Ethan", "Walker", "1001001006", "3001001006",
                "ethan.walker@example.com", "Ethan2026!",
                "https://images.unsplash.com/photo-1519085360753-af0119f7cbe7", "DE");
        saveClient("Sophia", "Harris", "1001001007", "3001001007",
                "sophia.harris@example.com", "Sophia2026!",
                "https://images.unsplash.com/photo-1531123897727-8f129e1688ce", "JP");
        saveClient("Lucas", "Clark", "1001001008", "3001001008",
                "lucas.clark@example.com", "Lucas2026!",
                "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d", "BR");
        saveClient("Mia", "Lewis", "1001001009", "3001001009",
                "mia.lewis@example.com", "Mia2026!",
                "https://images.unsplash.com/photo-1524504388940-b1c1722653e1", Client.UNKNOWN_COUNTRY);
        saveClient("James", "Young", "1001001010", "3001001010",
                "james.young@example.com", "James2026!",
                "https://images.unsplash.com/photo-1507591064344-4c6ce005b128", Client.UNKNOWN_COUNTRY);
    }

    /** Carga las habitaciones base del plano. El número combina el piso y la posición de la unidad. */
    private void seedRoomExamples(
        RoomType standardRoom,
        RoomType deluxeRoom,
        RoomType executiveRoom,
        RoomType suite,
        RoomType penthouse
    ) {
        for (int floor = 40; floor <= 43; floor++) {
            seedFloor(
                floor,
                List.of(
                    standardRoom,
                    standardRoom,
                    deluxeRoom,
                    standardRoom,
                    standardRoom,
                    deluxeRoom
                )
            );
        }
        for (int floor = 44; floor <= 46; floor++) {
            seedFloor(
                floor,
                List.of(
                    deluxeRoom,
                    deluxeRoom,
                    executiveRoom,
                    deluxeRoom,
                    deluxeRoom,
                    executiveRoom
                )
            );
        }
        for (int floor = 47; floor <= 49; floor++) {
            seedFloor(
                floor,
                List.of(
                    suite,
                    suite
                )
            );
        }
        seedFloor(
            50,
            List.of(
                penthouse,
                penthouse
            )
        );
    }

    private void seedFloor(
        int floor,
        List<RoomType> roomTypes
    ) {
        for (int position = 0; position < roomTypes.size(); position++) {
            int number = floor * 100 + position + 1;
            // Conserva los casos de llegada, salida y preparación vinculados a las reservas de demostración.
            RoomStatus status = switch (number) {
                case 4103, 4406, 4801 -> RoomStatus.OCCUPIED;
                case 4101, 4106, 4506 -> RoomStatus.CLEANING;
                default -> RoomStatus.AVAILABLE;
            };
            saveRoom(
                number,
                floor,
                status,
                roomTypes.get(position)
            );
        }
    }

    // Agrega las dos Executive de cada piso de suites por número físico. Si un
    // arranque se repite, las unidades conservan sus identificadores y estados.
    private void addExecutiveRoomsToSuiteFloors(RoomType executiveRoomType) {
        for (int floor = 47; floor <= 49; floor++) {
            for (int position = 3; position <= 4; position++) {
                int number = floor * 100 + position;
                if (roomRepository.findByNumber(number).isEmpty()) {
                    saveRoom(
                        number,
                        floor,
                        RoomStatus.AVAILABLE,
                        executiveRoomType
                    );
                }
            }
        }
    }

    /**
     * Migra la distribución anterior dentro de la misma transacción que la carga.
     * Solo se cambia la habitación de cada reserva. Los precios contratados y el historial se conservan.
     */
    private void migrateRoomInventory() {
        List<Room> legacyRooms = roomRepository.findAll();
        if (legacyRooms.isEmpty()) {
            return;
        }
        if (legacyRooms.stream().allMatch(room -> room.getFloor() >= 40)) {
            // En una base ya migrada, el 4403 identifica el tipo Executive del propio inventario.
            // Así se reutilizan sus tarifas, fotos y descripción actuales.
            roomRepository.findByNumber(4403)
                .map(Room::getRoomType)
                .ifPresent(this::addExecutiveRoomsToSuiteFloors);
            return;
        }
        if (legacyRooms.stream().anyMatch(room -> room.getFloor() >= 40)) {
            throw new IllegalStateException("The room inventory contains both layouts. Resolve it before migration.");
        }
        Set<String> originalNames = Set.of(
            "Standard Room",
            "Deluxe Room",
            "Executive Room",
            "Family Suite",
            "Presidential Suite"
        );
        List<RoomType> originalTypes = roomTypeRepository.findAll();
        if (originalTypes.size() != originalNames.size() || originalTypes.stream()
            .anyMatch(type -> !originalNames.contains(type.getName()))) {
            throw new IllegalStateException("The legacy room catalog must contain the five original types before migration.");
        }

        seedRoomInventory();

        Map<Integer, List<Room>> roomsByType = new HashMap<>();
        for (Room room : roomRepository.findAll()) {
            if (room.getFloor() >= 40) {
                room.setStatus(RoomStatus.AVAILABLE);
                roomsByType.computeIfAbsent(
                    room.getRoomType().getRoomTypeId(),
                    ignored -> new ArrayList<>()
                ).add(room);
            }
        }
        for (List<Room> rooms : roomsByType.values()) {
            rooms.sort(Comparator.comparing(Room::getNumber));
        }

        Map<Integer, Room> preferredRooms = moveOperationalStatuses(
            legacyRooms,
            roomsByType
        );
        reassignLegacyReservations(
            roomsByType,
            preferredRooms
        );
        // Primero se escriben los nuevos vínculos. Las habitaciones anteriores dejan de existir al final.
        entityManager.flush();
        roomRepository.deleteAll(legacyRooms);
    }

    private Map<Integer, Room> moveOperationalStatuses(
        List<Room> legacyRooms,
        Map<Integer, List<Room>> roomsByType
    ) {
        Map<Integer, Room> preferredRooms = new HashMap<>();
        Set<Integer> assigned = new HashSet<>();
        legacyRooms.sort(Comparator.comparing(Room::getNumber));
        for (Room previous : legacyRooms) {
            RoomType type = previous.getRoomType();
            // Los dos penthouses nuevos empiezan disponibles. Las suites presidenciales en mantenimiento se retiran.
            boolean retiringMaintenance = "Penthouse".equals(type.getName()) && previous.getStatus() == RoomStatus.MAINTENANCE;
            boolean needsOperationalStatus = previous.getActivationStatus() == ActivationStatus.INACTIVE
                || (previous.getStatus() != RoomStatus.AVAILABLE && !retiringMaintenance);
            if (!needsOperationalStatus) {
                continue;
            }
            Room replacement = roomsByType.get(type.getRoomTypeId())
                .stream()
                .filter(room -> !assigned.contains(room.getRoomId()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                    "No room can preserve the operational status of room " + previous.getNumber()
                ));
            replacement.setStatus(retiringMaintenance ? RoomStatus.AVAILABLE : previous.getStatus());
            replacement.setActivationStatus(previous.getActivationStatus());
            assigned.add(replacement.getRoomId());
            preferredRooms.put(
                previous.getRoomId(),
                replacement
            );
        }
        return preferredRooms;
    }

    private void reassignLegacyReservations(
        Map<Integer, List<Room>> roomsByType,
        Map<Integer, Room> preferredRooms
    ) {
        List<Reservation> reservations = reservationRepository.findAll();
        reservations.sort(Comparator.comparing(Reservation::getCheckInDate)
            .thenComparing(Reservation::getReservationId));
        Map<Integer, LocalDate> occupiedUntil = new HashMap<>();
        LocalDate today = timeService.getCurrentDate();
        for (Reservation reservation : reservations) {
            Room previous = reservation.getRoom();
            if (previous == null) {
                continue;
            }

            List<Room> options = roomsByType.getOrDefault(
                previous.getRoomType().getRoomTypeId(),
                List.of()
            );
            boolean cancelled = reservation.getStatus() == ReservationStatus.CANCELLED;
            Room preferred = preferredRooms.get(previous.getRoomId());
            boolean past = !reservation.getCheckOutDate().isAfter(today);
            Room assigned = options.stream()
                .filter(room -> cancelled || past || room == preferred
                    || (room.getActivationStatus() == ActivationStatus.ACTIVE
                        && room.getStatus() != RoomStatus.MAINTENANCE))
                .filter(room -> cancelled || !occupiedUntil
                    .getOrDefault(room.getRoomId(), LocalDate.MIN)
                    .isAfter(reservation.getCheckInDate()))
                .min(Comparator.comparingInt(room -> room == preferred ? 0 : preferredRooms.containsValue(room) ? 2 : 1))
                .orElseThrow(() -> new IllegalStateException(
                    "No room of the original type is available during reservation " + reservation.getReservationCode()
                ));
            reservation.setRoom(assigned);
            preferredRooms.putIfAbsent(
                previous.getRoomId(),
                assigned
            );
            if (!cancelled) {
                occupiedUntil.put(
                    assigned.getRoomId(),
                    reservation.getCheckOutDate()
                );
            }
            if (reservation.getStatus() == ReservationStatus.CHECKED_IN) {
                assigned.setStatus(RoomStatus.OCCUPIED);
            }
        }
    }

    private void seedServiceExamples() {
        saveService("High-speed Wi-Fi", "high-speed-wi-fi",
                "High-speed wireless internet throughout the hotel.", new BigDecimal("10000"),
                "Connectivity", ActivationStatus.ACTIVE, "Stay connected throughout your visit", "24 hours",
                "Available every day", "Entire hotel",
                "https://images.unsplash.com/photo-1496181133206-80ce9b88a853");

        saveService("Breakfast Buffet", "breakfast-buffet",
                "A generous breakfast buffet with local produce, fresh fruit and baked goods.",
                new BigDecimal("45000"),
                "Food and beverage", ActivationStatus.ACTIVE, "A fresh start prepared every morning",
                "6:30 AM - 10:30 AM",
                "Available every day", "Atlan Restaurant",
                "https://images.unsplash.com/photo-1533089860892-a7c6f0a88666");

        saveService("Lunch Menu", "lunch-menu",
                "A seasonal lunch menu prepared with fresh regional ingredients.",
                new BigDecimal("55000"),
                "Food and beverage", ActivationStatus.ACTIVE, "Fresh flavors for the middle of your day",
                "12:00 PM - 3:00 PM",
                "Available every day", "Atlan Restaurant",
                "https://images.unsplash.com/photo-1515003197210-e0cd71810b5f");

        saveService("Fine Dining", "fine-dining",
                "An elegant à la carte dinner featuring contemporary Colombian cuisine.",
                new BigDecimal("65000"),
                "Food and beverage", ActivationStatus.ACTIVE, "An evening designed to be remembered",
                "6:00 PM - 10:00 PM",
                "Available every day", "Atlan Restaurant",
                "https://images.unsplash.com/photo-1414235077428-338989a2e8c0");

        saveService("Room Service", "room-service",
                "Meals and beverages delivered directly to the comfort of your room.",
                new BigDecimal("15000"),
                "Room", ActivationStatus.ACTIVE, "Private dining whenever you need it", "24 hours",
                "Available every day", "Guest rooms",
                "https://images.unsplash.com/photo-1564501049412-61c2a3083791");

        saveService("Laundry Service", "laundry-service",
                "Professional washing, drying and ironing for personal garments.",
                new BigDecimal("30000"),
                "Laundry", ActivationStatus.ACTIVE, "Thoughtful care for every garment", "Delivery within 24 hours",
                "Available every day", "Front desk and guest rooms",
                "https://images.unsplash.com/photo-1545173168-9f1947eebb7f");

        saveService("Secure Parking", "secure-parking",
                "Monitored parking available for hotel guests.", new BigDecimal("25000"),
                "Transportation", ActivationStatus.ACTIVE, "Peace of mind from the moment you arrive", "24 hours",
                "Subject to availability", "Basement level",
                "https://images.unsplash.com/photo-1506521781263-d8422e82f27a");

        saveService("Swimming Pool", "swimming-pool",
                "Access to the hotel's temperature-controlled panoramic pool.", new BigDecimal("30000"),
                "Wellness", ActivationStatus.ACTIVE, "A quiet pause beside the water", "7:00 AM - 9:00 PM",
                "Available every day", "Third-floor terrace",
                "https://images.unsplash.com/photo-1566073771259-6a8506099945");

        saveService("Fitness Center", "fitness-center",
                "A modern fitness center equipped for cardio and strength training.",
                new BigDecimal("20000"),
                "Wellness", ActivationStatus.ACTIVE, "Keep your energy moving every day", "5:00 AM - 11:00 PM",
                "Available every day", "Second floor",
                "https://images.unsplash.com/photo-1534438327276-14e5300c3a48");

        saveService("Signature Spa", "signature-spa",
                "A restorative wellness circuit with personalized spa treatments.",
                new BigDecimal("120000"),
                "Wellness", ActivationStatus.ACTIVE, "Relaxation in an exclusive setting", "90 minutes",
                "Reservation required", "Second-floor wellness area",
                "https://images.unsplash.com/photo-1540555700478-4be289fbecef");

        saveService("Sauna Session", "sauna-session",
                "A private sauna session designed to relax the body and clear the mind.",
                new BigDecimal("40000"),
                "Wellness", ActivationStatus.ACTIVE, "Restorative warmth and complete calm", "45 minutes",
                "Reservation required", "Second-floor wellness area",
                "https://images.unsplash.com/photo-1544161515-4ab6ce6db874");

        saveService("Private Jacuzzi", "private-jacuzzi",
                "One hour of private access to the hotel jacuzzi.", new BigDecimal("60000"),
                "Wellness", ActivationStatus.ACTIVE, "A peaceful moment reserved for you", "60 minutes",
                "Reservation required", "Second-floor wellness area",
                "https://images.unsplash.com/photo-1578683010236-d716f9a3f461");

        saveService("Relaxing Massage", "relaxing-massage",
                "A full-body massage performed by an experienced wellness therapist.",
                new BigDecimal("150000"),
                "Wellness", ActivationStatus.ACTIVE, "Balance for body and mind", "60 minutes",
                "Reservation required", "Second-floor wellness area",
                "https://images.unsplash.com/photo-1519823551278-64ac92734fb1");

        saveService("Airport Transfer", "airport-transfer",
                "Private transportation between the hotel and the airport.", new BigDecimal("90000"),
                "Transportation", ActivationStatus.ACTIVE, "Arrivals and departures without stress", "By reservation",
                "Available every day", "Airport and hotel",
                "https://images.unsplash.com/photo-1549317661-bd32c8ce0db2");

        saveService("In-room Minibar", "in-room-minibar",
                "A curated selection of drinks and snacks available in your room.",
                new BigDecimal("20000"),
                "Food and beverage", ActivationStatus.ACTIVE, "Small pleasures at any hour", "24 hours",
                "Available every day", "Guest rooms",
                "https://images.unsplash.com/photo-1513558161293-cdaf765ed2fd");

        saveService("Additional Housekeeping", "additional-housekeeping",
                "Additional room cleaning requested outside the regular housekeeping schedule.",
                new BigDecimal("25000"),
                "Room", ActivationStatus.ACTIVE, "Your space, refreshed whenever you need it", "By request",
                "Available every day", "Guest rooms",
                "https://images.unsplash.com/photo-1584132967334-10e028bd69f7");

        saveService("Luggage Storage", "luggage-storage",
                "Secure temporary luggage storage before check-in or after check-out.",
                new BigDecimal("15000"),
                "Guest services", ActivationStatus.ACTIVE, "Explore the city without carrying your bags", "24 hours",
                "Available every day", "Front desk",
                "https://images.unsplash.com/photo-1569154941061-e231b4725ef1");

        saveService("Wake-up Call", "wake-up-call",
                "A personalized telephone wake-up call at your requested time.", new BigDecimal("10000"),
                "Guest services", ActivationStatus.ACTIVE, "Begin every day right on time", "24 hours",
                "Available every day", "Front desk",
                "https://images.unsplash.com/photo-1501139083538-0139583c060f");

        saveService("Bicycle Rental", "bicycle-rental",
                "A city bicycle available for independent exploration throughout the day.",
                new BigDecimal("50000"),
                "Recreation", ActivationStatus.ACTIVE, "Discover the city at your own pace", "Full day",
                "Subject to availability", "Lobby",
                "https://images.unsplash.com/photo-1502744688674-c619d1586c9e");

        saveService("Guided City Tour", "guided-city-tour",
                "A guided visit to the city's most memorable landmarks and neighborhoods.",
                new BigDecimal("180000"),
                "Recreation", ActivationStatus.ACTIVE, "Stories and places waiting to be discovered", "Half day",
                "Reservation required", "Lobby",
                "https://images.unsplash.com/photo-1469474968028-56623f02e42e");

        for (Service service : serviceRepository.findAll()) {
            if (service.getActivationStatus() == ActivationStatus.ACTIVE) {
                service.setDescription(buildDetailedDescription(service));
                service.setSecondaryImageUrls(new ArrayList<>(serviceGalleryImages()));
            }
        }
    }

    /** Persiste primero los administradores, después los operarios que dependen de ellos y por último los trabajadores. */
    private void seedStaffExamples() {
        List<Administrator> administrators = new ArrayList<>();
        for (int index = 0; index < 5; index++) {
            String email = "admin" + (index + 1) + "@atlansuites.com";
            String encodedPassword = passwords.encode("Admin2026!");
            User user = createDemoUser(
                email,
                encodedPassword,
                "ADMIN"
            );
            if (index == 0) {
                user.setPreferredLanguage("es");
            }
            Administrator administrator = Administrator
                .builder()
                    .name("Administrator " + (index + 1))
                    .email(email)
                    .password(encodedPassword)
                    .user(user)
                    .build();
            entityManager.persist(administrator);
            administrators.add(administrator);
        }
        // Envía los INSERT pendientes a SQL antes de preparar los operarios. La transacción de carga sigue abierta.
        entityManager.flush();

        for (int index = 0; index < 15; index++) {
            String encodedPassword = passwords.encode("Operator2026!");
            Operator operator = Operator
                .builder()
                    .name("Operator")
                    .lastName(String.format("%02d", index + 1))
                    .email("operator" + (index + 1) + "@atlansuites.com")
                    .password(encodedPassword)
                    .user(createDemoUser("operator" + (index + 1) + "@atlansuites.com", encodedPassword, "OPERATOR"))
                    .admin(administrators.get(index % administrators.size()))
                    .build();
            entityManager.persist(operator);
        }

        // Trabajadores: los janitors ven las habitaciones en limpieza y los laborers las de mantenimiento.
        for (int index = 0; index < 3; index++) {
            String encodedPassword = passwords.encode("Janitor2026!");
            entityManager.persist(Worker
                .builder()
                    .name("Janitor")
                    .lastName(String.format("%02d", index + 1))
                    .email("janitor" + (index + 1) + "@atlansuites.com")
                    .password(encodedPassword)
                    .user(createDemoUser("janitor" + (index + 1) + "@atlansuites.com", encodedPassword, "JANITOR"))
                    .type(WorkerType.JANITOR)
                    .build());
        }
        for (int index = 0; index < 2; index++) {
            String encodedPassword = passwords.encode("Laborer2026!");
            entityManager.persist(Worker
                .builder()
                    .name("Laborer")
                    .lastName(String.format("%02d", index + 1))
                    .email("laborer" + (index + 1) + "@atlansuites.com")
                    .password(encodedPassword)
                    .user(createDemoUser("laborer" + (index + 1) + "@atlansuites.com", encodedPassword, "LABORER"))
                    .type(WorkerType.LABORER)
                    .build());
        }
    }

    /**
     * Chat del personal: el administrador 1 con dos de sus operarios (1 y 6). Cada uno tiene un
     * mensaje sin leer y su aviso en la campanita, para probar el chat nada más iniciar sesión.
     */
    private void seedChatExamples() {
        Administrator admin = entityManager
            .createQuery("SELECT admin FROM Administrator admin WHERE admin.user.email = :email", Administrator.class)
            .setParameter("email", "admin1@atlansuites.com")
            .getSingleResult();
        Operator frontDesk = findDemoOperator("operator1@atlansuites.com");
        Operator nightShift = findDemoOperator("operator6@atlansuites.com");
        LocalDateTime now = timeService.getCurrentDateTime();
        // Se guardan en orden cronológico: el id ordena las conversaciones de la lista.
        saveChatMessage(frontDesk, admin, ChatSender.ADMIN,
                "Good morning! Three groups arrive before noon today. Please check that their rooms are ready.",
                now.minusMinutes(55), now.minusMinutes(52), false);
        saveChatMessage(frontDesk, admin, ChatSender.OPERATOR,
                "Good morning. The Williams group is already in 4702; the other rooms are being cleaned. I'll let you know when they're ready.",
                now.minusMinutes(50), now.minusMinutes(49), true);
        saveChatMessage(frontDesk, admin, ChatSender.ADMIN,
                "Perfect, thank you.",
                now.minusMinutes(48), now.minusMinutes(47), false);
        ChatMessage reminder = saveChatMessage(nightShift, admin, ChatSender.ADMIN,
                "Remember to send the cash report at the end of your shift.",
                now.minusMinutes(20), null, false);
        saveChatNotification(nightShift.getUser(), NotificationAudience.OPERATOR, nightShift, reminder);
        ChatMessage question = saveChatMessage(frontDesk, admin, ChatSender.OPERATOR,
                "All rooms for today's arrivals are ready. Should I start the early check-ins?",
                now.minusMinutes(4), null, false);
        saveChatNotification(admin.getUser(), NotificationAudience.ADMIN, frontDesk, question);
    }

    private Operator findDemoOperator(String email) {
        return entityManager
            .createQuery("SELECT operator FROM Operator operator WHERE operator.user.email = :email", Operator.class)
            .setParameter("email", email)
            .getSingleResult();
    }

    private ChatMessage saveChatMessage(
        Operator operator,
        Administrator admin,
        ChatSender sender,
        String body,
        LocalDateTime sentAt,
        LocalDateTime readAt,
        boolean hearted
    ) {
        boolean fromAdmin = sender == ChatSender.ADMIN;
        ChatMessage message = ChatMessage
            .builder()
                .operator(operator)
                .sender(sender)
                .senderUserId(fromAdmin ? admin
                    .getUser()
                    .getId() : operator
                    .getUser()
                    .getId())
                .senderName(fromAdmin ? admin.getName() : operator.getName() + " " + operator.getLastName())
                .body(body)
                .sentAt(sentAt)
                .readAt(readAt)
                .hearted(hearted)
                .build();
        entityManager.persist(message);
        return message;
    }

    // Mismo aviso que crea ChatService al enviar un mensaje.
    private void saveChatNotification(User user, NotificationAudience audience, Operator operator, ChatMessage message) {
        entityManager.persist(Notification
            .builder()
                .user(user)
                .audience(audience)
                .type(NotificationType.CHAT_MESSAGE)
                .operatorId(operator.getOperatorId())
                .personName(message.getSenderName())
                .detail(message.getBody())
                .createdAt(message.getSentAt())
                .build());
    }

    // Distribuye idiomas entre las cuentas de demostración sin afectar las creadas por usuarios.
    private User createDemoUser(
        String email,
        String encodedPassword,
        String roleName
    ) {
        User user = roles.createUser(
            email,
            encodedPassword,
            roleName
        );
        List<String> languages = List.of("en", "es", "fr", "zh");
        user.setPreferredLanguage(languages.get(Math.floorMod(email.hashCode(), languages.size())));
        return user;
    }

    /** Conserva fechas, precios, pagos y devoluciones de los ejemplos históricos. */
    private void seedReservationHistory() {
        // Casos de demostración coherentes con el 18 de octubre de 2026.
        // Cada reserva tiene folio. Las confirmadas y estancias realizadas tienen pagos completos.
        Reservation emmaJuneStay = saveReservation("ATL-2026-0001", "emma.thompson@example.com", 4001,
                LocalDate.of(2026, 6, 2), LocalDate.of(2026, 6, 5), 2, ReservationStatus.CHECKED_OUT,
                List.of("breakfast-buffet", "laundry-service"), new BigDecimal("825000"));
        saveReservation("ATL-2026-0002", "emma.thompson@example.com", 4403,
                LocalDate.of(2026, 10, 11), LocalDate.of(2026, 10, 15), 2, ReservationStatus.CHECKED_OUT,
                List.of("breakfast-buffet", "signature-spa"), new BigDecimal("1965000"));
        saveReservation("ATL-2026-0003", "liam.anderson@example.com", 4701,
                LocalDate.of(2027, 11, 20), LocalDate.of(2027, 11, 23), 4, ReservationStatus.CONFIRMED,
                List.of("airport-transfer"));
        saveReservation("ATL-2026-0004", "olivia.martinez@example.com", 4006,
                LocalDate.of(2026, 10, 12), LocalDate.of(2026, 10, 14), 1, ReservationStatus.CHECKED_OUT,
                List.of("room-service"));
        saveReservation("ATL-2026-0005", "noah.williams@example.com", 4003,
                LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 3), 2, ReservationStatus.CANCELLED,
                List.of());
        saveReservation("ATL-2026-0006", "ava.robinson@example.com", 4004,
                LocalDate.of(2027, 12, 18), LocalDate.of(2027, 12, 22), 2, ReservationStatus.PENDING,
                List.of("secure-parking"));

        saveReservation("ATL-2026-0007", "emma.thompson@example.com", 4406,
                LocalDate.of(2026, 10, 16), LocalDate.of(2026, 12, 1), 2, ReservationStatus.CHECKED_IN,
                List.of(), new BigDecimal("20700000"));
        saveReservation("ATL-2026-0008", "emma.thompson@example.com", 4003,
                LocalDate.of(2027, 1, 10), LocalDate.of(2027, 1, 13), 2, ReservationStatus.CONFIRMED,
                List.of("airport-transfer", "breakfast-buffet"), new BigDecimal("1215000"));
        saveReservation("ATL-2026-0009", "emma.thompson@example.com", 4701,
                LocalDate.of(2027, 3, 15), LocalDate.of(2027, 3, 19), 4, ReservationStatus.CONFIRMED,
                List.of("airport-transfer", "breakfast-buffet", "laundry-service", "signature-spa"),
                new BigDecimal("800000"), new BigDecimal("900000"), new BigDecimal("945000"));
        saveReservation("ATL-2026-0010", "emma.thompson@example.com", 4002,
                LocalDate.of(2027, 4, 20), LocalDate.of(2027, 4, 23), 1, ReservationStatus.PENDING,
                List.of("secure-parking"));
        saveReservation("ATL-2026-0011", "emma.thompson@example.com", 4406,
                LocalDate.of(2027, 6, 5), LocalDate.of(2027, 6, 9), 2, ReservationStatus.PENDING,
                List.of("signature-spa", "private-jacuzzi"), new BigDecimal("300000"));
        // Emma pagó un anticipo con tarjeta antes de cancelar. El reembolso se lo devuelve completo.
        Reservation emmaCancelled = saveReservation("ATL-2026-0012", "emma.thompson@example.com", 4702,
                LocalDate.of(2027, 8, 10), LocalDate.of(2027, 8, 12), 4, ReservationStatus.CANCELLED,
                List.of(), new BigDecimal("300000"));
        Reservation emmaAugustStay = saveReservation("ATL-2026-0013", "emma.thompson@example.com", 4001,
                LocalDate.of(2026, 8, 3), LocalDate.of(2026, 8, 6), 2, ReservationStatus.CHECKED_OUT,
                List.of("breakfast-buffet", "laundry-service"),
                new BigDecimal("200000"), new BigDecimal("300000"), new BigDecimal("325000"));

        // Dos estadías terminadas de Emma tienen calificación. ATL-2026-0002 queda sin calificar.
        saveRating(emmaJuneStay, 5, "Quiet room, spotless bathroom and a generous breakfast buffet.");
        saveRating(emmaAugustStay, 4, "Comfortable stay. The laundry service took longer than expected.");
        saveRefund(emmaCancelled, new BigDecimal("300000"), "CARD", RefundReason.CANCELLATION,
                LocalDateTime.of(2026, 10, 10, 15, 30), "Reservation cancelled by the guest. Deposit refunded in full.");
    }

    private record FloorReservationExample(
        String code,
        String clientEmail,
        int roomNumber
    ) {}

    private void seedDecemberFloorExamples() {
        List<FloorReservationExample> examples = List.of(
            new FloorReservationExample(
                "ATL-2026-MAP-01",
                "emma.thompson@example.com",
                4001
            ),
            new FloorReservationExample(
                "ATL-2026-MAP-02",
                "olivia.martinez@example.com",
                4003
            ),
            new FloorReservationExample(
                "ATL-2026-MAP-03",
                "noah.williams@example.com",
                4102
            )
        );
        boolean seeded = seedFloorReservations(
            examples,
            LocalDate.of(
                2026,
                12,
                8
            ),
            LocalDate.of(
                2026,
                12,
                10
            )
        );
        if (seeded) {
            deactivateDecemberFloorExamples();
        }
    }

    private void seedJanuaryFloorExamples() {
        List<FloorReservationExample> examples = List.of(
            new FloorReservationExample(
                "ATL-2027-MAP-01",
                "olivia.martinez@example.com",
                4002
            ),
            new FloorReservationExample(
                "ATL-2027-MAP-02",
                "ava.robinson@example.com",
                4003
            ),
            new FloorReservationExample(
                "ATL-2027-MAP-03",
                "ethan.walker@example.com",
                4004
            ),
            new FloorReservationExample(
                "ATL-2027-MAP-04",
                "sophia.harris@example.com",
                4102
            ),
            new FloorReservationExample(
                "ATL-2027-MAP-05",
                "lucas.clark@example.com",
                4105
            )
        );
        seedFloorReservations(
            examples,
            LocalDate.of(
                2027,
                1,
                5
            ),
            LocalDate.of(
                2027,
                1,
                7
            )
        );
    }

    // Los códigos identifican una tanda ya aplicada y evitan recrearla en una base persistente.
    private boolean seedFloorReservations(
        List<FloorReservationExample> examples,
        LocalDate checkIn,
        LocalDate checkOut
    ) {
        List<String> codes = examples
            .stream()
            .map(FloorReservationExample::code)
            .toList();
        if (reservationRepository.existsByReservationCodeIn(codes)) {
            return false;
        }

        int guests = 2;
        List<Integer> availableRoomNumbers = roomRepository
            .findAvailableForBooking(
                checkIn,
                checkOut,
                guests,
                null
            )
            .stream()
            .map(Room::getNumber)
            .toList();

        // La consulta ya aplica los límites de fechas y deja fuera las unidades ocupadas.
        // Una base sin cuentas de demostración tampoco recibe estas reservas.
        boolean seeded = false;
        for (FloorReservationExample example : examples) {
            if (!availableRoomNumbers.contains(example.roomNumber())
                    || clientRepository.findByEmailIgnoreCase(example.clientEmail()).isEmpty()) {
                continue;
            }
            saveReservation(
                example.code(),
                example.clientEmail(),
                example.roomNumber(),
                checkIn,
                checkOut,
                guests,
                ReservationStatus.CONFIRMED,
                List.of()
            );
            seeded = true;
        }

        return seeded;
    }

    // Se aplica la misma protección de Recepción para conservar estancias
    // vigentes y futuras si alguna de estas unidades se reservó en la base existente.
    private void deactivateDecemberFloorExamples() {
        LocalDate today = timeService.getCurrentDate();
        for (int roomNumber : List.of(4006, 4104, 4203)) {
            Room room = roomRepository.findByNumber(roomNumber).orElse(null);
            if (room != null && !reservationRepository.existsByRoom_RoomIdAndStatusNotAndCheckOutDateAfter(
                room.getRoomId(),
                ReservationStatus.CANCELLED,
                today
            )) {
                room.setActivationStatus(ActivationStatus.INACTIVE);
            }
        }
    }

    /** Genera los casos del tablero con fechas relativas al día de arranque. */
    private void seedFrontDeskExamples() {
        // Tablero del operario: fechas relativas al día en que arranca la aplicación, para que
        // siempre haya llegadas, huéspedes alojados, salidas pendientes y una habitación en limpieza.
        LocalDate today = timeService.getCurrentDate();
        saveReservation("ATL-2026-0014", "liam.anderson@example.com", 4503,
                today, today.plusDays(3), 2, ReservationStatus.CONFIRMED, List.of("breakfast-buffet"));
        saveReservation("ATL-2026-0015", "sophia.harris@example.com", 4005,
                today, today.plusDays(2), 2, ReservationStatus.PENDING, List.of(), new BigDecimal("200000"));
        // Ethan dejó la 4106 esta mañana. Lucas llega hoy y espera a que termine la limpieza.
        saveReservation("ATL-2026-0016", "ethan.walker@example.com", 4106,
                today.minusDays(2), today, 1, ReservationStatus.CHECKED_OUT, List.of());
        saveReservation("ATL-2026-0017", "lucas.clark@example.com", 4106,
                today, today.plusDays(1), 1, ReservationStatus.CONFIRMED, List.of());
        saveReservation("ATL-2026-0018", "mia.lewis@example.com", 4103,
                today.minusDays(3), today, 2, ReservationStatus.CHECKED_IN, List.of("room-service"));
        // Se guarda pendiente para que no se completen sus pagos: los consumos dejan COP 50.000 por cobrar al salir.
        Reservation jamesStay = saveReservation("ATL-2026-0019", "james.young@example.com", 4801,
                today.minusDays(2), today, 3, ReservationStatus.PENDING,
                List.of("laundry-service", "in-room-minibar"), new BigDecimal("1180000"));
        jamesStay.setStatus(ReservationStatus.CHECKED_IN);
    }

    /**
     * Grupos ficticios con huéspedes de varios países para el mapa «Dónde encontrarnos». Las reservas
     * anteriores no tienen este dato y cuentan como «sin informar» (ZZ). El mapa solo muestra las
     * estancias iniciadas o terminadas: el grupo confirmado de Ethan aparecerá cuando haga el check-in.
     */
    private void seedGuestOriginExamples() {
        LocalDate today = timeService.getCurrentDate();
        saveGroupReservation("ATL-2026-0021", "olivia.martinez@example.com", 4701,
                LocalDate.of(2026, 9, 14), LocalDate.of(2026, 9, 18), ReservationStatus.CHECKED_OUT,
                List.of("breakfast-buffet"), Map.of("CO", 2, "MX", 1, "PE", 1));
        // Noah no tiene otra estancia activa. Su habitación debe aparecer ocupada en Recepción.
        roomRepository
            .findByNumber(4702)
            .orElseThrow()
            .setStatus(RoomStatus.OCCUPIED);
        saveGroupReservation("ATL-2026-0022", "noah.williams@example.com", 4702,
                today.minusDays(1), today.plusDays(3), ReservationStatus.CHECKED_IN,
                List.of("guided-city-tour"), Map.of("AU", 2, "NZ", 1));
        saveGroupReservation("ATL-2026-0023", "ava.robinson@example.com", 4802,
                LocalDate.of(2026, 5, 8), LocalDate.of(2026, 5, 12), ReservationStatus.CHECKED_OUT,
                List.of("airport-transfer"), Map.of("CA", 2, "US", 2, "FR", 1));
        saveGroupReservation("ATL-2026-0024", "sophia.harris@example.com", 4901,
                LocalDate.of(2026, 8, 22), LocalDate.of(2026, 8, 25), ReservationStatus.CHECKED_OUT,
                List.of("signature-spa"), Map.of("JP", 2, "KR", 1, "IN", 1));
        saveGroupReservation("ATL-2026-0025", "lucas.clark@example.com", 4901,
                LocalDate.of(2026, 6, 10), LocalDate.of(2026, 6, 14), ReservationStatus.CHECKED_OUT,
                List.of("breakfast-buffet"), Map.of("BR", 3, "AR", 1, "ES", 1));
        saveGroupReservation("ATL-2026-0026", "ethan.walker@example.com", 5001,
                LocalDate.of(2027, 2, 12), LocalDate.of(2027, 2, 15), ReservationStatus.CONFIRMED,
                List.of(), Map.of("DE", 2, "IT", 2, "AT", 1));
    }

    /** Prepara planes al día y atrasados, sus recibos y una reserva que conserva su descuento histórico. */
    private void seedSubscriptionExamples() {
        LocalDateTime now = timeService.getCurrentDateTime();
        // Emma empieza al día sin una fuente de Wompi. Su próximo vencimiento usa el flujo de pago fallido.
        Subscription currentPlan = saveSubscriptionExample("emma.thompson@example.com",
                now.minusDays(2), SubscriptionStatus.UP_TO_DATE);
        saveSubscriptionExample("liam.anderson@example.com", now
            .toLocalDate()
            .minusDays(30)
            .atStartOfDay(),
                SubscriptionStatus.DELAYED);

        // La reserva se creó después de contratar el plan. Las reservas anteriores de Emma siguen sin descuento.
        Room room = roomRepository
            .findByNumber(4001)
            .orElseThrow();
        Service breakfast = serviceRepository
            .findByUrlNameIgnoreCase("breakfast-buffet")
            .orElseThrow();
        Reservation reservation = reservationRepository.save(Reservation
            .builder()
                .reservationCode("ATL-2026-0020")
                .checkInDate(now
                    .toLocalDate()
                    .plusDays(10))
                .checkOutDate(now
                    .toLocalDate()
                    .plusDays(13))
                .guestCount(2)
                .nightlyPrice(room
                    .getRoomType()
                    .getNightlyPrice())
                .discountApplied(true)
                .status(ReservationStatus.CONFIRMED)
                .createdAt(now.minusDays(1))
                .client(currentPlan.getClient())
                .room(room)
                .services(new ArrayList<>(List.of(breakfast)))
                .build());
        saveReservationFolio(reservation, new BigDecimal[0]);
    }

    /** Crea un cliente de demostración con un vencimiento fijo y el folio pagado de su primer periodo. */
    private void seedDevicersSubscriptionExample() {
        String email = "proyectodevicers@gmail.com";
        saveClient(
            "Proyecto",
            "Devicers",
            "1001001012",
            "3001001012",
            email,
            "12345678",
            null,
            "CO"
        );

        LocalDate renewalDate = LocalDate.of(
            2027,
            1,
            1
        );
        // El inicio se calcula hacia atrás para conservar el ciclo de 30 días con esa fecha de renovación.
        LocalDateTime periodStart = renewalDate
            .minusDays(30)
            .atStartOfDay();
        saveSubscriptionExample(
            email,
            periodStart,
            SubscriptionStatus.UP_TO_DATE
        );
    }

    /** El primer pago precede a la afiliación. Un caso atrasado añade un intento rechazado en su vencimiento. */
    private Subscription saveSubscriptionExample(String email, LocalDateTime joinedAt, SubscriptionStatus status) {
        Client client = clientRepository
            .findByEmailIgnoreCase(email)
            .orElseThrow();
        Folio firstFolio = saveSubscriptionFolio(client, null, joinedAt, PaymentStatus.APPROVED);
        Subscription subscription = Subscription
            .builder()
                .client(client)
                .renewalDate(joinedAt
                    .toLocalDate()
                    .plusDays(30))
                .status(SubscriptionStatus.UP_TO_DATE)
                .build();
        // persist registra una entidad nueva en JPA. Los cambios siguientes del folio administrado se sincronizan al confirmar.
        entityManager.persist(subscription);
        firstFolio.setSubscription(subscription);
        if (status == SubscriptionStatus.DELAYED) {
            saveSubscriptionFolio(client, subscription, subscription
                .getRenewalDate()
                .atStartOfDay(),
                    PaymentStatus.REJECTED);
            subscription.setStatus(SubscriptionStatus.DELAYED);
        }
        return subscription;
    }

    /** Cada mensualidad tiene un folio y un intento. Los rechazados no se contabilizan como ingresos. */
    private Folio saveSubscriptionFolio(Client client, Subscription subscription,
            LocalDateTime paidAt, PaymentStatus paymentStatus) {
        Folio folio = Folio
            .builder()
                .subscription(subscription)
                .billingClientId(client.getClientId())
                .concept(FolioConcept.SUBSCRIPTION)
                .billingDate(paidAt.toLocalDate())
                .total(SubscriptionService.PRICE)
                .status(paymentStatus == PaymentStatus.APPROVED ? FolioStatus.PAID : FolioStatus.PENDING)
                .issuedAt(paidAt)
                .build();
        // Estas entidades siguen administradas. Por eso el folio inicial puede enlazarse al plan después del primer pago.
        entityManager.persist(folio);
        entityManager.persist(Payment
            .builder()
                .folio(folio)
                .amount(SubscriptionService.PRICE)
                .paymentMethod("CARD")
                .status(paymentStatus)
                .paidAt(paidAt)
                .build());
        return folio;
    }

    /** Guarda un tipo de habitación creado mediante su builder. */
    private RoomType saveRoomType(
        String name,
        String description,
        BigDecimal nightlyPrice,
        int areaSquareMeters,
        int singleBeds,
        int doubleBeds,
        int bathrooms,
        int tvInches,
        String mainPhoto,
        List<String> secondaryPhotos
    ) {
        String previousName = switch (name) {
            case "Suite" -> "Family Suite";
            case "Penthouse" -> "Presidential Suite";
            default -> name;
        };
        RoomType existing = roomTypeRepository.findByNameIgnoreCase(previousName).orElse(null);
        if (existing != null) {
            // Conserva el identificador, la descripción y las fotos que ya tenía el tipo.
            existing.setName(name);
            existing.setNightlyPrice(nightlyPrice);
            existing.setMaxCapacity(singleBeds + doubleBeds * 2);
            existing.setAreaSquareMeters(BigDecimal.valueOf(areaSquareMeters));
            existing.setSingleBeds(singleBeds);
            existing.setDoubleBeds(doubleBeds);
            existing.setBathrooms(bathrooms);
            existing.setTvInches(tvInches);
            return existing;
        }
        return roomTypeRepository.save(RoomType
            .builder()
                .name(name)
                .description(description)
                .nightlyPrice(nightlyPrice)
                .maxCapacity(singleBeds + doubleBeds * 2)
                .areaSquareMeters(BigDecimal.valueOf(areaSquareMeters))
                .singleBeds(singleBeds)
                .doubleBeds(doubleBeds)
                .bathrooms(bathrooms)
                .tvInches(tvInches)
                .mainPhoto(mainPhoto)
                .secondaryPhotos(new ArrayList<>(secondaryPhotos))
                .build());
    }

    /** Guarda y devuelve el cliente para que la carga pueda completar sus datos de demostración. */
    private Client saveClient(
        String name,
        String lastName,
        String nationalId,
        String phone,
        String email,
        String password,
        String profilePhoto,
        String countryCode
    ) {
        String encodedPassword = passwords.encode(password);
        return clientRepository.save(Client
            .builder()
                .name(name)
                .lastName(lastName)
                .nationalId(nationalId)
                .phone(phone)
                .email(email)
                .password(encodedPassword)
                .user(createDemoUser(email, encodedPassword, "CLIENT"))
                .profilePhoto(profilePhoto)
                .countryCode(countryCode)
                .build());
    }

    /** Guarda una habitación creada mediante su builder. */
    private void saveRoom(Integer number, Integer floor, RoomStatus status, RoomType roomType) {
        roomRepository.save(Room
            .builder()
                .number(number)
                .floor(floor)
                .status(status)
                .roomType(roomType)
                .activationStatus(ActivationStatus.ACTIVE)
                .build());
    }

    /**
     * Guarda una reserva con la tarifa vigente del tipo de habitación y sus servicios. Sin desglose de
     * países: Reservation cuenta a sus huéspedes como «sin informar» (ZZ) antes del INSERT.
     */
    private Reservation saveReservation(String code, String clientEmail, Integer roomNumber, LocalDate checkIn,
            LocalDate checkOut, Integer guestCount, ReservationStatus status, List<String> serviceUrlNames,
            BigDecimal... paymentAmounts) {
        return persistReservation(code, clientEmail, roomNumber, checkIn, checkOut, guestCount, Map.of(),
                status, serviceUrlNames, paymentAmounts);
    }

    /** Guarda un grupo con huéspedes de varios países. guestCount es la suma del desglose. */
    private Reservation saveGroupReservation(String code, String clientEmail, Integer roomNumber, LocalDate checkIn,
            LocalDate checkOut, ReservationStatus status, List<String> serviceUrlNames,
            Map<String, Integer> guestOrigins) {
        return persistReservation(code, clientEmail, roomNumber, checkIn, checkOut,
                GuestOrigins.total(guestOrigins), guestOrigins, status, serviceUrlNames);
    }

    private Reservation persistReservation(String code, String clientEmail, Integer roomNumber, LocalDate checkIn,
            LocalDate checkOut, Integer guestCount, Map<String, Integer> guestOrigins, ReservationStatus status,
            List<String> serviceUrlNames, BigDecimal... paymentAmounts) {
        Room room = roomRepository
            .findByNumber(roomNumber)
            .get();
        List<Service> services = new ArrayList<>();
        serviceUrlNames.forEach(urlName -> services.add(serviceRepository
            .findByUrlNameIgnoreCase(urlName)
            .get()));
        LocalDate createdOn = checkIn.minusDays(14);
        if (createdOn.isAfter(LocalDate.of(2026, 10, 1))) {
            createdOn = LocalDate.of(2026, 10, 1);
        }
        Reservation reservation = reservationRepository.save(Reservation
            .builder()
                .reservationCode(code)
                .checkInDate(checkIn)
                .checkOutDate(checkOut)
                .guestCount(guestCount)
                .nightlyPrice(historicalNightlyPrice(room.getRoomType()))
                .status(status)
                .createdAt(createdOn.atTime(10, 0))
                .client(clientRepository
                    .findByEmailIgnoreCase(clientEmail)
                    .get())
                .room(room)
                .services(services)
                // Copia modificable: Hibernate envuelve el mapa y las correcciones posteriores lo editan.
                .guestOrigins(new HashMap<>(guestOrigins))
                .build());
        saveReservationFolio(reservation, paymentAmounts);
        return reservation;
    }

    /** Mantiene la tarifa pactada en los ejemplos previos a la apertura del nuevo inventario. */
    private BigDecimal historicalNightlyPrice(RoomType type) {
        return switch (type.getName()) {
            case "Deluxe Room" -> new BigDecimal("360000");
            case "Executive Room" -> new BigDecimal("450000");
            case "Suite" -> new BigDecimal("590000");
            default -> type.getNightlyPrice();
        };
    }

    /** Guarda la calificación de una estadía terminada, hecha el día siguiente a la salida. */
    private void saveRating(Reservation reservation, Integer score, String comment) {
        entityManager.persist(Rating
            .builder()
                .reservation(reservation)
                .score(score)
                .comment(comment)
                .createdAt(reservation
                    .getCheckOutDate()
                    .plusDays(1)
                    .atTime(9, 0))
                .build());
    }

    /** Guarda un reembolso aprobado sobre el folio de la reserva, pedido por el cliente (sin operador). */
    private void saveRefund(Reservation reservation, BigDecimal amount, String refundMethod, RefundReason reason,
            LocalDateTime refundedAt, String notes) {
        entityManager.persist(Refund
            .builder()
                .folio(folioRepository
                    .findByReservation_ReservationId(reservation.getReservationId())
                    .get())
                .amount(amount)
                .refundMethod(refundMethod)
                .reason(reason)
                .status(PaymentStatus.APPROVED)
                .notes(notes)
                .refundedAt(refundedAt)
                .build());
    }

    /** Crea folios y pagos de demostración conservando las cuotas explícitas y los precios contratados. */
    private void saveReservationFolio(Reservation reservation, BigDecimal[] paymentAmounts) {
        // La instantánea de la reserva ya incorpora sus precios y el posible descuento histórico.
        BigDecimal total = reservation.getTotal();
        List<BigDecimal> installments = new ArrayList<>(List.of(paymentAmounts));
        BigDecimal paid = BigDecimal.ZERO;
        for (BigDecimal installment : installments) {
            paid = paid.add(installment);
        }
        // Los casos pagados completan su saldo sin sustituir las cuotas ya definidas.
        if (reservation.getStatus() != ReservationStatus.PENDING
                && reservation.getStatus() != ReservationStatus.CANCELLED && paid.compareTo(total) < 0) {
            installments.add(total.subtract(paid));
            paid = total;
        }
        FolioStatus status = reservation.getStatus() == ReservationStatus.CANCELLED ? FolioStatus.CANCELLED
                : paid.compareTo(total) == 0 ? FolioStatus.PAID : FolioStatus.PENDING;
        Folio folio = Folio
            .builder()
                .reservation(reservation)
                .concept(FolioConcept.RESERVATION)
                .total(total)
                .status(status)
                .issuedAt(reservation.getCreatedAt())
                .build();
        entityManager.persist(folio);
        for (Service service : reservation.getServices()) {
            entityManager.persist(FolioItem
                .builder()
                .folio(folio)
                .service(service)
                .concept(service.getName())
                    .unitPrice(service.getPrice())
                .quantity(1)
                .chargedAt(reservation.getCreatedAt())
                .build());
        }
        for (int index = 0; index < installments.size(); index++) {
            entityManager.persist(Payment
                .builder()
                .folio(folio)
                .amount(installments.get(index))
                    .paymentMethod("CARD")
                .status(PaymentStatus.APPROVED)
                    .paidAt(reservation
                        .getCreatedAt()
                        .plusDays(index + 1))
                .build());
        }
    }

    /** Guarda un servicio creado mediante su builder. */
    private void saveService(String name, String urlName, String description, BigDecimal price,
            String category, ActivationStatus activationStatus, String summary, String duration,
            String availability, String location, String mainImageUrl) {
        serviceRepository.save(Service
            .builder()
                .name(name)
                .urlName(urlName)
                .description(description)
                .price(price)
                .category(category)
                .activationStatus(activationStatus)
                .summary(summary)
                .duration(duration)
                .availability(availability)
                .location(location)
                .mainImageUrl(mainImageUrl)
                .secondaryImageUrls(new ArrayList<>())
                .build());
    }

    /**
     * Amplía cada descripción de servicio para que la página de detalle tenga
     * contenido informativo.
     */
    private String buildDetailedDescription(Service service) {
        return service.getDescription()
                + "\n\nAtlan Suites designs this experience around a calm, attentive stay. "
                + service.getSummary()
                + " Our team prepares the service with the same care given to every guest request, "
                + "so the experience feels personal whether you are visiting for business, rest, or a special occasion."
                + "\n\nThe service is offered at " + service.getLocation() + " and is "
                + service
                    .getAvailability()
                    .toLowerCase() + ". Its usual duration is "
                + service.getDuration()
                + ", and our concierge can help coordinate any details before or during your stay.";
    }

    /**
     * Devuelve tres imágenes complementarias para la galería de cada servicio
     * activo.
     */
    private List<String> serviceGalleryImages() {
        return List.of(
                "https://images.unsplash.com/photo-1542314831-068cd1dbfeeb",
                "https://images.unsplash.com/photo-1564501049412-61c2a3083791",
                "https://images.unsplash.com/photo-1551882547-ff40c63fe5fa");
    }
}
