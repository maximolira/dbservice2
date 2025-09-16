package cl.telemodem.jdbcservice2.domain.index;

import java.util.List;

import org.apache.calcite.sql.type.SqlTypeName;

public interface Index<K, V> {
    public V search(K key);
    public List<V> searchRange(K fromKey, K toKey);
    public K getMinKey();
    public K getMaxKey();
    public void insert(K key, V value);
    public String getName();
    public void setName(String name);
    public void setDatatype(SqlTypeName type);
    public SqlTypeName getDatatype();
}