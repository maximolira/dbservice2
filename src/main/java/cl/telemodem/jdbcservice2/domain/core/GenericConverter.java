package cl.telemodem.jdbcservice2.domain.core;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.function.Function;

public class GenericConverter implements Function<String,Object> {

    private final Class<?> target;

    public GenericConverter(Class<?> target) {
        this.target = target;
    }

    @Override
    public Object apply(String s) {
        if (target == String.class) return s.replaceAll("^'|'$", "");
        if (target == Integer.class) return Integer.valueOf(s);
        if (target == Double.class) 
        	return Double.valueOf(s);
        if (target == Boolean.class) return Boolean.valueOf(s);
        if (target == Long.class) return Long.valueOf(s);
        if (target == java.sql.Date.class) {
        	java.sql.Date sqlDate = java.sql.Date.valueOf(s);
        	LocalDate localDate = sqlDate.toLocalDate();
        	return Long.valueOf(localDate.toEpochDay()).intValue();        	
        }
        if (target == java.sql.Timestamp.class) {
        	DateTimeFormatter formatter = null;
        	if(s.contains(".")) {
        		formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.S");
        	} else {
        		formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");	
        	}
        	LocalDateTime ldt = LocalDateTime.parse(s,formatter);
        	Instant instant = ldt.toInstant(ZoneOffset.UTC); // convierte a UTC
        	long millis = instant.toEpochMilli();
            return Long.valueOf(millis);
        }
        return s; // fallback
    }
}
