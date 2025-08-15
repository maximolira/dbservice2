package cl.telemodem.jdbcservice2.domain.core;

@FunctionalInterface
interface BiPredicate<T, U> {
    boolean test(T t, U u);
}