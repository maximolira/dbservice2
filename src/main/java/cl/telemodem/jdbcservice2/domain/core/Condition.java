package cl.telemodem.jdbcservice2.domain.core;

import lombok.Getter;

public class Condition {
    public enum Operator { EQ, NEQ, LT, LTE, GT, GTE, LIKE, ILIKE,IN, AND,OR }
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
