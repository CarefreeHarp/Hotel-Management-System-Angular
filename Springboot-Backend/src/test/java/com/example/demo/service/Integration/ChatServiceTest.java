package com.example.demo.service.Integration;

import com.example.demo.dto.response.ChatConversationDTO;
import com.example.demo.dto.response.ChatMessageDTO;
import com.example.demo.dto.response.ChatThreadDTO;
import com.example.demo.dto.response.NotificationDTO;
import com.example.demo.dto.response.NotificationFeedDTO;
import com.example.demo.entities.Administrator;
import com.example.demo.entities.Operator;
import com.example.demo.entities.enums.ChatSender;
import com.example.demo.entities.enums.NotificationAudience;
import com.example.demo.entities.enums.NotificationType;
import com.example.demo.exception.FieldException;
import com.example.demo.service.ChatService;
import com.example.demo.service.NotificationService;
import com.example.demo.service.RoleService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import javax.imageio.ImageIO;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Recorre el chat del personal con servicios reales, JPA y H2: mensajes, avisos de la campanita,
 * marcas de visto, corazones, fotos, páginas anteriores y el cambio de administrador. Cada prueba
 * se revierte al terminar. El controlador ya comprobó el lado; aquí se pasa explícitamente.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class ChatServiceTest {

    @Autowired
    private ChatService chatService;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private RoleService roleService;

    @PersistenceContext
    private EntityManager entityManager;

    private Administrator ana;
    private Administrator bruno;
    private Operator carla;

    @BeforeEach
    public void setUp() {
        ana = saveAdmin("Ana Admin", "ana.chat@test.com");
        bruno = saveAdmin("Bruno Admin", "bruno.chat@test.com");
        carla = saveOperator("Carla", "Diaz", "carla.chat@test.com", ana);
    }

    @Test
    public void ChatService_send_AdminMessageReachesOperatorBell() {
        // act
        ChatMessageDTO message = chatService.send(carla.getOperatorId(), userId(ana), ChatSender.ADMIN,
                "  Please check room 4702.  ", null);

        // assert
        // El texto se guarda sin espacios sobrantes y con el nombre de quien escribe.
        Assertions
            .assertThat(message.body())
            .isEqualTo("Please check room 4702.");
        Assertions
            .assertThat(message.sender())
            .isEqualTo(ChatSender.ADMIN);
        Assertions
            .assertThat(message.senderName())
            .isEqualTo("Ana Admin");
        Assertions
            .assertThat(message.mine())
            .isTrue();
        Assertions
            .assertThat(message.photo())
            .isFalse();
        // El operario recibe el aviso en su área; el administrador no se avisa a sí mismo.
        NotificationFeedDTO operatorFeed = notificationService.feed(userId(carla), NotificationAudience.OPERATOR);
        Assertions
            .assertThat(operatorFeed.unread())
            .isEqualTo(1);
        NotificationDTO notice = operatorFeed
            .notifications()
            .get(0);
        Assertions
            .assertThat(notice.type())
            .isEqualTo(NotificationType.CHAT_MESSAGE);
        Assertions
            .assertThat(notice.operatorId())
            .isEqualTo(carla.getOperatorId());
        Assertions
            .assertThat(notice.personName())
            .isEqualTo("Ana Admin");
        Assertions
            .assertThat(notice.detail())
            .isEqualTo("Please check room 4702.");
        Assertions
            .assertThat(notificationService
                .feed(userId(ana), NotificationAudience.ADMIN)
                .unread())
            .isZero();
    }

    @Test
    public void ChatService_thread_ReportsNewMessagesSeenMarkAndHearts() {
        // arrange
        ChatMessageDTO hello = chatService.send(carla.getOperatorId(), userId(ana), ChatSender.ADMIN, "Hello", null);
        ChatMessageDTO reply = chatService.send(carla.getOperatorId(), userId(carla), ChatSender.OPERATOR, "Hi", null);

        // act
        ChatThreadDTO opened = chatService.thread(carla.getOperatorId(), userId(ana), ChatSender.ADMIN, null, null, null);
        chatService.markRead(carla.getOperatorId(), userId(carla), ChatSender.OPERATOR);
        chatService.setHeart(carla.getOperatorId(), reply.messageId(), userId(ana), ChatSender.ADMIN, true);
        // Repetir el corazón no cambia nada ni avisa otra vez.
        chatService.setHeart(carla.getOperatorId(), reply.messageId(), userId(ana), ChatSender.ADMIN, true);
        ChatThreadDTO polled = chatService.thread(carla.getOperatorId(), userId(ana), ChatSender.ADMIN,
                reply.messageId(), null, hello.messageId());

        // assert
        // Al abrir: los dos mensajes en orden, sin anteriores, y aún sin visto.
        Assertions
            .assertThat(opened.messages())
            .extracting(ChatMessageDTO::body, ChatMessageDTO::mine)
            .containsExactly(Assertions.tuple("Hello", true), Assertions.tuple("Hi", false));
        Assertions
            .assertThat(opened.hasOlder())
            .isFalse();
        Assertions
            .assertThat(opened.seenUpTo())
            .isNull();
        // En la consulta siguiente: nada nuevo, el saludo ya visto y el corazón en la respuesta.
        Assertions
            .assertThat(polled.messages())
            .isEmpty();
        Assertions
            .assertThat(polled.hasOlder())
            .isNull();
        Assertions
            .assertThat(polled.seenUpTo())
            .isEqualTo(hello.messageId());
        Assertions
            .assertThat(polled.heartedIds())
            .containsExactly(reply.messageId());
        // Abrir la conversación retiró el aviso del operario; el corazón dejó uno nuevo, solo uno.
        NotificationFeedDTO operatorFeed = notificationService.feed(userId(carla), NotificationAudience.OPERATOR);
        Assertions
            .assertThat(operatorFeed.unread())
            .isEqualTo(1);
        Assertions
            .assertThat(operatorFeed.notifications())
            .filteredOn(notice -> notice.type() == NotificationType.CHAT_REACTION)
            .singleElement()
            .satisfies(notice -> {
                Assertions
                    .assertThat(notice.personName())
                    .isEqualTo("Ana Admin");
                Assertions
                    .assertThat(notice.detail())
                    .isEqualTo("Hi");
            });
    }

    @Test
    public void ChatService_setHeart_RemovingItIsReportedToTheOtherSide() {
        // arrange
        ChatMessageDTO reply = chatService.send(carla.getOperatorId(), userId(carla), ChatSender.OPERATOR, "Done", null);
        chatService.setHeart(carla.getOperatorId(), reply.messageId(), userId(ana), ChatSender.ADMIN, true);

        // act
        ChatMessageDTO removed = chatService.setHeart(carla.getOperatorId(), reply.messageId(), userId(ana),
                ChatSender.ADMIN, false);
        ChatThreadDTO polled = chatService.thread(carla.getOperatorId(), userId(carla), ChatSender.OPERATOR,
                reply.messageId(), null, reply.messageId());

        // assert
        // La lista vacía le indica a Angular que quite el corazón que tenía en pantalla.
        Assertions
            .assertThat(removed.hearted())
            .isFalse();
        Assertions
            .assertThat(polled.heartedIds())
            .isEmpty();
    }

    @Test
    public void ChatService_setHeart_SenderCannotReactToOwnMessage() {
        // arrange
        ChatMessageDTO message = chatService.send(carla.getOperatorId(), userId(ana), ChatSender.ADMIN, "Note", null);

        // act + assert
        Assertions
            .assertThatThrownBy(() -> chatService.setHeart(carla.getOperatorId(), message.messageId(), userId(ana),
                    ChatSender.ADMIN, true))
            .isInstanceOf(ResponseStatusException.class)
            .hasMessageContaining("Only the recipient");
    }

    @Test
    public void ChatService_conversations_NewAdminSeesHistoryAfterReassignment() {
        // arrange
        chatService.send(carla.getOperatorId(), userId(ana), ChatSender.ADMIN, "Welcome to the team.", null);
        carla.setAdmin(bruno);
        entityManager.flush();

        // act
        List<ChatConversationDTO> brunoChats = chatService.conversations(userId(bruno), ChatSender.ADMIN);
        List<ChatConversationDTO> anaChats = chatService.conversations(userId(ana), ChatSender.ADMIN);
        ChatThreadDTO history = chatService.thread(carla.getOperatorId(), userId(bruno), ChatSender.ADMIN, null, null, null);
        chatService.send(carla.getOperatorId(), userId(carla), ChatSender.OPERATOR, "Nice to meet you.", null);

        // assert
        // La conversación sigue al operario: Bruno la ve completa y Ana ya no la tiene en su lista.
        Assertions
            .assertThat(brunoChats)
            .singleElement()
            .satisfies(chat -> {
                Assertions
                    .assertThat(chat.name())
                    .isEqualTo("Carla Diaz");
                Assertions
                    .assertThat(chat.lastBody())
                    .isEqualTo("Welcome to the team.");
                Assertions
                    .assertThat(chat.lastMine())
                    .isFalse();
            });
        Assertions
            .assertThat(anaChats)
            .isEmpty();
        // El mensaje de Ana conserva su nombre, pero no aparece como propio para Bruno.
        Assertions
            .assertThat(history.adminName())
            .isEqualTo("Bruno Admin");
        Assertions
            .assertThat(history.messages())
            .singleElement()
            .satisfies(message -> {
                Assertions
                    .assertThat(message.senderName())
                    .isEqualTo("Ana Admin");
                Assertions
                    .assertThat(message.mine())
                    .isFalse();
            });
        // La respuesta del operario avisa al administrador actual, no al anterior.
        Assertions
            .assertThat(notificationService
                .feed(userId(bruno), NotificationAudience.ADMIN)
                .unread())
            .isEqualTo(1);
        Assertions
            .assertThat(notificationService
                .feed(userId(ana), NotificationAudience.ADMIN)
                .unread())
            .isZero();
    }

    @Test
    public void ChatService_conversations_SortsByActivityAndCountsUnread() {
        // arrange
        Operator diego = saveOperator("Diego", "Ruiz", "diego.chat@test.com", ana);
        saveOperator("Eva", "Lopez", "eva.chat@test.com", ana);
        chatService.send(carla.getOperatorId(), userId(carla), ChatSender.OPERATOR, "First", null);
        chatService.send(diego.getOperatorId(), userId(diego), ChatSender.OPERATOR, "Second", null);
        chatService.send(diego.getOperatorId(), userId(diego), ChatSender.OPERATOR, "Third", null);

        // act
        List<ChatConversationDTO> adminChats = chatService.conversations(userId(ana), ChatSender.ADMIN);
        List<ChatConversationDTO> operatorChats = chatService.conversations(userId(carla), ChatSender.OPERATOR);

        // assert
        // Primero la actividad más reciente; al final el operario sin mensajes.
        Assertions
            .assertThat(adminChats)
            .extracting(ChatConversationDTO::name, ChatConversationDTO::lastBody, ChatConversationDTO::unread)
            .containsExactly(
                Assertions.tuple("Diego Ruiz", "Third", 2L),
                Assertions.tuple("Carla Diaz", "First", 1L),
                Assertions.tuple("Eva Lopez", null, 0L)
            );
        // El operario ve solo su conversación, con el nombre de su administrador. Sus mensajes no cuentan como pendientes.
        Assertions
            .assertThat(operatorChats)
            .singleElement()
            .satisfies(chat -> {
                Assertions
                    .assertThat(chat.name())
                    .isEqualTo("Ana Admin");
                Assertions
                    .assertThat(chat.lastMine())
                    .isTrue();
                Assertions
                    .assertThat(chat.unread())
                    .isZero();
            });
    }

    @Test
    public void ChatService_thread_PagesOlderMessages() {
        // arrange
        for (int index = 1; index <= 55; index++) {
            chatService.send(carla.getOperatorId(), userId(ana), ChatSender.ADMIN, "Message " + index, null);
        }

        // act
        ChatThreadDTO latest = chatService.thread(carla.getOperatorId(), userId(ana), ChatSender.ADMIN, null, null, null);
        ChatThreadDTO older = chatService.thread(carla.getOperatorId(), userId(ana), ChatSender.ADMIN, null,
                latest
                    .messages()
                    .get(0)
                    .messageId(), null);

        // assert
        // Se abre con los 50 últimos en orden de llegada; los 5 restantes quedan en la página anterior.
        Assertions
            .assertThat(latest.messages())
            .hasSize(50);
        Assertions
            .assertThat(latest
                .messages()
                .get(0)
                .body())
            .isEqualTo("Message 6");
        Assertions
            .assertThat(latest.hasOlder())
            .isTrue();
        Assertions
            .assertThat(older.messages())
            .extracting(ChatMessageDTO::body)
            .containsExactly("Message 1", "Message 2", "Message 3", "Message 4", "Message 5");
        Assertions
            .assertThat(older.hasOlder())
            .isFalse();
    }

    @Test
    public void ChatService_send_StoresPhotoWithItsSize() throws IOException {
        // arrange
        byte[] png = png(40, 30);

        // act
        ChatMessageDTO message = chatService.send(carla.getOperatorId(), userId(carla), ChatSender.OPERATOR, null,
                new MockMultipartFile("photo", "lobby.png", "image/png", png));
        ChatService.PhotoFile photo = chatService.photo(carla.getOperatorId(), message.messageId());

        // assert
        // Las medidas salen de la cabecera real de la imagen; Angular las usa para reservar el espacio.
        Assertions
            .assertThat(message.photo())
            .isTrue();
        Assertions
            .assertThat(message.photoWidth())
            .isEqualTo(40);
        Assertions
            .assertThat(message.photoHeight())
            .isEqualTo(30);
        Assertions
            .assertThat(message.body())
            .isNull();
        Assertions
            .assertThat(photo.contentType())
            .isEqualTo("image/png");
        Assertions
            .assertThat(photo.data())
            .isEqualTo(png);
        Assertions
            .assertThat(notificationService
                .feed(userId(ana), NotificationAudience.ADMIN)
                .notifications())
            .singleElement()
            .satisfies(notice -> {
                Assertions
                    .assertThat(notice.type())
                    .isEqualTo(NotificationType.CHAT_PHOTO);
                Assertions
                    .assertThat(notice.personName())
                    .isEqualTo("Carla Diaz");
            });
    }

    @Test
    public void ChatService_send_RejectsEmptyLongAndFakePhotoMessages() {
        // arrange
        // Un texto con nombre y tipo de imagen: el servidor revisa el contenido, no lo que declara el navegador.
        MockMultipartFile fakePhoto = new MockMultipartFile("photo", "room.png", "image/png",
                "not an image".getBytes(StandardCharsets.UTF_8));

        // act + assert
        Assertions
            .assertThatThrownBy(() -> chatService.send(carla.getOperatorId(), userId(ana), ChatSender.ADMIN, "   ", null))
            .isInstanceOf(FieldException.class)
            .satisfies(error -> Assertions
                .assertThat(((FieldException) error).getFieldErrors())
                .containsKey("body"));
        Assertions
            .assertThatThrownBy(() -> chatService.send(carla.getOperatorId(), userId(ana), ChatSender.ADMIN,
                    "x".repeat(1001), null))
            .isInstanceOf(FieldException.class)
            .hasMessageContaining("1000 characters");
        Assertions
            .assertThatThrownBy(() -> chatService.send(carla.getOperatorId(), userId(ana), ChatSender.ADMIN, null,
                    fakePhoto))
            .isInstanceOf(FieldException.class)
            .satisfies(error -> Assertions
                .assertThat(((FieldException) error).getFieldErrors())
                .containsKey("photo"));
    }

    private Administrator saveAdmin(String name, String email) {
        Administrator admin = Administrator
            .builder()
                .name(name)
                .email(email)
                .password("password123")
                .user(roleService.createUser(email, "password123", "ADMIN"))
                .build();
        entityManager.persist(admin);
        return admin;
    }

    private Operator saveOperator(String name, String lastName, String email, Administrator admin) {
        Operator operator = Operator
            .builder()
                .name(name)
                .lastName(lastName)
                .email(email)
                .password("password123")
                .user(roleService.createUser(email, "password123", "OPERATOR"))
                .admin(admin)
                .build();
        entityManager.persist(operator);
        return operator;
    }

    private static Integer userId(Administrator admin) {
        return admin
            .getUser()
            .getId();
    }

    private static Integer userId(Operator operator) {
        return operator
            .getUser()
            .getId();
    }

    private static byte[] png(int width, int height) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", output);
        return output.toByteArray();
    }
}
