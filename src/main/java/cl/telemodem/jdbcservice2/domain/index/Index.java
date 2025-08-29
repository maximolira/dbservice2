package cl.telemodem.jdbcservice2.domain.index;

import java.util.List;

public interface Index<K, V> {
    public V search(K key);
    public List<V> searchRange(K fromKey, K toKey);
    public K getMinKey();
    public K getMaxKey();
    public void insert(K key, V value);
    public void setName(String name);
}