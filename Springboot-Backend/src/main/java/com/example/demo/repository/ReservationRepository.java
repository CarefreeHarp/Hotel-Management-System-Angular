package com.example.demo.repository;

import com.example.demo.dto.response.GuestCountryTotalDTO;
import com.example.demo.dto.response.ReservationDTO;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.enums.ReservationStatus;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Consultas y proyecciones de lectura de Reservation. */
@Repository
public interface ReservationRepository extends JpaRepository<Reservation, Integer> {
    // Usa el mismo cruce de fechas del catálogo. Una partida puede coincidir con la siguiente llegada.
    @Query("""
            SELECT DISTINCT reservation.room.roomId
            FROM Reservation reservation
            WHERE reservation.room IS NOT NULL
              AND reservation.status <> com.example.demo.entities.enums.ReservationStatus.CANCELLED
              AND reservation.checkInDate < :checkOut
              AND reservation.checkOutDate > :checkIn
            """)
    List<Integer> findOccupiedRoomIds(
        @Param("checkIn") LocalDate checkIn,
        @Param("checkOut") LocalDate checkOut
    );

    // La cuenta asociada al recurso permite comprobar su propiedad sin cargar todos sus datos.
    boolean existsByReservationIdAndClient_User_Id(Integer reservationId, Integer userId);


    // El UPDATE solo afecta estancias vencidas sin check-in. No modifica folios, pagos ni habitaciones.
    // El filtro de estado se aplica en la BD para respetar un check-in concurrente ya confirmado.
    @Modifying
    @Query("""
            UPDATE Reservation reservation
            SET reservation.status = com.example.demo.entities.enums.ReservationStatus.NO_SHOW
            WHERE reservation.status IN (com.example.demo.entities.enums.ReservationStatus.PENDING,
                                         com.example.demo.entities.enums.ReservationStatus.CONFIRMED)
              AND reservation.checkOutDate <= :day
            """)
    int markNoShows(@Param("day") LocalDate day);

