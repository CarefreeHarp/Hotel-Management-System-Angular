package com.example.demo.service.Mock;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.dto.response.PublicReviewsDTO;
import com.example.demo.dto.response.RatingDTO;
import com.example.demo.entities.Client;
import com.example.demo.entities.Rating;
import com.example.demo.entities.Reservation;
import com.example.demo.entities.enums.ReservationStatus;
import com.example.demo.repository.RatingRepository;
import com.example.demo.repository.ReservationRepository;
import com.example.demo.service.RatingService;
import com.example.demo.service.TimeService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Prueba las reglas de calificación con el servicio real y repositorios simulados: solo el dueño,
 * solo después del check-out y una vez por estancia. No carga Spring ni ejecuta SQL.
 */
@ExtendWith(MockitoExtension.class)
public class RatingServiceTestMock {

    @Mock
    private RatingRepository ratings;

    @Mock
    private ReservationRepository reservations;

    @Spy
    private TimeService time = new TimeService(event -> { });

    @InjectMocks
    private RatingService ratingService;

    private static final Integer ANA_ID = 10;
    private static final Integer RESERVATION_ID = 1;
    private Reservation stay;

    @BeforeEach
    public void setUp() {
        stay = Reservation
            .builder()
                .reservationId(RESERVATION_ID)
                .reservationCode("TEST-001")
                .client(Client
                    .builder()
                        .clientId(ANA_ID)
                        .build())
                .status(ReservationStatus.CHECKED_OUT)
                .build();
    }

    @Test
    public void RatingService_rate_CheckedOutStaySavesTrimmedComment() {
        // arrange
        when(reservations.lockForEditing(RESERVATION_ID)).thenReturn(Optional.of(stay));
        when(ratings.existsByReservation_ReservationId(RESERVATION_ID)).thenReturn(false);
        // thenAnswer devuelve la misma calificación que recibió save, como haría JPA.
        when(ratings.save(any(Rating.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // act
        RatingDTO rating = ratingService.rate(RESERVATION_ID, ANA_ID, Rating
            .builder()
                .score(5)
                .comment("  Excellent breakfast.  ")
                .build());

        // assert
        Assertions
            .assertThat(rating.score())
            .isEqualTo(5);
        Assertions
            .assertThat(rating.comment())
            .isEqualTo("Excellent breakfast.");
        Assertions
            .assertThat(rating.createdAt())
            .isNotNull();
    }

    @Test
    public void RatingService_rate_StayNotCheckedOutIsRejected() {
        // arrange
        stay.setStatus(ReservationStatus.CONFIRMED);
        when(reservations.lockForEditing(RESERVATION_ID)).thenReturn(Optional.of(stay));

        // act + assert
        Assertions
            .assertThatThrownBy(() -> ratingService.rate(RESERVATION_ID, ANA_ID, Rating
                .builder()
                    .score(4)
                    .build()))
            .isInstanceOf(ResponseStatusException.class)
            .extracting(error -> ((ResponseStatusException) error).getStatusCode())
            .isEqualTo(HttpStatus.CONFLICT);
        verify(ratings, never()).save(any(Rating.class));
    }

    @Test
    public void RatingService_rate_AlreadyRatedStayIsRejected() {
        // arrange
        when(reservations.lockForEditing(RESERVATION_ID)).thenReturn(Optional.of(stay));
        when(ratings.existsByReservation_ReservationId(RESERVATION_ID)).thenReturn(true);

        // act + assert
        Assertions
            .assertThatThrownBy(() -> ratingService.rate(RESERVATION_ID, ANA_ID, Rating
                .builder()
                    .score(3)
                    .build()))
            .isInstanceOf(ResponseStatusException.class)
            .extracting(error -> ((ResponseStatusException) error).getStatusCode())
            .isEqualTo(HttpStatus.CONFLICT);
        verify(ratings, never()).save(any(Rating.class));
    }

    @Test
    public void RatingService_rate_OtherClientStayIsHidden() {
        // arrange
        when(reservations.lockForEditing(RESERVATION_ID)).thenReturn(Optional.of(stay));

        // act + assert
        // Una reserva ajena responde como inexistente para no revelar a quién pertenece.
        Assertions
            .assertThatThrownBy(() -> ratingService.rate(RESERVATION_ID, 99, Rating
                .builder()
                    .score(5)
                    .build()))
            .isInstanceOf(ResponseStatusException.class)
            .extracting(error -> ((ResponseStatusException) error).getStatusCode())
            .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    public void RatingService_publicReviews_AbbreviatesGuestAndRoundsAverage() {
        // arrange
        stay
            .getClient()
            .setName("Ana");
        stay
            .getClient()
            .setLastName("Torres");
        stay.setCheckOutDate(LocalDate.of(2026, 11, 20));
        Rating review = Rating
            .builder()
                .reservation(stay)
                .score(4)
                .comment("Quiet room.")
                .createdAt(LocalDateTime.of(2026, 11, 21, 9, 0))
                .build();
        when(ratings.averageScore()).thenReturn(4.36);
        when(ratings.count()).thenReturn(5L);
        when(ratings.findRecentWithComment(any(Pageable.class))).thenReturn(List.of(review));

        // act
        PublicReviewsDTO summary = ratingService.publicReviews();

        // assert
        Assertions
            .assertThat(summary.average())
            .isEqualTo(4.4);
        Assertions
            .assertThat(summary.count())
            .isEqualTo(5L);
        // Solo nombre e inicial del apellido: la landing es pública.
        Assertions
            .assertThat(summary
                .reviews()
                .get(0)
                .guestName())
            .isEqualTo("Ana T.");
        Assertions
            .assertThat(summary
                .reviews()
                .get(0)
                .stayDate())
            .isEqualTo(LocalDate.of(2026, 11, 20));
    }

    @Test
    public void RatingService_publicReviews_NoRatingsHasNoAverage() {
        // arrange
        when(ratings.averageScore()).thenReturn(null);
        when(ratings.count()).thenReturn(0L);
        when(ratings.findRecentWithComment(any(Pageable.class))).thenReturn(List.of());

        // act
        PublicReviewsDTO summary = ratingService.publicReviews();

        // assert
        Assertions
            .assertThat(summary.average())
            .isNull();
        Assertions
            .assertThat(summary.reviews())
            .isEmpty();
    }
}
