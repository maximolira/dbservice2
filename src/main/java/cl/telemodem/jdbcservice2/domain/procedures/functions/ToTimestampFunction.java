package cl.telemodem.jdbcservice2.domain.procedures.functions;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

public class ToTimestampFunction {

	public Object run(String input, String pattern) {
		DateTimeFormatter fmt = DateTimeFormatter.ofPattern(pattern);
		LocalDateTime ldt = LocalDateTime.parse(input, fmt);
		return ldt.toInstant(ZoneOffset.UTC).toEpochMilli(); // Calcite espera milis UTC
    }
}
