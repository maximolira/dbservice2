package cl.telemodem.jdbcservice2.domain.index.bplustree;

class BPlusNode<K extends Comparable<K>, V> {
    boolean isLeaf;
    java.util.List<K> keys;
    java.util.List<BPlusNode<K, V>> children;
    java.util.List<V> values;
    BPlusNode<K, V> next; // enlace entre hojas

    BPlusNode(boolean isLeaf) {
        this.isLeaf = isLeaf;
        this.keys = new java.util.ArrayList<>();
        if (isLeaf) {
            this.values = new java.util.ArrayList<>();
        } else {
            this.children = new java.util.ArrayList<>();
        }
    }
}