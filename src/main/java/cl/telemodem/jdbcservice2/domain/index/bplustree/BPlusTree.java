package cl.telemodem.jdbcservice2.domain.index.bplustree;

public class BPlusTree<K extends Comparable<K>, V> {
    private BPlusNode<K, V> root;
    private int order; // grado máximo (ej: 4 → 3 claves por nodo)

    public BPlusTree(int order) {
        this.order = order;
        this.root = new BPlusNode<>(true);
    }

    // Buscar un valor por clave
    public V search(K key) {
        BPlusNode<K, V> node = root;
        while (!node.isLeaf) {
            int i = 0;
            while (i < node.keys.size() && key.compareTo(node.keys.get(i)) >= 0) {
                i++;
            }
            node = node.children.get(i);
        }
        for (int i = 0; i < node.keys.size(); i++) {
            if (node.keys.get(i).compareTo(key) == 0) {
                return node.values.get(i);
            }
        }
        return null;
    }

    // Insertar clave-valor
    public void insert(K key, V value) {
        BPlusNode<K, V> rootNode = root;
        if (rootNode.keys.size() == order - 1) {
            BPlusNode<K, V> newRoot = new BPlusNode<>(false);
            newRoot.children.add(rootNode);
            splitChild(newRoot, 0, rootNode);
            root = newRoot;
        }
        insertNonFull(root, key, value);
    }

    private void insertNonFull(BPlusNode<K, V> node, K key, V value) {
        if (node.isLeaf) {
            int i = 0;
            while (i < node.keys.size() && key.compareTo(node.keys.get(i)) > 0) {
                i++;
            }
            node.keys.add(i, key);
            node.values.add(i, value);
        } else {
            int i = node.keys.size() - 1;
            while (i >= 0 && key.compareTo(node.keys.get(i)) < 0) {
                i--;
            }
            i++;
            BPlusNode<K, V> child = node.children.get(i);
            if (child.keys.size() == order - 1) {
                splitChild(node, i, child);
                if (key.compareTo(node.keys.get(i)) > 0) {
                    i++;
                }
            }
            insertNonFull(node.children.get(i), key, value);
        }
    }

    private void splitChild(BPlusNode<K, V> parent, int index, BPlusNode<K, V> child) {
        int mid = (order - 1) / 2;
        BPlusNode<K, V> newNode = new BPlusNode<>(child.isLeaf);

        parent.keys.add(index, child.keys.get(mid));
        parent.children.add(index + 1, newNode);

        if (child.isLeaf) {
            // mover claves/valores a la derecha
            newNode.keys.addAll(child.keys.subList(mid, child.keys.size()));
            newNode.values.addAll(child.values.subList(mid, child.values.size()));

            child.keys = new java.util.ArrayList<>(child.keys.subList(0, mid));
            child.values = new java.util.ArrayList<>(child.values.subList(0, mid));

            // mantener enlace entre hojas
            newNode.next = child.next;
            child.next = newNode;
        } else {
            newNode.keys.addAll(child.keys.subList(mid + 1, child.keys.size()));
            newNode.children.addAll(child.children.subList(mid + 1, child.children.size()));

            child.keys = new java.util.ArrayList<>(child.keys.subList(0, mid));
            child.children = new java.util.ArrayList<>(child.children.subList(0, mid + 1));
        }
    }

    // Búsqueda por rango usando enlaces de hojas
    public java.util.List<V> rangeSearch(K fromKey, K toKey) {
        java.util.List<V> result = new java.util.ArrayList<>();
        BPlusNode<K, V> node = root;

        while (!node.isLeaf) {
            int i = 0;
            while (i < node.keys.size() && fromKey.compareTo(node.keys.get(i)) >= 0) {
                i++;
            }
            node = node.children.get(i);
        }

        while (node != null) {
            for (int i = 0; i < node.keys.size(); i++) {
                K key = node.keys.get(i);
                if (key.compareTo(toKey) > 0) {
                    return result;
                }
                if (key.compareTo(fromKey) >= 0) {
                    result.add(node.values.get(i));
                }
            }
            node = node.next;
        }
        return result;
    }
}