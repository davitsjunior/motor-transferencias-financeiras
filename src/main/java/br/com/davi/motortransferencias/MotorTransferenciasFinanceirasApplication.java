package br.com.davi.motortransferencias;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class MotorTransferenciasFinanceirasApplication {

	public static void main(String[] args) {
		SpringApplication.run(MotorTransferenciasFinanceirasApplication.class, args);
	}

}
