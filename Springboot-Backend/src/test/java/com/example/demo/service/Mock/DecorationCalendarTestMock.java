package com.example.demo.service.Mock;

import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;

import com.example.demo.entities.Client;
import com.example.demo.entities.User;
import com.example.demo.entities.enums.DecorationMotif;
import com.example.demo.exception.FieldException;
import com.example.demo.repository.ClientRepository;
import com.example.demo.repository.UserRepository;
import com.example.demo.service.DecorationCalendar;
import com.example.demo.service.TimeService;
import java.time.LocalDate;
import java.util.Optional;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Prueba el calendario de ornamentos con fechas hoteleras fijas: festividades, prioridad del
 * cumpleaños, 29/02 en años no bisiestos y el cambio de año. No carga Spring ni ejecuta SQL.
 */
@ExtendWith(MockitoExtension.class)
public class DecorationCalendarTestMock {

    @Mock
    private UserRepository users;

    @Mock
    private ClientRepository clients;

    @Spy
    private TimeService time = new TimeService(event -> { });

    @InjectMocks
    private DecorationCalendar calendar;

    private static final Integer USER_ID = 7;
    private static final Integer CLIENT_ID = 70;

    // Fija la fecha hotelera que devuelve TimeService, como si el administrador hubiera avanzado el reloj.
    private void hotelDate(int year, int month, int day) {
        doReturn(LocalDate.of(year, month, day).atTime(10, 0)).when(time).getCurrentDateTime();
    }

    private User account(Integer month, Integer day) {
        return User
            .builder()
                .id(USER_ID)
                .email("guest@example.com")
                .password("hash")
                .birthdayMonth(month)
                .birthdayDay(day)
                .build();
    }

    @Test
    public void holidaysFollowTheHotelCalendar() {
        Assertions.assertThat(DecorationCalendar.holiday(LocalDate.of(2026, 10, 31))).contains(DecorationMotif.HALLOWEEN);
        Assertions.assertThat(DecorationCalendar.holiday(LocalDate.of(2026, 12, 24))).contains(DecorationMotif.CHRISTMAS);
        Assertions.assertThat(DecorationCalendar.holiday(LocalDate.of(2026, 12, 25))).contains(DecorationMotif.CHRISTMAS);
        Assertions.assertThat(DecorationCalendar.holiday(LocalDate.of(2026, 12, 31))).contains(DecorationMotif.NEW_YEAR);
        Assertions.assertThat(DecorationCalendar.holiday(LocalDate.of(2027, 1, 1))).contains(DecorationMotif.NEW_YEAR);
        // Los días vecinos son ordinarios.
        Assertions.assertThat(DecorationCalendar.holiday(LocalDate.of(2026, 10, 30))).isEmpty();
        Assertions.assertThat(DecorationCalendar.holiday(LocalDate.of(2026, 12, 23))).isEmpty();
        Assertions.assertThat(DecorationCalendar.holiday(LocalDate.of(2026, 12, 26))).isEmpty();
        Assertions.assertThat(DecorationCalendar.holiday(LocalDate.of(2027, 1, 2))).isEmpty();
    }

    @Test
    public void birthdayOnChristmasWinsForTheAccountButNotForTheAnonymousPage() {
        hotelDate(2026, 12, 25);
        User guest = account(12, 25);
        when(users.findById(USER_ID)).thenReturn(Optional.of(guest));
        when(clients.findById(CLIENT_ID)).thenReturn(Optional.of(Client.builder().clientId(CLIENT_ID).user(guest).build()));

        // La portada y el comprobante de esa persona muestran el lazo.
        Assertions.assertThat(calendar.forUser(USER_ID)).contains(DecorationMotif.BIRTHDAY);
        Assertions.assertThat(calendar.forClient(CLIENT_ID)).contains(DecorationMotif.BIRTHDAY);
        // El visitante anónimo y el informe contable ven la ramita de pino.
        Assertions.assertThat(calendar.publicToday()).contains(DecorationMotif.CHRISTMAS);
    }

    @Test
    public void ordinaryDayWithoutBirthdayHasNoOrnament() {
        hotelDate(2026, 11, 22);
        when(users.findById(USER_ID)).thenReturn(Optional.of(account(null, null)));

        Assertions.assertThat(calendar.forUser(USER_ID)).isEmpty();
        Assertions.assertThat(calendar.publicToday()).isEmpty();
    }

    @Test
    public void leapDayBirthdayMovesToFebruary28thInCommonYears() {
        User leapling = account(2, 29);

        Assertions.assertThat(DecorationCalendar.motif(leapling, LocalDate.of(2027, 2, 28))).contains(DecorationMotif.BIRTHDAY);
        Assertions.assertThat(DecorationCalendar.motif(leapling, LocalDate.of(2027, 3, 1))).isEmpty();
        // En un año bisiesto se celebra el 29 y el 28 vuelve a ser un día ordinario.
        Assertions.assertThat(DecorationCalendar.motif(leapling, LocalDate.of(2028, 2, 28))).isEmpty();
        Assertions.assertThat(DecorationCalendar.motif(leapling, LocalDate.of(2028, 2, 29))).contains(DecorationMotif.BIRTHDAY);
    }

    @Test
    public void yearChangeKeepsNewYearAcrossBothDays() {
        User december = account(12, 31);
        User nobody = account(null, null);

        Assertions.assertThat(DecorationCalendar.motif(december, LocalDate.of(2026, 12, 31))).contains(DecorationMotif.BIRTHDAY);
        Assertions.assertThat(DecorationCalendar.motif(december, LocalDate.of(2027, 1, 1))).contains(DecorationMotif.NEW_YEAR);
        Assertions.assertThat(DecorationCalendar.motif(nobody, LocalDate.of(2026, 12, 31))).contains(DecorationMotif.NEW_YEAR);
        Assertions.assertThat(DecorationCalendar.motif(nobody, LocalDate.of(2027, 1, 1))).contains(DecorationMotif.NEW_YEAR);
    }

    @Test
    public void birthdayFromTheFormsMustBeCompleteAndReal() {
        User account = account(null, null);

        DecorationCalendar.applyBirthday(account, 2, 29);
        Assertions.assertThat(account.getBirthdayMonth()).isEqualTo(2);
        Assertions.assertThat(account.getBirthdayDay()).isEqualTo(29);
        // Sin día ni mes la preferencia se borra.
        DecorationCalendar.applyBirthday(account, null, null);
        Assertions.assertThat(account.getBirthdayMonth()).isNull();

        Assertions.assertThatThrownBy(() -> DecorationCalendar.checkBirthday(4, 31))
            .isInstanceOf(FieldException.class)
            .satisfies(error -> Assertions.assertThat(((FieldException) error).getFieldErrors()).containsKey("birthdayDay"));
        Assertions.assertThatThrownBy(() -> DecorationCalendar.checkBirthday(12, null))
            .isInstanceOf(FieldException.class)
            .satisfies(error -> Assertions.assertThat(((FieldException) error).getFieldErrors()).containsKey("birthdayDay"));
        Assertions.assertThatThrownBy(() -> DecorationCalendar.checkBirthday(null, 25))
            .isInstanceOf(FieldException.class)
            .satisfies(error -> Assertions.assertThat(((FieldException) error).getFieldErrors()).containsKey("birthdayMonth"));
    }

    @Test
    public void documentWithoutHolderFallsBackToTheHoliday() {
        hotelDate(2026, 10, 31);

        Assertions.assertThat(calendar.forClient((Integer) null)).contains(DecorationMotif.HALLOWEEN);
    }
}
