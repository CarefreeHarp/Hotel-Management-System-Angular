package com.example.demo.repository;

import com.example.demo.entities.ChatMessage;
import com.example.demo.entities.enums.ChatSender;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Consultas del chat del personal. El id del mensaje ordena la conversación aunque el reloj de la aplicación salte. */
public interface ChatMessageRepository extends JpaRepository<ChatMessage, Integer> {
    // Los 50 más recientes, del más nuevo al más antiguo. El servicio los invierte para mostrarlos.
    List<ChatMessage> findTop50ByOperator_OperatorIdOrderByChatMessageIdDesc(Integer operatorId);

    // Página anterior a un mensaje: el botón «Mensajes anteriores» de la conversación.
    List<ChatMessage> findTop50ByOperator_OperatorIdAndChatMessageIdLessThanOrderByChatMessageIdDesc(
        Integer operatorId,
        Integer before
    );

    // Mensajes nuevos desde la última consulta de Angular, en orden de llegada.
    List<ChatMessage> findTop100ByOperator_OperatorIdAndChatMessageIdGreaterThanOrderByChatMessageIdAsc(
        Integer operatorId,
        Integer after
    );

    boolean existsByOperator_OperatorIdAndChatMessageIdLessThan(Integer operatorId, Integer chatMessageId);

    // Un mensaje solo se modifica dentro de su propia conversación.
    Optional<ChatMessage> findByChatMessageIdAndOperator_OperatorId(Integer chatMessageId, Integer operatorId);

    // Último mensaje de cada conversación, para la vista previa de la lista.
    @Query("""
            SELECT message
            FROM ChatMessage message
            WHERE message.operator.operatorId IN :operatorIds
              AND message.chatMessageId = (
                  SELECT MAX(last.chatMessageId)
                  FROM ChatMessage last
                  WHERE last.operator = message.operator
              )
            """)
    List<ChatMessage> findLastMessages(@Param("operatorIds") Collection<Integer> operatorIds);

    // Una fila por mensaje sin leer de ese lado. El servicio las cuenta por conversación.
    @Query("""
            SELECT message.operator.operatorId
            FROM ChatMessage message
            WHERE message.operator.operatorId IN :operatorIds
              AND message.sender = :sender
              AND message.readAt IS NULL
            """)
    List<Integer> findUnreadOperatorIds(
        @Param("operatorIds") Collection<Integer> operatorIds,
        @Param("sender") ChatSender sender
    );

    // Último mensaje de un lado que el otro ya vio. Al abrir la conversación se leen todos los anteriores.
    @Query("""
            SELECT MAX(message.chatMessageId)
            FROM ChatMessage message
            WHERE message.operator.operatorId = :operatorId
              AND message.sender = :sender
              AND message.readAt IS NOT NULL
            """)
    Integer findLastReadId(@Param("operatorId") Integer operatorId, @Param("sender") ChatSender sender);

    // Corazones desde el mensaje más antiguo que Angular tiene en pantalla: también informa los que se quitaron.
    @Query("""
            SELECT message.chatMessageId
            FROM ChatMessage message
            WHERE message.operator.operatorId = :operatorId
              AND message.chatMessageId >= :since
              AND message.hearted = true
            ORDER BY message.chatMessageId
            """)
    List<Integer> findHeartedIds(@Param("operatorId") Integer operatorId, @Param("since") Integer since);

    // Marca como vistos los mensajes que el otro lado envió. Modifying ejecuta un solo UPDATE.
    @Modifying
    @Query("""
            UPDATE ChatMessage message
            SET message.readAt = :readAt
            WHERE message.operator.operatorId = :operatorId
              AND message.sender = :sender
              AND message.readAt IS NULL
            """)
    int markRead(
        @Param("operatorId") Integer operatorId,
        @Param("sender") ChatSender sender,
        @Param("readAt") LocalDateTime readAt
    );
}
