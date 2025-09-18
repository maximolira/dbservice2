package cl.telemodem.jdbcservice2.domain.core;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

public class ConcurrentLRUCache<K, V> {
    private final int maxEntries;
    private final Map<K, V> map;
    private final LinkedHashSet<K> order;
    private final ReentrantLock lock = new ReentrantLock();

    public ConcurrentLRUCache(int maxEntries) {
        this.maxEntries = maxEntries;
        this.map = new ConcurrentHashMap<>();
        this.order = new LinkedHashSet<>();
    }

    public V get(K key) {
        lock.lock();
        try {
            V value = map.get(key);
            if (value != null) {
                // actualizar orden
                order.remove(key);
                order.add(key);
            }
            return value;
        } finally {
            lock.unlock();
        }
    }

    public void put(K key, V value) {
        lock.lock();
        try {
            if (map.containsKey(key)) {
                order.remove(key);
            } else if (map.size() >= maxEntries) {
                // eliminar el más antiguo
                Iterator<K> it = order.iterator();
                if (it.hasNext()) {
                    K eldest = it.next();
                    it.remove();
                    map.remove(eldest);
                }
            }
            map.put(key, value);
            order.add(key);
        } finally {
            lock.unlock();
        }
    }

    public V computeIfAbsent(K key, java.util.function.Function<? super K, ? extends V> mappingFunction) {
        V value = get(key);
        if (value == null) {
            V newValue = mappingFunction.apply(key);
            put(key, newValue);
            return newValue;
        }
        return value;
    }

    public boolean containsKey(K key) {
        return map.containsKey(key);
    }

    public int size() {
        return map.size();
    }

    public void clear() {
        lock.lock();
        try {
            map.clear();
            order.clear();
        } finally {
            lock.unlock();
        }
    }
}
