package com.example.demo.service;

import com.example.demo.entities.Client;
import com.example.demo.entities.User;
import com.example.demo.entities.enums.DecorationMotif;
import com.example.demo.exception.FieldException;
import com.example.demo.repository.ClientRepository;
import com.example.demo.repository.UserRepository;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.Month;
import java.time.MonthDay;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Único calendario de ornamentos. La fecha siempre es la hotelera de TimeService (America/Bogota),
 * nunca la del navegador ni la del equipo, para que la web y los PDF coincidan.
 */
@Service
public class DecorationCalendar {
    private static final MonthDay HALLOWEEN = MonthDay.of(Month.OCTOBER, 31);
    private static final MonthDay CHRISTMAS_EVE = MonthDay.of(Month.DECEMBER, 24);
    private static final MonthDay CHRISTMAS = MonthDay.of(Month.DECEMBER, 25);
    private static final MonthDay NEW_YEARS_EVE = MonthDay.of(Month.DECEMBER, 31);
    private static final MonthDay NEW_YEAR = MonthDay.of(Month.JANUARY, 1);

    private final TimeService time;
    private final UserRepository users;
    private final ClientRepository clients;

    public DecorationCalendar(TimeService time, UserRepository users, ClientRepository clients) {
        this.time = time;
        this.users = users;
        this.clients = clients;
    }

    /** Festividad pública del día: la misma para todos, con o sin sesión. Vacía en un día ordinario. */
    public static Optional<DecorationMotif> holiday(LocalDate date) {
        MonthDay day = MonthDay.from(date);
        if (day.equals(HALLOWEEN)) {
            return Optional.of(DecorationMotif.HALLOWEEN);
        }
        if (day.equals(CHRISTMAS_EVE) || day.equals(CHRISTMAS)) {
            return Optional.of(DecorationMotif.CHRISTMAS);
        }
        if (day.equals(NEW_YEARS_EVE) || day.equals(NEW_YEAR)) {
            return Optional.of(DecorationMotif.NEW_YEAR);
        }
        return Optional.empty();
    }

    /**
     * Indica si la fecha es el cumpleaños guardado. atYear lleva el 29/02 al 28/02 en los años
     * no bisiestos, así que esa persona también tiene su día cada año.
     */
    public static boolean isBirthday(Integer month, Integer day, LocalDate date) {
        if (month == null || day == null) {
            return false;
        }
        try {
            return MonthDay.of(month, day).atYear(date.getYear()).equals(date);
        } catch (DateTimeException exception) {
            // Un dato inválido guardado a mano en la base no debe impedir mostrar la festividad.
            return false;
        }
    }

    /**
     * El cumpleaños es opcional, pero va completo: día y mes juntos o ninguno. MonthDay admite el 29/02
     * y rechaza fechas que no existen, como el 31/04. Los nombres de campo coinciden con los formularios.
     */
    public static void checkBirthday(Integer month, Integer day) {
        if (month == null && day == null) {
            return;
        }
        if (month == null) {
            throw new FieldException(HttpStatus.BAD_REQUEST, "birthdayMonth", "Choose the month of your birthday too.");
        }
        if (day == null) {
            throw new FieldException(HttpStatus.BAD_REQUEST, "birthdayDay", "Choose the day of your birthday too.");
        }
        try {
            MonthDay.of(month, day);
        } catch (DateTimeException exception) {
            throw new FieldException(HttpStatus.BAD_REQUEST, "birthdayDay", "Choose a day that exists in that month.");
        }
    }

    /** Valida y guarda el cumpleaños en la cuenta. Sin día ni mes, la preferencia queda vacía. */
    public static void applyBirthday(User account, Integer month, Integer day) {
        checkBirthday(month, day);
        account.setBirthdayMonth(month);
        account.setBirthdayDay(day);
    }

    /** El cumpleaños personal tiene prioridad sobre la festividad del mismo día. */
    public static Optional<DecorationMotif> motif(User account, LocalDate date) {
        if (account != null && isBirthday(account.getBirthdayMonth(), account.getBirthdayDay(), date)) {
            return Optional.of(DecorationMotif.BIRTHDAY);
        }
        return holiday(date);
    }

    public LocalDate today() {
        return time.getCurrentDate();
    }

    /** Portada anónima e informe contable: solo la festividad pública. */
    public Optional<DecorationMotif> publicToday() {
        return holiday(today());
    }

    /** Portada con sesión: el motivo de la cuenta autenticada. */
    public Optional<DecorationMotif> forUser(Integer userId) {
        return motif(users.findById(userId).orElse(null), today());
    }

    /** Documentos personales: el titular de la reserva o de la suscripción. Sin titular, la festividad. */
    public Optional<DecorationMotif> forClient(Client client) {
        return motif(client == null ? null : client.getUser(), today());
    }

    public Optional<DecorationMotif> forClient(Integer clientId) {
        return forClient(clientId == null ? null : clients.findById(clientId).orElse(null));
    }
}
