package br.com.davi.motortransferencias;

import br.com.davi.motortransferencias.config.OutboxPublisherProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
class MotorTransferenciasFinanceirasApplicationTests {

	@Autowired
	private OutboxPublisherProperties outboxPublisherProperties;

	@Test
	void shouldLoadOutboxPublisherProperties() {

		assertEquals(
				"transfer.requested",
				outboxPublisherProperties.topic()
		);

		assertEquals(10, outboxPublisherProperties.batchSize());

		assertEquals(10L, outboxPublisherProperties.sendTimeoutSeconds());

		assertEquals(
				150,
				outboxPublisherProperties.lockDurationSeconds()
		);

		assertEquals(5, outboxPublisherProperties.maxAttempts());
	}

	@Test
	void contextLoads() {
	}

}