    // Bloquea las mismas reservas que cerrará markNoShows, así el aviso llega exactamente a esos clientes.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT reservation
            FROM Reservation reservation
            WHERE reservation.status IN (com.example.demo.entities.enums.ReservationStatus.PENDING,
                                         com.example.demo.entities.enums.ReservationStatus.CONFIRMED)
              AND reservation.checkOutDate <= :day
            """)
    List<Reservation> lockNoShowCandidates(@Param("day") LocalDate day);

    // Recordatorios de medianoche: reservas en un estado que llegan o salen en una fecha.
    List<Reservation> findByStatusAndCheckInDate(ReservationStatus status, LocalDate checkInDate);

    List<Reservation> findByStatusAndCheckOutDate(ReservationStatus status, LocalDate checkOutDate);

    List<Reservation> findByStatusInAndCheckInDate(Collection<ReservationStatus> statuses, LocalDate checkInDate);

    // PESSIMISTIC_WRITE hace esperar otras escrituras sobre esta reserva hasta que termine la transacción.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT reservation
            FROM Reservation reservation
            WHERE reservation.reservationId = :id
            """)
    Optional<Reservation> lockForEditing(@Param("id") Integer id);

    /*
     * 1. Incorpora habitación, tipo y cliente con LEFT JOIN.
     * 2. Filtra por clientId y arma el DTO con los datos disponibles.
     * 3. Ordena por llegada, de la más reciente a la más antigua.
     */
    @Query("""
            SELECT new com.example.demo.dto.response.ReservationDTO(
                reservation.reservationId,
                reservation.reservationCode,
                reservation.checkInDate,
                reservation.checkOutDate,
                reservation.guestCount,
                reservation.status,
                room.number,
                roomType.roomTypeId,
                roomType.name,
                client.clientId,
                CONCAT(client.name, ' ', client.lastName),
                reservation.createdAt,
                roomType.mainPhoto
            )
            FROM Reservation reservation
            LEFT JOIN reservation.room room
            LEFT JOIN room.roomType roomType
            LEFT JOIN reservation.client client
            WHERE reservation.client.clientId = :clientId
            ORDER BY reservation.checkInDate DESC
            """)
    List<ReservationDTO> findAllForListByClientId(@Param("clientId") Integer clientId);

    /*
     * 1. LEFT JOIN conserva reservas aunque falten habitación o cliente.
     * 2. Arma los DTO y los ordena de la llegada más reciente a la más antigua.
     */
    @Query("""
            SELECT new com.example.demo.dto.response.ReservationDTO(
                reservation.reservationId,
                reservation.reservationCode,
                reservation.checkInDate,
                reservation.checkOutDate,
                reservation.guestCount,
                reservation.status,
                room.number,
                roomType.roomTypeId,
                roomType.name,
                client.clientId,
                CONCAT(client.name, ' ', client.lastName),
                reservation.createdAt,
                roomType.mainPhoto
            )
            FROM Reservation reservation
            LEFT JOIN reservation.room room
            LEFT JOIN room.roomType roomType
            LEFT JOIN reservation.client client
            ORDER BY reservation.checkInDate DESC
            """)
    List<ReservationDTO> findAllForList();

    /*
     * Llegadas del tablero del operario:
     * 1. Reservas pendientes o confirmadas cuya llegada es hoy o ya pasó.
     * 2. La salida sigue en el futuro: las atrasadas aparecen hasta que termina su estancia.
     * 3. Ordena primero las atrasadas y después por número de habitación.
     */
    @Query("""
            SELECT reservation
            FROM Reservation reservation
            LEFT JOIN reservation.room room
            WHERE reservation.status IN (com.example.demo.entities.enums.ReservationStatus.PENDING,
                                         com.example.demo.entities.enums.ReservationStatus.CONFIRMED)
              AND reservation.checkInDate <= :today
              AND reservation.checkOutDate > :today
            ORDER BY reservation.checkInDate, room.number
            """)
    List<Reservation> findArrivals(@Param("today") LocalDate today);

    /* Huéspedes alojados: primero las salidas más próximas y después por número de habitación. */
    @Query("""
            SELECT reservation
            FROM Reservation reservation
            LEFT JOIN reservation.room room
            WHERE reservation.status = com.example.demo.entities.enums.ReservationStatus.CHECKED_IN
            ORDER BY reservation.checkOutDate, room.number
            """)
    List<Reservation> findInHouse();

    // Modifying ejecuta el UPDATE en la BD y devuelve las filas afectadas. Conserva las reservas y no refresca entidades ya cargadas.
    @Modifying
    @Query("""
            UPDATE Reservation reservation
            SET reservation.client = null
            WHERE reservation.client.clientId = :clientId
            """)
    int clearClient(@Param("clientId") Integer clientId);

    boolean existsByReservationCodeIn(List<String> reservationCodes);

    /* Total de reservas de una habitación. */
    long countByRoom_RoomId(Integer roomId);

    /* Total de reservas que incluyen un servicio. */
    long countByServices_ServiceId(Integer serviceId);

    // La salida marca el final de la estancia: también protege reservas en curso.
    boolean existsByRoom_RoomIdAndStatusNotAndCheckOutDateAfter(
            Integer roomId, ReservationStatus status, LocalDate date);

    boolean existsByServices_ServiceIdAndStatusNotAndCheckOutDateAfter(
            Integer serviceId, ReservationStatus status, LocalDate date);

    // Indica si la habitación tiene un huésped alojado al terminar su limpieza o mantenimiento.
    boolean existsByRoom_RoomIdAndStatus(Integer roomId, ReservationStatus status);

    // Reservas del titular en los estados indicados, bloqueadas para mover sus huéspedes al país corregido.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT reservation
            FROM Reservation reservation
            WHERE reservation.client.clientId = :clientId
              AND reservation.status IN :statuses
            """)
    List<Reservation> lockByClientAndStatus(
            @Param("clientId") Integer clientId,
            @Param("statuses") Collection<ReservationStatus> statuses);

    /*
     * Huéspedes por país de las reservas en los estados indicados (el mapa usa CHECKED_IN y CHECKED_OUT).
     * 1. Cada reserva tiene una fila por país en reservation_guest_origin: KEY es el país y VALUE los huéspedes.
     * 2. Se suma por país. El check-out solo cambia el estado de la misma reserva, así que nadie cuenta dos veces.
     * 3. Ordena por código para que la respuesta pública sea estable.
     */
    @Query("""
            SELECT new com.example.demo.dto.response.GuestCountryTotalDTO(KEY(origin), SUM(VALUE(origin)))
            FROM Reservation reservation
            JOIN reservation.guestOrigins origin
            WHERE reservation.status IN :statuses
            GROUP BY KEY(origin)
            ORDER BY KEY(origin)
            """)
    List<GuestCountryTotalDTO> sumGuestsByCountry(@Param("statuses") Collection<ReservationStatus> statuses);
}
