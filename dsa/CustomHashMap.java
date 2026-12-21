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
    // One entry of a bucket's linked list. 'next' chains entries whose keys land in the same bucket (collision handling).
    private static class Node<K, V> {
        final K key;
        V value;
        Node<K, V> next;
        Node(K key, V value, Node<K, V> next) { this.key = key; this.value = value; this.next = next; }
    }

    private static final int DEFAULT_CAPACITY = 16;
    private static final double MAX_LOAD_FACTOR = 0.75;

    // table = array of buckets; each slot holds the head of a linked list (or null if empty).
    private Node<K, V>[] table;
    private int size;
    private int rehashCount;

    // Default constructor: start with 16 buckets.
    public CustomHashMap() { this(DEFAULT_CAPACITY); }

    // Java cannot create a generic array directly, so we create a raw Node[] and cast it (that is why the warning is suppressed).
    @SuppressWarnings({"unchecked", "rawtypes"})
    public CustomHashMap(int initialCapacity) {
        table = (Node<K, V>[]) new Node[Math.max(4, initialCapacity)];
    }

    // Maps a key to a bucket index. '& 0x7fffffff' clears the sign bit so the index is never negative.
    private int indexFor(Object key, int length) {
        int h = (key == null) ? 0 : key.hashCode();
        return (h & 0x7fffffff) % length;
    }

    /** Insert/update. Returns the previous value or null. */
    public V put(K key, V value) {
        int i = indexFor(key, table.length);
        for (Node<K, V> n = table[i]; n != null; n = n.next) {
            // Key already present: overwrite its value instead of adding a duplicate.
            if (Objects.equals(n.key, key)) {
                V old = n.value;
                n.value = value;
                return old;
            }
        }
        // New key: insert at the head of the chain - O(1).
        table[i] = new Node<>(key, value, table[i]);
        size++;
        // Grow before chains get long, so the average lookup stays O(1).
        if (size > MAX_LOAD_FACTOR * table.length) rehash();
        return null;
    }

    // Looks at ONE bucket only: compute the index from the hash, then walk that short chain comparing keys with equals().
    // Returns null when the key is absent.
    public V get(K key) {
        for (Node<K, V> n = table[indexFor(key, table.length)]; n != null; n = n.next) {
            if (Objects.equals(n.key, key)) return n.value;
        }
        return null;
    }

    // Same walk as get(), but returns true/false, so a key stored with a null value is not mistaken for a missing key.
    public boolean containsKey(K key) {
        for (Node<K, V> n = table[indexFor(key, table.length)]; n != null; n = n.next) {
            if (Objects.equals(n.key, key)) return true;
        }
        return false;
    }

    // Unlinks the matching node from its chain: if it is the head, the bucket points to the next node;
    // otherwise the previous node skips over it.
    public V remove(K key) {
        int i = indexFor(key, table.length);
        // Walk the chain while remembering the previous node, so the matching node can be unlinked.
        Node<K, V> prev = null;
        for (Node<K, V> n = table[i]; n != null; prev = n, n = n.next) {
            if (Objects.equals(n.key, key)) {
                // prev == null means the node we remove is the head of the bucket.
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
        // Keep the old table to read from, and allocate a new one twice as big.
        Node<K, V>[] old = table;
        Node<K, V>[] bigger = (Node<K, V>[]) new Node[old.length * 2];
        // Visit every old bucket and move every node of its chain into the new table.
        for (Node<K, V> head : old) {
            Node<K, V> n = head;
            while (n != null) {
                // Save 'next' first: relinking n below overwrites n.next.
                Node<K, V> next = n.next;
                int idx = indexFor(n.key, bigger.length);
                // Push n onto the front of its new bucket (existing nodes are reused, nothing is copied).
                n.next = bigger[idx];
                bigger[idx] = n;
                n = next;
            }
        }
        // Switch to the new table and count the rehash (the tests and the report read this counter).
        table = bigger;
        rehashCount++;
    }

    // Snapshot lists used for display / persistence: O(capacity + n).
    public List<K> keys() {
        // Pre-size the list to avoid resizing, then visit every bucket and every node of its chain.
        List<K> out = new ArrayList<>(size);
        for (Node<K, V> head : table) for (Node<K, V> n = head; n != null; n = n.next) out.add(n.key);
        return out;
    }

    public List<V> values() {
        List<V> out = new ArrayList<>(size);
        for (Node<K, V> head : table) for (Node<K, V> n = head; n != null; n = n.next) out.add(n.value);
        return out;
    }

    // Reset to an empty table of 16 buckets.
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void clear() {
        table = (Node<K, V>[]) new Node[DEFAULT_CAPACITY];
        size = 0;
    }

    // Simple accessors: size = number of entries, capacity = number of buckets,
    // loadFactor = size / capacity (a rehash is triggered above 0.75).
    public int size() { return size; }
    public boolean isEmpty() { return size == 0; }
    public int capacity() { return table.length; }
    public int rehashCount() { return rehashCount; }
    public double loadFactor() { return (double) size / table.length; }
}
