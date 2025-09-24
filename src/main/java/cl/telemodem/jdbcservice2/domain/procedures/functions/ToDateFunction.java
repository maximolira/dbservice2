package cl.telemodem.jdbcservice2.domain.procedures.functions;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

public class ToDateFunction {

	public Object run(String input, String pattern) {
		DateTimeFormatter fmt = DateTimeFormatter.ofPattern(pattern);
	    LocalDate ld = LocalDate.parse(input, fmt);
	    return Long.valueOf(ld.toEpochDay()).intValue(); // Calcite espera días desde 1970-01-01
    }
}
