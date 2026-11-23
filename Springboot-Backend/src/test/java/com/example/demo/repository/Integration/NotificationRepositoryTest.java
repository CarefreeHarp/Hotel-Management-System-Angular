package com.example.demo.repository.Integration;

import com.example.demo.entities.Notification;
import com.example.demo.entities.User;
import com.example.demo.entities.enums.NotificationAudience;
import com.example.demo.entities.enums.NotificationType;
import com.example.demo.repository.NotificationRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.test.context.ActiveProfiles;

/**
 * Pruebas de integración de las consultas de notificaciones sobre H2 en memoria: el área de cada
 * cuenta, el orden, el contador de pendientes, el marcado masivo y el borrado junto con la cuenta.
 * Igual que ClientRepositoryTest, usa el perfil test y revierte cada prueba al terminar.
 */
@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase
    .Replace
    .NONE)
public class NotificationRepositoryTest {

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private TestEntityManager entityManager;

    private static final LocalDateTime NOON = LocalDateTime.of(2026, 11, 20, 12, 0);
    private User ana;
    private User luis;

    @BeforeEach
    public void setUp() {
        ana = entityManager.persist(User
            .builder()
                .email("ana.notifications@test.com")
                .password("encoded")
                .build());
        luis = entityManager.persist(User
            .builder()
                .email("luis.notifications@test.com")
                .password("encoded")
                .build());
        // Ana tiene tres avisos de cliente (uno leído) y uno de recepción. Luis tiene uno de cliente.
        notificationRepository.save(notice(ana, NotificationAudience.CLIENT, NotificationType.RESERVATION_PENDING, NOON, null));
        notificationRepository.save(notice(ana, NotificationAudience.CLIENT, NotificationType.RESERVATION_CONFIRMED, NOON.plusHours(1), null));
        notificationRepository.save(notice(ana, NotificationAudience.CLIENT, NotificationType.PAYMENT_RECEIVED, NOON.minusHours(1), NOON));
        notificationRepository.save(notice(ana, NotificationAudience.OPERATOR, NotificationType.ARRIVAL_CANCELLED, NOON, null));
        notificationRepository.save(notice(luis, NotificationAudience.CLIENT, NotificationType.REFUND_ISSUED, NOON, null));
        flushAndClear();
    }

    @Test
    public void NotificationRepository_findTop30_ReturnsOnlyAccountAreaNewestFirst() {
        // act
        List<Notification> feed = notificationRepository.findTop30ByUser_IdAndAudienceOrderByCreatedAtDescNotificationIdDesc(
            ana.getId(),
            NotificationAudience.CLIENT
        );

        // assert
        // No incluye el aviso de recepción de Ana ni el de Luis.
        Assertions
            .assertThat(feed)
            .extracting(Notification::getType)
            .containsExactly(
                NotificationType.RESERVATION_CONFIRMED,
                NotificationType.RESERVATION_PENDING,
                NotificationType.PAYMENT_RECEIVED
            );
    }

    @Test
    public void NotificationRepository_countUnread_IgnoresReadAndOtherAreas() {
        // act
        long unread = notificationRepository.countByUser_IdAndAudienceAndReadAtIsNull(ana.getId(), NotificationAudience.CLIENT);

        // assert
        Assertions
            .assertThat(unread)
            .isEqualTo(2);
    }

    @Test
    public void NotificationRepository_markAllRead_OnlyChangesThatArea() {
        // act
        int marked = notificationRepository.markAllRead(ana.getId(), NotificationAudience.CLIENT, NOON.plusDays(1));
        flushAndClear();

        // assert
        Assertions
            .assertThat(marked)
            .isEqualTo(2);
        Assertions
            .assertThat(notificationRepository.countByUser_IdAndAudienceAndReadAtIsNull(ana.getId(), NotificationAudience.CLIENT))
            .isZero();
        // El área de recepción de Ana y los avisos de Luis siguen pendientes.
        Assertions
            .assertThat(notificationRepository.countByUser_IdAndAudienceAndReadAtIsNull(ana.getId(), NotificationAudience.OPERATOR))
            .isEqualTo(1);
        Assertions
            .assertThat(notificationRepository.countByUser_IdAndAudienceAndReadAtIsNull(luis.getId(), NotificationAudience.CLIENT))
            .isEqualTo(1);
    }

    @Test
    public void NotificationRepository_findByIdAndUser_HidesOtherAccountNotifications() {
        // arrange
        Integer luisNotice = notificationRepository
            .findTop30ByUser_IdAndAudienceOrderByCreatedAtDescNotificationIdDesc(luis.getId(), NotificationAudience.CLIENT)
            .get(0)
            .getNotificationId();

        // act + assert
        Assertions
            .assertThat(notificationRepository.findByNotificationIdAndUser_Id(luisNotice, ana.getId()))
            .isEmpty();
        Assertions
            .assertThat(notificationRepository.findByNotificationIdAndUser_Id(luisNotice, luis.getId()))
            .isPresent();
    }

    @Test
    public void NotificationRepository_deleteUser_RemovesItsNotifications() {
        // act
        // La clave foránea se crea con ON DELETE CASCADE: la BD borra los avisos de la cuenta eliminada.
        entityManager.remove(entityManager.find(User.class, luis.getId()));
        flushAndClear();

        // assert
        Assertions
            .assertThat(notificationRepository.countByUser_IdAndAudienceAndReadAtIsNull(luis.getId(), NotificationAudience.CLIENT))
            .isZero();
        Assertions
            .assertThat(notificationRepository.count())
            .isEqualTo(4);
    }

    private Notification notice(User user, NotificationAudience audience, NotificationType type,
            LocalDateTime createdAt, LocalDateTime readAt) {
        return Notification
            .builder()
                .user(user)
                .audience(audience)
                .type(type)
                .reservationCode("TEST-001")
                .createdAt(createdAt)
                .readAt(readAt)
                .build();
    }

    // Envía los cambios a la BD y vacía la caché de JPA para que las consultas lean datos reales.
    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
