package cl.telemodem.jdbcservice2.domain.core;

import lombok.Getter;

public class Condition {
    public enum Operator {
        EQ("="),
        NEQ("!="),
        LT("<"),
        LTE("<="),
        GT(">"),
        GTE(">="),
        LIKE("LIKE"),
        ILIKE("ILIKE"),
        IN("IN"),
        AND("AND"),
        OR("OR");

        private final String symbol;

        Operator(String symbol) {
            this.symbol = symbol;
        }

        public String getSymbol() {
            return symbol;
        }

        public static Operator valueOfSymbol(String symbol) {
            for (Operator op : values()) {
                if (op.symbol.equalsIgnoreCase(symbol)) {
                    return op;
                }
            }
            throw new IllegalArgumentException("Unknown operator: " + symbol);
        }
    }
    @Getter
    private String column;
    @Getter
    private Operator operator;
    @Getter
    private Object value;

    public Condition(String column, Operator operator, Object value) {
        this.column = column;
        this.operator = operator;
        this.value = value;
    }

    
}
