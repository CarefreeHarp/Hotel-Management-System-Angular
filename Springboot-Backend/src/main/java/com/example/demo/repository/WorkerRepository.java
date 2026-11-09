package com.example.demo.repository;

import com.example.demo.entities.Worker;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Consultas de Worker. */
@Repository
public interface WorkerRepository extends JpaRepository<Worker, Integer> {

    /* Busca un trabajador por correo electrónico sin distinguir mayúsculas de minúsculas. */
    Optional<Worker> findByEmailIgnoreCase(String email);

    /* Todos los trabajadores ordenados por id, para la tabla del administrador. */
    List<Worker> findAllByOrderByWorkerIdAsc();
}
