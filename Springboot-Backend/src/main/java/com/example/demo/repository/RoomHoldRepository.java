package com.example.demo.repository;

import com.example.demo.entities.RoomHold;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface RoomHoldRepository extends JpaRepository<RoomHold, Long> {
    Optional<RoomHold> findByClientId(Integer clientId);

    // Excluye la selección propia y los cruces con estancias que solo tocan el día de salida.
    @Query("""
        SELECT DISTINCT hold.roomId
        FROM RoomHold hold
        WHERE hold.checkIn < :checkOut
          AND hold.checkOut > :checkIn
          AND hold.expiresAt > :now
          AND (:clientId IS NULL OR hold.clientId <> :clientId)
        """)
    List<Integer> findHeldRoomIds(
        LocalDate checkIn,
        LocalDate checkOut,
        Instant now,
        Integer clientId
    );

    // La limpieza puede ganar la carrera y haber eliminado ya la fila. Borrar cero filas también es válido.
    @Modifying
    @Query("""
        DELETE FROM RoomHold hold
        WHERE hold.clientId = :clientId
          AND hold.roomId = :roomId
          AND hold.checkIn = :checkIn
          AND hold.checkOut = :checkOut
        """)
    int releaseMatchingHold(
        Integer clientId,
        Integer roomId,
        LocalDate checkIn,
        LocalDate checkOut
    );

    @Modifying
    @Query("DELETE FROM RoomHold hold WHERE hold.id = :id")
    int deleteHold(Long id);

    @Modifying
    @Query("DELETE FROM RoomHold hold WHERE hold.expiresAt <= :now")
    int deleteExpiredHolds(Instant now);
}
