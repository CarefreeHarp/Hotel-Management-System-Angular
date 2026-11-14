package com.example.demo;

import java.sql.SQLException;
import javax.sql.DataSource;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

/**
 * Comprueba el arranque completo con el perfil test. Usa la H2 en memoria configurada
 * en application.properties y excluye los datos de demostración del perfil default.
 * El contexto de Spring cierra los recursos de la conexión al terminar las pruebas.
 */
@SpringBootTest
@ActiveProfiles("test")
class DemoApplicationTests {

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private DataSource dataSource;

    @Test
    void DemoApplication_start_UsesTestDatabaseWithoutDemoData() throws SQLException {
        // arrange
        // Se consulta la conexión real del contexto, además de las propiedades configuradas.
        try (var connection = dataSource.getConnection()) {
            // act
            String databaseUrl = connection
                .getMetaData()
                .getURL();
            String[] activeProfiles = applicationContext
                .getEnvironment()
                .getActiveProfiles();

            // assert
            // El arranque no debe abrir el archivo real ni registrar el inicializador de demostración.
            Assertions
                .assertThat(activeProfiles)
                .containsExactly("test");
            Assertions
                .assertThat(databaseUrl)
                .startsWith("jdbc:h2:mem:testdb");
            Assertions
                .assertThat(applicationContext.getBeansOfType(DataLoader.class))
                .isEmpty();
        }
    }
}
