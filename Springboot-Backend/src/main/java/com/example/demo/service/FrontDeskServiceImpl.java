package com.example.demo.service;

import com.example.demo.dto.FrontDeskBoard.RoomToPrepare;
import com.example.demo.dto.FrontDeskBoard.Stay;
import com.example.demo.dto.FrontDeskBoard;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.Room;
import com.example.demo.entities.enums.RoomStatus;
import com.example.demo.repository.ReservationRepository;
import com.example.demo.repository.RoomRepository;
import com.example.demo.service.interfaces.FrontDeskService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lee las cuatro listas del tablero en una misma lectura consistente. Son listas
 * cortas del día, así que cada saldo reutiliza el cálculo del detalle de la reserva.
 */
@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class FrontDeskServiceImpl implements FrontDeskService {
    private final TimeService timeService;
    private final ReservationRepository reservationRepository;
    private final RoomRepository roomRepository;
    private final ReservationBillingService billingService;

    public FrontDeskServiceImpl(TimeService timeService, ReservationRepository reservationRepository, RoomRepository roomRepository,
            ReservationBillingService billingService) {
        this.timeService = timeService;
        this.reservationRepository = reservationRepository;
        this.roomRepository = roomRepository;
        this.billingService = billingService;
    }

    @Override
    public FrontDeskBoard readBoard() {
        LocalDate today = timeService.getCurrentDate();
        List<Stay> arrivals = new ArrayList<>();
        Set<Integer> arrivalRooms = new HashSet<>();
        for (Reservation reservation : reservationRepository.findArrivals(today)) {
            arrivals.add(stay(reservation));
            if (reservation.getRoom() != null) {
                arrivalRooms.add(reservation.getRoom().getRoomId());
            }
        }
        List<Stay> inHouse = new ArrayList<>();
        List<Stay> departures = new ArrayList<>();
        for (Reservation reservation : reservationRepository.findInHouse()) {
            Stay stay = stay(reservation);
            inHouse.add(stay);
            // Una salida vencida sigue pendiente hasta registrar el check-out.
            if (!reservation.getCheckOutDate().isAfter(today)) {
                departures.add(stay);
            }
        }
        return new FrontDeskBoard(today, arrivals, inHouse, departures, roomsToPrepare(arrivalRooms, null));
    }

    @Override
    public List<RoomToPrepare> readRooms(RoomStatus status) {
        Set<Integer> arrivalRooms = new HashSet<>();
        for (Reservation reservation : reservationRepository.findArrivals(timeService.getCurrentDate())) {
            if (reservation.getRoom() != null) {
                arrivalRooms.add(reservation.getRoom().getRoomId());
            }
        }
        return roomsToPrepare(arrivalRooms, status);
    }

    /**
     * Habitaciones en limpieza o mantenimiento; con status solo las de ese estado.
     * Las que esperan una llegada se preparan primero.
     */
    private List<RoomToPrepare> roomsToPrepare(Set<Integer> arrivalRooms, RoomStatus status) {
        List<RoomToPrepare> rooms = new ArrayList<>();
        List<RoomToPrepare> withoutArrival = new ArrayList<>();
        for (Room room : roomRepository.findToPrepare()) {
            if (status != null && room.getStatus() != status) {
                continue;
            }
            boolean arrivalExpected = arrivalRooms.contains(room.getRoomId());
            RoomToPrepare row = new RoomToPrepare(room.getRoomId(), room.getNumber(), room.getFloor(),
                    room.getRoomType().getName(), room.getStatus(), arrivalExpected);
            if (arrivalExpected) {
                rooms.add(row);
            } else {
                withoutArrival.add(row);
            }
        }
        rooms.addAll(withoutArrival);
        return rooms;
    }

    private Stay stay(Reservation reservation) {
        Room room = reservation.getRoom();
        boolean hasClient = reservation.getClient() != null;
        return new Stay(reservation.getReservationId(), reservation.getReservationCode(),
                hasClient ? reservation.getClient().getClientId() : null,
                hasClient ? reservation.getClient().getName() + " " + reservation.getClient().getLastName() : null,
                reservation.getGuestCount(), reservation.getCheckInDate(), reservation.getCheckOutDate(),
                reservation.getStatus(),
                room == null ? null : room.getNumber(),
                room == null ? null : room.getRoomType().getName(),
                room == null ? null : room.getStatus(),
                billingService.detail(reservation).balance());
    }
}
