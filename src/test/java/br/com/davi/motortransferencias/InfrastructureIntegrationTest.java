
package br.com.davi.motortransferencias;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;
import java.sql.Connection;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class InfrastructureIntegrationTest {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private Flyway flyway;

    @Test
    void shouldConnectToTestDatabase() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            assertTrue(connection.isValid(5));

            String databaseUrl = connection.getMetaData().getURL();

            assertTrue(
                    databaseUrl.contains("motor_transferencias_test"),
                    "A conexão deve utilizar o banco exclusivo de testes"
            );
        }
    }

    @Test
    void shouldApplyFlywayMigrationsSuccessfully() {
        var migrationInfo = flyway.info().applied();

        assertTrue(
                migrationInfo.length >= 5,
                "As migrations devem ter sido aplicadas no banco de testes"
        );

        assertTrue(
                flyway.validateWithResult().validationSuccessful,
                "As migrations devem estar válidas"
        );
    }
}
