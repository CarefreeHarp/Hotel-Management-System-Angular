package com.example.demo.service.Mock;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.demo.entities.Client;
import com.example.demo.entities.User;
import com.example.demo.repository.ClientRepository;
import com.example.demo.repository.UserRepository;
import com.example.demo.service.ClientMailService;
import com.example.demo.service.DecorationCalendar;
import com.example.demo.service.DocumentLanguageService;
import com.example.demo.service.SubscriptionPaymentNoticeService;
import com.example.demo.service.TimeService;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.json.JsonMapper;

/**
 * Genera el aviso de renovación rechazada con un PDF real y revisa el ornamento de la cabecera:
 * el titular de la suscripción y la fecha hotelera deciden el motivo. Sin Spring ni SQL.
 */
@ExtendWith(MockitoExtension.class)
public class SubscriptionPaymentNoticeServiceTestMock {

    @Mock
    private ClientMailService mail;

    @Mock
    private UserRepository users;

    @Mock
    private ClientRepository clients;

    @Spy
    private TimeService time = new TimeService(event -> { });

    private SubscriptionPaymentNoticeService notices;

    private static final String EMAIL = "holder@example.com";

    @BeforeEach
    public void setUp() {
        DocumentLanguageService languages = new DocumentLanguageService(users, JsonMapper.builder().build());
        notices = new SubscriptionPaymentNoticeService(mail, languages, new DecorationCalendar(time, users, clients));
    }

    private Client holder(Integer month, Integer day) {
        User account = User
            .builder()
                .email(EMAIL)
                .password("hash")
                .preferredLanguage("es")
                .birthdayMonth(month)
                .birthdayDay(day)
                .build();
        when(users.findByEmailIgnoreCase(EMAIL)).thenReturn(Optional.of(account));
        return Client
            .builder()
                .clientId(5)
                .email(EMAIL)
                .user(account)
                .build();
    }

    private byte[] enqueuedPdf(Client client, int year, int month, int day) {
        doReturn(LocalDate.of(year, month, day).atTime(0, 0)).when(time).getCurrentDateTime();
        notices.enqueueRejectedPayment(client, LocalDate.of(year, month, day), new BigDecimal("39900"));
        ArgumentCaptor<byte[]> attachment = ArgumentCaptor.forClass(byte[].class);
        verify(mail).enqueue(eq(EMAIL), anyString(), anyString(), attachment.capture(), anyString(), isNull());
        return attachment.getValue();
    }

    // Imágenes de la primera página. En este aviso la única imagen posible es el ornamento.
    private List<BufferedImage> firstPageImages(byte[] pdf) throws IOException {
        List<BufferedImage> images = new ArrayList<>();
        try (PDDocument document = Loader.loadPDF(pdf)) {
            PDResources resources = document.getPage(0).getResources();
            for (COSName name : resources.getXObjectNames()) {
                if (resources.getXObject(name) instanceof PDImageXObject image) {
                    images.add(image.getImage());
                }
            }
        }
        return images;
    }

    // Compara la silueta (canal alfa): cada motivo tiene una forma distinta sobre fondo transparente.
    private void assertSameOrnament(BufferedImage actual, String file) throws IOException {
        BufferedImage expected;
        try (InputStream input = new ClassPathResource("pdf/ornaments/" + file + ".png").getInputStream()) {
            expected = ImageIO.read(input);
        }
        Assertions.assertThat(actual.getWidth()).isEqualTo(expected.getWidth());
        Assertions.assertThat(actual.getHeight()).isEqualTo(expected.getHeight());
        for (int y = 0; y < expected.getHeight(); y += 3) {
            for (int x = 0; x < expected.getWidth(); x += 3) {
                Assertions.assertThat(actual.getRGB(x, y) >>> 24).isEqualTo(expected.getRGB(x, y) >>> 24);
            }
        }
    }

    @Test
    public void holderBornOnChristmasGetsTheBowInsteadOfThePine() throws IOException {
        List<BufferedImage> images = firstPageImages(enqueuedPdf(holder(12, 25), 2026, 12, 25));

        Assertions.assertThat(images).hasSize(1);
        assertSameOrnament(images.get(0), "birthday");
    }

    @Test
    public void holderWithoutBirthdayGetsTheHoliday() throws IOException {
        List<BufferedImage> images = firstPageImages(enqueuedPdf(holder(null, null), 2026, 12, 31));

        Assertions.assertThat(images).hasSize(1);
        assertSameOrnament(images.get(0), "new-year");
    }

    @Test
    public void ordinaryDayLeavesTheHeaderWithoutOrnament() throws IOException {
        Assertions.assertThat(firstPageImages(enqueuedPdf(holder(null, null), 2026, 11, 22))).isEmpty();
    }
}
