package cl.telemodem.jdbcservice2;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableAspectJAutoProxy
public class Jdbcservice2Application {

	public static void main(String[] args) {
		SpringApplication.run(Jdbcservice2Application.class);
	}

}
