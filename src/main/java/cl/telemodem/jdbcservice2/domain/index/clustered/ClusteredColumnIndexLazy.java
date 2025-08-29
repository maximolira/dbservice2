package cl.telemodem.jdbcservice2.domain.index.clustered;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import cl.telemodem.jdbcservice2.domain.index.Index;
import lombok.Getter;
import lombok.Setter;

public class ClusteredColumnIndexLazy<K extends Comparable<K>, V> implements Index<K, List<V>> {

    @Getter @Setter
    private String name;

    private final List<K> keys = new ArrayList<>();
    private final List<List<V>> values = new ArrayList<>();
    private boolean sorted = false;

    @Override
    public List<V> search(K key) {
        ensureSorted();
        int idx = Collections.binarySearch(keys, key);
        if (idx >= 0) {
            return values.get(idx);
        }
        return null;
    }

    @Override
    public List<List<V>> searchRange(K fromKey, K toKey) {
        ensureSorted();
        List<List<V>> result = new ArrayList<>();
        for (int i = 0; i < keys.size(); i++) {
            K k = keys.get(i);
            if (k.compareTo(fromKey) >= 0 && k.compareTo(toKey) <= 0) {
                result.add(values.get(i));
            }
        }
        return result;
    }

    @Override
    public K getMinKey() {
        ensureSorted();
        return keys.isEmpty() ? null : keys.get(0);
    }

    @Override
    public K getMaxKey() {
        ensureSorted();
        return keys.isEmpty() ? null : keys.get(keys.size() - 1);
    }

    @Override
    public void insert(K key, List<V> value) {
        keys.add(key);
        values.add(value);
        sorted = false;
    }

    private void ensureSorted() {
        if (!sorted) {
            List<Map.Entry<K, List<V>>> combined = new ArrayList<>();
            for (int i = 0; i < keys.size(); i++) {
                combined.add(Map.entry(keys.get(i), values.get(i)));
            }
            combined.sort(Map.Entry.comparingByKey());

            keys.clear();
            values.clear();
            for (Map.Entry<K, List<V>> entry : combined) {
                keys.add(entry.getKey());
                values.add(entry.getValue());
            }
            sorted = true;
        }
    }

}
