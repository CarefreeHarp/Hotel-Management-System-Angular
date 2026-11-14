package com.example.demo.repository;

import com.example.demo.dto.response.ServiceCatalogDTO;
import com.example.demo.dto.response.ServiceListDTO;
import com.example.demo.entities.Service;
import com.example.demo.entities.enums.ActivationStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

/** Consultas y proyecciones de lectura de Service. */
@Repository
public interface ServiceRepository extends JpaRepository<Service, Integer> {

    /* Busca un servicio por su nombre de URL sin distinguir mayúsculas de minúsculas. */
    Optional<Service> findByUrlNameIgnoreCase(String urlName);

    /* Total de servicios del catálogo para el panel. */
    long countByActivationStatus(ActivationStatus activationStatus);

    // Servicios activos e inactivos del panel, sin descripción ni galería.
    @Query("""
            SELECT new com.example.demo.dto.response.ServiceListDTO(
                service.serviceId,
                service.name,
                service.summary,
                service.category,
                service.price,
                service.mainImageUrl,
                service.activationStatus
            )
            FROM Service service
            ORDER BY service.serviceId
            """)
    List<ServiceListDTO> findAllForList();

    // Servicios activos para los huéspedes, sin la galería.
    @Query("""
            SELECT new com.example.demo.dto.response.ServiceCatalogDTO(
                service.serviceId,
                service.name,
                service.summary,
                service.description,
                service.category,
                service.price,
                service.duration,
                service.availability,
                service.location,
                service.mainImageUrl
            )
            FROM Service service
            WHERE service.activationStatus = com.example.demo.entities.enums.ActivationStatus.ACTIVE
            ORDER BY service.serviceId
            """)
    List<ServiceCatalogDTO> findAllForCatalog();
}
