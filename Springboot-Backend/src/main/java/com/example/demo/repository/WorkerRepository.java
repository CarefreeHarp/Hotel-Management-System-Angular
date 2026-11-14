package com.example.demo.repository;

import com.example.demo.entities.Worker;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Consultas de Worker. */
@Repository
public interface WorkerRepository extends JpaRepository<Worker, Integer> {
    // La cuenta asociada al recurso permite comprobar su propiedad sin cargar todos sus datos.
    boolean existsByWorkerIdAndUser_Id(Integer workerId, Integer userId);


    /* Busca un trabajador por correo electrónico sin distinguir mayúsculas de minúsculas. */
    @Query("""
            SELECT account
            FROM Worker account
            WHERE LOWER(account.user.email) = LOWER(:email)
            """)
    Optional<Worker> findByEmailIgnoreCase(@Param("email") String email);

    /* Todos los trabajadores ordenados por id, para la tabla del administrador. */
    List<Worker> findAllByOrderByWorkerIdAsc();
}
