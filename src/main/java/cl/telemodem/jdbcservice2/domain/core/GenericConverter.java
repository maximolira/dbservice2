package cl.telemodem.jdbcservice2.domain.core;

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
        if (target == Double.class) return Double.valueOf(s);
        if (target == Boolean.class) return Boolean.valueOf(s);
        if (target == Long.class) return Long.valueOf(s);
        if (target == java.sql.Date.class) return java.sql.Date.valueOf(s);
        if (target == java.sql.Timestamp.class) return java.sql.Timestamp.valueOf(s);
        return s; // fallback
    }
}
