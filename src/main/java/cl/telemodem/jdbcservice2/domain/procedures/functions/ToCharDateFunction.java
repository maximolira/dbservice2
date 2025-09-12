package cl.telemodem.jdbcservice2.domain.procedures.functions;

import java.sql.Date;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

public class ToCharDateFunction {

    public Object run(Date date, String pattern) {
    	if (date == null) {
            return null;
        }
        LocalDate ld = date.toLocalDate();
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern(pattern);
        return ld.format(fmt);
    }
}
