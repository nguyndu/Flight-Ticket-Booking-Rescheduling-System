package dsa;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Custom hash table - Separate Chaining (a singly linked list in each bucket).
 * Rehash (doubles the table) when the load factor exceeds 0.75.
 *
 * Complexity: get/put/remove average O(1), worst case O(n) (all keys collide). Space O(n + m).
 */
public class CustomHashMap<K, V> {
    private static class Node<K, V> {
        final K key;
        V value;
        Node<K, V> next;
        Node(K key, V value, Node<K, V> next) { this.key = key; this.value = value; this.next = next; }
    }

    private static final int DEFAULT_CAPACITY = 16;
    private static final double MAX_LOAD_FACTOR = 0.75;

    private Node<K, V>[] table;
    private int size;
    private int rehashCount;

    public CustomHashMap() { this(DEFAULT_CAPACITY); }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public CustomHashMap(int initialCapacity) {
        table = (Node<K, V>[]) new Node[Math.max(4, initialCapacity)];
    }

    private int indexFor(Object key, int length) {
        int h = (key == null) ? 0 : key.hashCode();
        return (h & 0x7fffffff) % length;
    }

    /** Insert/update. Returns the previous value or null. */
    public V put(K key, V value) {
        int i = indexFor(key, table.length);
        for (Node<K, V> n = table[i]; n != null; n = n.next) {
            if (Objects.equals(n.key, key)) {
                V old = n.value;
                n.value = value;
                return old;
            }
        }
        table[i] = new Node<>(key, value, table[i]);
        size++;
        if (size > MAX_LOAD_FACTOR * table.length) rehash();
        return null;
    }

    public V get(K key) {
        for (Node<K, V> n = table[indexFor(key, table.length)]; n != null; n = n.next) {
            if (Objects.equals(n.key, key)) return n.value;
        }
        return null;
    }

    public boolean containsKey(K key) {
        for (Node<K, V> n = table[indexFor(key, table.length)]; n != null; n = n.next) {
            if (Objects.equals(n.key, key)) return true;
        }
        return false;
    }

    public V remove(K key) {
        int i = indexFor(key, table.length);
        Node<K, V> prev = null;
        for (Node<K, V> n = table[i]; n != null; prev = n, n = n.next) {
            if (Objects.equals(n.key, key)) {
                if (prev == null) table[i] = n.next; else prev.next = n.next;
                size--;
                return n.value;
            }
        }
        return null;
    }

    /** Doubles the table and redistributes the nodes: O(n). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private void rehash() {
        Node<K, V>[] old = table;
        Node<K, V>[] bigger = (Node<K, V>[]) new Node[old.length * 2];
        for (Node<K, V> head : old) {
            Node<K, V> n = head;
            while (n != null) {
                Node<K, V> next = n.next;
                int idx = indexFor(n.key, bigger.length);
                n.next = bigger[idx];
                bigger[idx] = n;
                n = next;
            }
        }
        table = bigger;
        rehashCount++;
    }

    public List<K> keys() {
        List<K> out = new ArrayList<>(size);
        for (Node<K, V> head : table) for (Node<K, V> n = head; n != null; n = n.next) out.add(n.key);
        return out;
    }

    public List<V> values() {
        List<V> out = new ArrayList<>(size);
        for (Node<K, V> head : table) for (Node<K, V> n = head; n != null; n = n.next) out.add(n.value);
        return out;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public void clear() {
        table = (Node<K, V>[]) new Node[DEFAULT_CAPACITY];
        size = 0;
    }

    public int size() { return size; }
    public boolean isEmpty() { return size == 0; }
    public int capacity() { return table.length; }
    public int rehashCount() { return rehashCount; }
    public double loadFactor() { return (double) size / table.length; }
}
