package cl.telemodem.jdbcservice2.domain.index;

public interface Index<K, V> {
    V search(K key);
    public void insert(K key, V value);
    public void setName(String name);
}