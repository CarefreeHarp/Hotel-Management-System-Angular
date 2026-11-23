package com.example.demo.repository;

import com.example.demo.entities.ChatPhoto;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Fotos del chat. Se buscan con la conversación para que una foto no se lea desde otro chat. */
public interface ChatPhotoRepository extends JpaRepository<ChatPhoto, Integer> {
    Optional<ChatPhoto> findByChatMessageIdAndMessage_Operator_OperatorId(Integer chatMessageId, Integer operatorId);
}
