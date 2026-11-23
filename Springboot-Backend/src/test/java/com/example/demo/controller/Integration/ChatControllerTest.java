package com.example.demo.controller.Integration;

import com.example.demo.entities.Administrator;
import com.example.demo.entities.Client;
import com.example.demo.entities.Operator;
import com.example.demo.security.JWTGenerator;
import com.example.demo.service.RoleService;
import jakarta.persistence.EntityManager;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Llama al chat por HTTP real con tokens JWT para comprobar la regla /chats/** de SecurityConfig,
 * la comprobación de participantes y el envío multipart de una foto. Usa una base H2 propia porque
 * los datos deben confirmarse para que el servidor los lea en otro hilo; DirtiesContext la descarta.
 */
@SpringBootTest(webEnvironment = SpringBootTest
    .WebEnvironment
    .RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:chatdb;DB_CLOSE_DELAY=-1",
        "app.mail.enabled=false"
})
@ActiveProfiles("test")
@DirtiesContext
// Una instancia para toda la clase: el personal se guarda una sola vez.
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public class ChatControllerTest {

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private RoleService roleService;

    @Autowired
    private JWTGenerator tokens;

    private final HttpClient http = HttpClient.newHttpClient();

    private Integer carlaId;
    private String anaToken;
    private String brunoToken;
    private String carlaToken;
    private String diegoToken;
    private String clientToken;

    @BeforeAll
    public void saveStaff() {
        // Ana tiene a cargo a Carla; Bruno, a Diego. Además, una cuenta de cliente.
        transactions.executeWithoutResult(status -> {
            Administrator ana = saveAdmin("Ana Admin", "ana.http@test.com");
            Administrator bruno = saveAdmin("Bruno Admin", "bruno.http@test.com");
            Operator carla = saveOperator("Carla", "carla.http@test.com", ana);
            Operator diego = saveOperator("Diego", "diego.http@test.com", bruno);
            Client client = Client
                .builder()
                    .name("Camila")
                    .lastName("Rojas")
                    .nationalId("1000000301")
                    .phone("3000000000")
                    .email("camila.http@test.com")
                    .password("password123")
                    .countryCode("CO")
                    .user(roleService.createUser("camila.http@test.com", "password123", "CLIENT"))
                    .build();
            entityManager.persist(client);
            entityManager.flush();
            carlaId = carla.getOperatorId();
            anaToken = tokens.generateToken(ana
                .getUser()
                .getId());
            brunoToken = tokens.generateToken(bruno
                .getUser()
                .getId());
            carlaToken = tokens.generateToken(carla
                .getUser()
                .getId());
            diegoToken = tokens.generateToken(diego
                .getUser()
                .getId());
            clientToken = tokens.generateToken(client
                .getUser()
                .getId());
        });
    }

    @Test
    public void ChatController_readConversations_RequiresStaffSession() throws Exception {
        // act
        HttpResponse<String> anonymous = get("/chats", null);
        HttpResponse<String> client = get("/chats", clientToken);
        HttpResponse<String> admin = get("/chats", anaToken);

        // assert
        // Sin token responde 401; un cliente autenticado, 403; el administrador ve a su operaria.
        Assertions
            .assertThat(anonymous.statusCode())
            .isEqualTo(401);
        Assertions
            .assertThat(client.statusCode())
            .isEqualTo(403);
        Assertions
            .assertThat(admin.statusCode())
            .isEqualTo(200);
        Assertions
            .assertThat(admin.body())
            .contains("\"name\":\"Carla Operator\"");
    }

    @Test
    public void ChatController_readMessages_OnlyParticipantsOpenTheConversation() throws Exception {
        // act
        String path = "/chats/" + carlaId + "/messages";

        // assert
        // Solo Carla y su administradora actual. Otro administrador u otro operario reciben 403.
        Assertions
            .assertThat(get(path, anaToken).statusCode())
            .isEqualTo(200);
        Assertions
            .assertThat(get(path, carlaToken).statusCode())
            .isEqualTo(200);
        Assertions
            .assertThat(get(path, brunoToken).statusCode())
            .isEqualTo(403);
        Assertions
            .assertThat(get(path, diegoToken).statusCode())
            .isEqualTo(403);
    }

    @Test
    public void ChatController_sendMessage_MultipartPhotoReachesTheAdmin() throws Exception {
        // arrange
        byte[] png = png();

        // act
        // El mismo formulario multipart que envía Angular con FormData: texto y foto.
        HttpResponse<String> sent = postMultipart("/chats/" + carlaId + "/messages", carlaToken, "Lobby is ready.", png);
        String messageId = sent
            .body()
            .replaceAll(".*\"messageId\":(\\d+).*", "$1");
        HttpResponse<byte[]> photo = http.send(request("/chats/" + carlaId + "/messages/" + messageId + "/photo", anaToken)
            .GET()
            .build(), HttpResponse.BodyHandlers.ofByteArray());
        HttpResponse<byte[]> foreignPhoto = http.send(request("/chats/" + carlaId + "/messages/" + messageId + "/photo",
                brunoToken)
            .GET()
            .build(), HttpResponse.BodyHandlers.ofByteArray());

        // assert
        Assertions
            .assertThat(sent.statusCode())
            .isEqualTo(200);
        Assertions
            .assertThat(sent.body())
            .contains("\"body\":\"Lobby is ready.\"", "\"photo\":true", "\"photoWidth\":24", "\"sender\":\"OPERATOR\"");
        Assertions
            .assertThat(photo.statusCode())
            .isEqualTo(200);
        Assertions
            .assertThat(photo
                .headers()
                .firstValue("Content-Type"))
            .hasValue("image/png");
        Assertions
            .assertThat(photo.body())
            .isEqualTo(png);
        Assertions
            .assertThat(foreignPhoto.statusCode())
            .isEqualTo(403);
    }

    private HttpResponse<String> get(String path, String token) throws Exception {
        return http.send(request(path, token)
            .GET()
            .build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder request(String path, String token) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        return token == null ? builder : builder.header("Authorization", "Bearer " + token);
    }

    // java.net.http no arma formularios multipart: se escribe el cuerpo con sus separadores.
    private HttpResponse<String> postMultipart(String path, String token, String body, byte[] photo) throws Exception {
        String boundary = "chat-test-boundary";
        ByteArrayOutputStream content = new ByteArrayOutputStream();
        content.write(("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"body\"\r\n\r\n"
                + body + "\r\n"
                + "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"photo\"; filename=\"lobby.png\"\r\n"
                + "Content-Type: image/png\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        content.write(photo);
        content.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return http.send(request(path, token)
            .header("Content-Type", "multipart/form-data; boundary=" + boundary)
            .POST(HttpRequest.BodyPublishers.ofByteArray(content.toByteArray()))
            .build(), HttpResponse.BodyHandlers.ofString());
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

    private Operator saveOperator(String name, String email, Administrator admin) {
        Operator operator = Operator
            .builder()
                .name(name)
                .lastName("Operator")
                .email(email)
                .password("password123")
                .user(roleService.createUser(email, "password123", "OPERATOR"))
                .admin(admin)
                .build();
        entityManager.persist(operator);
        return operator;
    }

    private static byte[] png() throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(24, 16, BufferedImage.TYPE_INT_RGB), "png", output);
        return output.toByteArray();
    }
}
