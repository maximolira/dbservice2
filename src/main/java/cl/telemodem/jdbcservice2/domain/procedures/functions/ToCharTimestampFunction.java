package cl.telemodem.jdbcservice2.domain.procedures.functions;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class ToCharTimestampFunction {

    public Object run(Timestamp input, String pattern) {
    	if (input == null) {
            return null;
        }
        LocalDateTime ldt = input.toLocalDateTime();
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern(pattern);
        return ldt.format(fmt); // devuelve String
    }
}
