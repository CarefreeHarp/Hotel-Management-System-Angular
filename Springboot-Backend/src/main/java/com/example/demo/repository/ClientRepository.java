package com.example.demo.repository;

import com.example.demo.dto.response.ClientListDTO;
import com.example.demo.entities.Client;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

/** Consultas y proyecciones de lectura de Client. */
@Repository
public interface ClientRepository extends JpaRepository<Client, Integer> {
    // La cuenta asociada al recurso permite comprobar su propiedad sin cargar todos sus datos.
    boolean existsByClientIdAndUser_Id(Integer clientId, Integer userId);

    // Perfil de cliente de la cuenta autenticada. El asistente lo usa para aplicar beneficios sin recibir un clientId.
    Optional<Client> findByUser_Id(Integer userId);

    // Busca por la identidad firmada por Google, sin depender de cambios de correo.
    Optional<Client> findByGoogleSubject(String googleSubject);

    // Serializa contratación, renovación, cancelación y baja del mismo cliente.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT client
            FROM Client client
            WHERE client.clientId = :id
            """)
    Optional<Client> lockForSubscription(@Param("id") Integer id);

    /* Busca un cliente por correo electrónico sin distinguir mayúsculas de minúsculas. */
    @Query("""
            SELECT account
            FROM Client account
            WHERE LOWER(account.user.email) = LOWER(:email)
            """)
    Optional<Client> findByEmailIgnoreCase(@Param("email") String email);

    /* Busca un cliente por su número de identificación nacional. */
    Optional<Client> findByNationalId(String nationalId);

    // LEFT JOIN conserva los clientes sin plan. La suscripción única cuenta incluso en DELAYED.
    @Query("""
            SELECT new com.example.demo.dto.response.ClientListDTO(
                client.clientId,
                client.name,
                client.lastName,
                client.nationalId,
                client.user.email,
                client.phone,
                CASE WHEN subscription.subscriptionId IS NOT NULL THEN true ELSE false END
            )
            FROM Client client
            LEFT JOIN Subscription subscription ON subscription.client = client
            ORDER BY client.clientId
            """)
    List<ClientListDTO> findAllForList();
}
