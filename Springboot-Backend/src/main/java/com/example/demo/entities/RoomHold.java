package com.example.demo.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Builder;
import lombok.Getter;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

@Getter
@Builder
@Entity
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "room_holds", indexes = {
    @Index(name = "ix_room_holds_stay", columnList = "room_id,check_in,check_out,expires_at")
})
public class RoomHold {
    // Identificador de una retención. La reserva definitiva se guarda por separado.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // La exclusión de estancias cruzadas se comprueba bajo el bloqueo del tipo.
    @Column(name = "room_id", nullable = false)
    private Integer roomId;

    // Solo se mantiene una selección vigente por cliente.
    @Column(name = "client_id", nullable = false, unique = true)
    private Integer clientId;

    // Primera noche incluida en la retención.
    @Column(name = "check_in", nullable = false)
    private LocalDate checkIn;

    // Fecha de salida excluida de la retención.
    @Column(name = "check_out", nullable = false)
    private LocalDate checkOut;

    // Usa hora real. Al alcanzar este instante la fila deja de excluir la habitación.
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    public boolean matches(
        Integer selectedRoomId,
        LocalDate selectedCheckIn,
        LocalDate selectedCheckOut
    ) {
        return roomId.equals(selectedRoomId)
            && checkIn.equals(selectedCheckIn)
            && checkOut.equals(selectedCheckOut);
    }
}
