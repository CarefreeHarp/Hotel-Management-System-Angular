package com.example.demo.security;

import com.example.demo.entities.enums.ChatSender;
import com.example.demo.entities.enums.NotificationAudience;
import com.example.demo.repository.ClientRepository;
import com.example.demo.repository.OperatorRepository;
import com.example.demo.repository.ReservationRepository;
import com.example.demo.repository.WorkerRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

// Comprueba la relación persistida entre cada recurso y la cuenta que autenticó el filtro JWT.
@Service
public class ResourceAccessService {
    private final ClientRepository clients;
    private final WorkerRepository workers;
    private final OperatorRepository operators;
    private final ReservationRepository reservations;

    public ResourceAccessService(
        ClientRepository clients,
        WorkerRepository workers,
        OperatorRepository operators,
        ReservationRepository reservations
    ) {
        this.clients = clients;
        this.workers = workers;
        this.operators = operators;
        this.reservations = reservations;
    }

    // Obtiene el principal ya validado por el filtro. Los identificadores recibidos por HTTP no prueban identidad.
    private Integer authenticatedUserId() {
        Authentication authentication = SecurityContextHolder
            .getContext()
            .getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Integer userId)) {
            throw new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                "Authentication is required."
            );
        }
        return userId;
    }

    private boolean hasRole(String role) {
        Authentication authentication = SecurityContextHolder
            .getContext()
            .getAuthentication();
        return authentication != null && authentication
            .getAuthorities()
            .stream()
            .anyMatch(authority -> role.equals(authority.getAuthority()));
    }

    private void deny() {
        throw new ResponseStatusException(
            HttpStatus.FORBIDDEN,
            "Access is denied."
        );
    }

    public void requireStaff() {
        if (!hasRole("ADMIN") && !hasRole("OPERATOR")) {
            deny();
        }
    }

    // Cuenta autenticada de la petición. Las notificaciones se leen siempre de esta cuenta.
    public Integer currentUserId() {
        return authenticatedUserId();
    }

    // Cuenta que ejecuta la operación, o null en los procesos de medianoche que no tienen sesión.
    public Integer actingUserId() {
        Authentication authentication = SecurityContextHolder
            .getContext()
            .getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof Integer userId ? userId : null;
    }

    // Recepción y administración actúan en nombre del hotel. Distingue, por ejemplo, quién canceló una reserva.
    public boolean isStaff() {
        return hasRole("ADMIN") || hasRole("OPERATOR");
    }

    // Cada área de notificaciones coincide con un rol. Una cuenta solo lee las áreas de sus propios roles.
    public void requireAudience(NotificationAudience audience) {
        if (audience == null || !hasRole(audience.name())) {
            deny();
        }
    }

    // Administración y recepción pueden consultar o editar clientes. El cliente solo su propio perfil.
    public void requireClientOrStaff(Integer clientId) {
        if (hasRole("ADMIN") || hasRole("OPERATOR")) {
            return;
        }
        requireOwnClient(clientId);
    }

    // Se utiliza incluso cuando la petición aporta el clientId en una cotización, reserva o suscripción.
    public void requireOwnClient(Integer clientId) {
        Integer userId = authenticatedUserId();
        if (!hasRole("CLIENT") || clientId == null || !clients.existsByClientIdAndUser_Id(
            clientId,
            userId
        )) {
            deny();
        }
    }

    public void requireWorkerOrAdmin(Integer workerId) {
        if (hasRole("ADMIN")) {
            return;
        }
        Integer userId = authenticatedUserId();
        if (!(hasRole("JANITOR") || hasRole("LABORER")) ||
            !workers.existsByWorkerIdAndUser_Id(
            workerId,
            userId
        )) {
            deny();
        }
    }

    public void requireOperatorOrAdmin(Integer operatorId) {
        if (hasRole("ADMIN")) {
            return;
        }
        requireOwnOperator(operatorId);
    }

    public void requireOwnOperator(Integer operatorId) {
        Integer userId = authenticatedUserId();
        if (!hasRole("OPERATOR") || !operators.existsByOperatorIdAndUser_Id(
            operatorId,
            userId
        )) {
            deny();
        }
    }

    // Lado del chat de la cuenta. Un correo no puede ser a la vez de administrador y de operario.
    public ChatSender requireChatSide() {
        authenticatedUserId();
        if (hasRole("ADMIN")) {
            return ChatSender.ADMIN;
        }
        if (!hasRole("OPERATOR")) {
            deny();
        }
        return ChatSender.OPERATOR;
    }

    // El chat de un operario lo abren él mismo y el administrador que lo tiene a cargo ahora.
    // Un administrador anterior pierde el acceso al reasignarlo; el nuevo ve todo el historial.
    public ChatSender requireChatParticipant(Integer operatorId) {
        Integer userId = authenticatedUserId();
        boolean admin = hasRole("ADMIN") && operators.existsByOperatorIdAndAdmin_User_Id(
            operatorId,
            userId
        );
        if (!admin && !(hasRole("OPERATOR") && operators.existsByOperatorIdAndUser_Id(
            operatorId,
            userId
        ))) {
            deny();
        }
        return admin ? ChatSender.ADMIN : ChatSender.OPERATOR;
    }

    // Las consultas y cancelaciones permiten al personal autorizado. Para un cliente se compara el dueño de la reserva.
    public void requireReservationOrStaff(Integer reservationId) {
        if (hasRole("ADMIN") || hasRole("OPERATOR")) {
            return;
        }
        Integer userId = authenticatedUserId();
        if (!hasRole("CLIENT") || !reservations.existsByReservationIdAndClient_User_Id(
            reservationId,
            userId
        )) {
            deny();
        }
    }

    // Las ediciones y pagos de cliente requieren que ambos identificadores correspondan a la misma cuenta.
    public void requireOwnReservation(
        Integer reservationId,
        Integer clientId
    ) {
        requireOwnClient(clientId);
        Integer userId = authenticatedUserId();
        if (!reservations.existsByReservationIdAndClient_User_Id(
            reservationId,
            userId
        )) {
            deny();
        }
    }
}
