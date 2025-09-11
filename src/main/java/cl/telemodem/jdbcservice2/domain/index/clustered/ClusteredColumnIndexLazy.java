package cl.telemodem.jdbcservice2.domain.index.clustered;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import org.apache.calcite.sql.type.SqlTypeName;

import cl.telemodem.jdbcservice2.domain.index.Index;
import lombok.Getter;
import lombok.Setter;

public class ClusteredColumnIndexLazy<K extends Comparable<K>, V> implements Index<K, List<V>> {

	@Setter
	@Getter
    private SqlTypeName datatype;
	
    @Getter @Setter
    private String name;

    private static class Entry<K, V> {
        final K key;
        final List<V> value;
        Entry(K key, List<V> value) {
            this.key = key;
            this.value = value;
        }
    }

    private final List<Entry<K, V>> entries = new ArrayList<>();
    private boolean sorted = false;

    @Override
    public List<V> search(K key) {
        ensureSorted();
        int idx = Collections.binarySearch(
            entries,
            new Entry<>(key, null),
            Comparator.comparing(e -> e.key)
        );
        if (idx >= 0) {
            return entries.get(idx).value;
        }
        return null;
    }

    @Override
    public List<List<V>> searchRange(K fromKey, K toKey) {
        ensureSorted();
        List<List<V>> result = new ArrayList<>();
        for (Entry<K, V> e : entries) {
            if (e.key.compareTo(fromKey) >= 0 && e.key.compareTo(toKey) <= 0) {
                result.add(e.value);
            }
        }
        return result;
    }

    @Override
    public K getMinKey() {
        ensureSorted();
        return entries.isEmpty() ? null : entries.get(0).key;
    }

    @Override
    public K getMaxKey() {
        ensureSorted();
        return entries.isEmpty() ? null : entries.get(entries.size() - 1).key;
    }

    @Override
    public void insert(K key, List<V> value) {
        entries.add(new Entry<>(key, value));
        sorted = false;
    }

    private void ensureSorted() {
        if (!sorted) {
            entries.sort(Comparator.comparing(e -> e.key));
            sorted = true;
        }
    }
}
