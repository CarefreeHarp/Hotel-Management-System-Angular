package com.example.demo.repository;

import com.example.demo.dto.response.OperatorDTO;
import com.example.demo.entities.Operator;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Consultas y proyecciones de lectura de Operator. */
@Repository
public interface OperatorRepository extends JpaRepository<Operator, Integer> {
    // La cuenta asociada al recurso permite comprobar su propiedad sin cargar todos sus datos.
    boolean existsByOperatorIdAndUser_Id(Integer operatorId, Integer userId);

    // El chat de un operario solo lo abre el administrador que lo tiene a cargo en este momento.
    boolean existsByOperatorIdAndAdmin_User_Id(Integer operatorId, Integer adminUserId);

    // Perfil de operario de la cuenta autenticada: su conversación con el administrador.
    Optional<Operator> findByUser_Id(Integer userId);

    /* Total de operarios de un administrador: un administrador con operarios no se borra. */
    long countByAdmin_AdminId(Integer adminId);

    /* Busca un operario por correo electrónico sin distinguir mayúsculas de minúsculas. */
    @Query("""
            SELECT account
            FROM Operator account
            WHERE LOWER(account.user.email) = LOWER(:email)
            """)
    Optional<Operator> findByEmailIgnoreCase(@Param("email") String email);

    /*
     * 1. Relaciona cada operario con su administrador.
     * 2. Devuelve el DTO con id y nombre del administrador, ordenado por id de operario.
     */
    @Query("""
            SELECT new com.example.demo.dto.response.OperatorDTO(
                operator.operatorId,
                operator.name,
                operator.lastName,
                operator.user.email,
                admin.adminId,
                admin.name
            )
            FROM Operator operator
            JOIN operator.admin admin
            ORDER BY operator.operatorId
            """)
    List<OperatorDTO> findAllForList();

    /*
     * 1. Relaciona los operarios con su administrador y filtra por adminId.
     * 2. Devuelve sus DTO, ordenados por id de operario.
     */
    @Query("""
            SELECT new com.example.demo.dto.response.OperatorDTO(
                operator.operatorId,
                operator.name,
                operator.lastName,
                operator.user.email,
                admin.adminId,
                admin.name
            )
            FROM Operator operator
            JOIN operator.admin admin
            WHERE admin.adminId = :adminId
            ORDER BY operator.operatorId
            """)
    List<OperatorDTO> findAllForListByAdminId(@Param("adminId") Integer adminId);
}
