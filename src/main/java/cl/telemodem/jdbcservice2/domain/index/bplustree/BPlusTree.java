package cl.telemodem.jdbcservice2.domain.index.bplustree;

import java.util.ArrayList;
import java.util.List;

import org.apache.calcite.sql.type.SqlTypeName;
import org.springframework.context.ApplicationContext;

import cl.telemodem.jdbcservice2.domain.index.Index;
import cl.telemodem.jdbcservice2.domain.services.EngineService;
import cl.telemodem.jdbcservice2.infraestructure.confs.ApplicationContextUtils;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.log4j.Log4j2;

@Log4j2
public class BPlusTree<K extends Comparable<K>, V> implements Index<K, V> {
    private BPlusNode<K, V> root;
    private int order; 
    @Getter
    @Setter
    private String name;

    @Setter
    @Getter
    private SqlTypeName datatype;
    
    public BPlusTree() {
        ApplicationContext appCtx = ApplicationContextUtils.getApplicationContext();
        var cservice = appCtx.getBean("engineService", EngineService.class);
        this.order = Math.max(3, cservice.getBtreeDefaultOrder());
        this.root = new BPlusNode<>(true); // nodo hoja inicial
    }
    @Override
    public V search(K key) {
        if (key == null) return null;
        BPlusNode<K, V> node = root;
        while (!node.isLeaf) {
            int i = 0;
            while (i < node.keys.size() && key.compareTo(node.keys.get(i)) >= 0) i++;
            node = node.children.get(i);
        }
        for (int i = 0; i < node.keys.size(); i++) {
            if (node.keys.get(i).compareTo(key) == 0) {
                return node.values.get(i);
            }
        }
        return null;
    }

    @Override
    public void insert(K key, V value) {
        if (key == null) return;
        BPlusNode<K, V> r = root;
        if (r.keys.size() == order - 1) {
            BPlusNode<K, V> s = new BPlusNode<>(false);
            s.children.add(r);
            splitChild(s, 0, r);
            root = s;
        }
        insertNonFull(root, key, value);
    }

    private void insertNonFull(BPlusNode<K, V> node, K key, V value) {
        if (node.isLeaf) {
            int i = 0;
            while (i < node.keys.size() && key.compareTo(node.keys.get(i)) > 0) i++;
            if (i < node.keys.size() && key.compareTo(node.keys.get(i)) == 0) {
                node.values.set(i, value);
            } else {
                node.keys.add(i, key);
                node.values.add(i, value);
            }
        } else {
            int i = node.keys.size() - 1;
            while (i >= 0 && key.compareTo(node.keys.get(i)) < 0) i--;
            i++;
            BPlusNode<K, V> child = node.children.get(i);
            if (child.keys.size() == order - 1) {
                splitChild(node, i, child);
                if (key.compareTo(node.keys.get(i)) >= 0) i++;
            }
            insertNonFull(node.children.get(i), key, value);
        }
    }

    private void splitChild(BPlusNode<K, V> parent, int index, BPlusNode<K, V> child) {
        int mid = (order - 1) / 2;
        BPlusNode<K, V> newNode = new BPlusNode<>(child.isLeaf);
        if (child.isLeaf) {
            newNode.keys.addAll(child.keys.subList(mid, child.keys.size()));
            newNode.values.addAll(child.values.subList(mid, child.values.size()));
            child.keys = new ArrayList<>(child.keys.subList(0, mid));
            child.values = new ArrayList<>(child.values.subList(0, mid));
            newNode.next = child.next;
            child.next = newNode;
            parent.keys.add(index, newNode.keys.get(0));
            parent.children.add(index + 1, newNode);
        } else {
            newNode.keys.addAll(child.keys.subList(mid + 1, child.keys.size()));
            newNode.children.addAll(child.children.subList(mid + 1, child.children.size()));
            K midKey = child.keys.get(mid);
            child.keys = new ArrayList<>(child.keys.subList(0, mid));
            child.children = new ArrayList<>(child.children.subList(0, mid + 1));
            parent.keys.add(index, midKey);
            parent.children.add(index + 1, newNode);
        }
    }


    public List<V> searchRange(K fromKey, K toKey) {
        List<V> results = new ArrayList<>();
        if (fromKey == null || toKey == null || fromKey.compareTo(toKey) > 0) {
            return results;
        }
        BPlusNode<K, V> node = root;
        while (!node.isLeaf) {
            int i = 0;
            while (i < node.keys.size() && fromKey.compareTo(node.keys.get(i)) >= 0) i++;
            node = node.children.get(i);
        }
        boolean done = false;
        while (node != null && !done) {
            for (int i = 0; i < node.keys.size(); i++) {
                K key = node.keys.get(i);
                if (key.compareTo(fromKey) >= 0 && key.compareTo(toKey) <= 0) results.add(node.values.get(i));
                else if (key.compareTo(toKey) > 0) { done = true; break; }
            }
            node = node.next;
        }
        return results;
    }

    public K getMinKey() {
        BPlusNode<K, V> node = root;
        while (!node.isLeaf) node = node.children.get(0);
        return node.keys.isEmpty() ? null : node.keys.get(0);
    }

    public K getMaxKey() {
        BPlusNode<K, V> node = root;
        while (!node.isLeaf) node = node.children.get(node.children.size() - 1);
        return node.keys.isEmpty() ? null : node.keys.get(node.keys.size() - 1);
    }
}

class BPlusNode<K extends Comparable<K>, V> {
    boolean isLeaf;
    List<K> keys;
    List<BPlusNode<K, V>> children;
    List<V> values;
    BPlusNode<K, V> next;

    BPlusNode(boolean isLeaf) {
        this.isLeaf = isLeaf;
        keys = new ArrayList<>();
        if (isLeaf) values = new ArrayList<>();
        else children = new ArrayList<>();
    }
}
