package com.dsa.search.core.ds;

import java.util.ArrayList;
import java.util.List;

public class MyHashTable<K, V> {
    private static class Node<K, V> {
        K key;
        V value;
        Node<K, V> next;

        Node(K key, V value) {
            this.key = key;
            this.value = value;
        }
    }

    private Node<K, V>[] buckets;
    private int size;
    private static final double LOAD_FACTOR = 0.75;

    @SuppressWarnings("unchecked")
    public MyHashTable(int capacity) {
        int safeCapacity = Math.max(4, capacity);
        buckets = new Node[safeCapacity];
        size = 0;
    }

    public MyHashTable() {
        this(16);
    }

    // Polynomial rolling hash safe across letters, digits, and symbols
    private int hash(K key) {
        if (key instanceof String str) {
            long hash = 0;
            final int p = 131;
            final long m = 1_000_000_009L;
            long pPow = 1;
            for (int i = 0; i < str.length(); i++) {
                int code = str.charAt(i) + 1;
                hash = (hash + code * pPow) % m;
                pPow = (pPow * p) % m;
            }
            return Math.floorMod((int) hash, buckets.length);
        }
        return Math.floorMod(key.hashCode(), buckets.length);
    }

    public void put(K key, V value) {
        if (key == null) return;
        int index = hash(key);
        Node<K, V> head = buckets[index];
        while (head != null) {
            if (head.key.equals(key)) {
                head.value = value;
                return;
            }
            head = head.next;
        }
        size++;
        Node<K, V> newNode = new Node<>(key, value);
        newNode.next = buckets[index];
        buckets[index] = newNode;
        if ((1.0 * size) / buckets.length > LOAD_FACTOR) {
            resize();
        }
    }

    public V get(K key) {
        if (key == null) return null;
        int index = hash(key);
        Node<K, V> head = buckets[index];
        while (head != null) {
            if (head.key.equals(key)) {
                return head.value;
            }
            head = head.next;
        }
        return null;
    }

    public boolean containsKey(K key) {
        return get(key) != null;
    }

    public V getOrDefault(K key, V defaultValue) {
        V val = get(key);
        return val != null ? val : defaultValue;
    }

    public void putIfAbsent(K key, V value) {
        if (get(key) == null) {
            put(key, value);
        }
    }

    public boolean remove(K key) {
        if (key == null) return false;
        int index = hash(key);
        Node<K, V> curr = buckets[index];
        Node<K, V> prev = null;
        while (curr != null) {
            if (curr.key.equals(key)) {
                if (prev == null) {
                    buckets[index] = curr.next;
                } else {
                    prev.next = curr.next;
                }
                size--;
                return true;
            }
            prev = curr;
            curr = curr.next;
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    public void clear() {
        size = 0;
        buckets = new Node[16];
    }

    public int size() {
        return size;
    }

    public int bucketCount() {
        return buckets.length;
    }

    public double loadFactor() {
        return buckets.length == 0 ? 0.0 : (double) size / buckets.length;
    }

    public int maxChainLength() {
        int max = 0;
        for (Node<K, V> bucket : buckets) {
            int len = 0;
            Node<K, V> curr = bucket;
            while (curr != null) {
                len++;
                curr = curr.next;
            }
            if (len > max) {
                max = len;
            }
        }
        return max;
    }

    public List<K> getKeys() {
        List<K> keyList = new ArrayList<>(size);
        for (Node<K, V> headNode : buckets) {
            Node<K, V> current = headNode;
            while (current != null) {
                keyList.add(current.key);
                current = current.next;
            }
        }
        return keyList;
    }

    @SuppressWarnings("unchecked")
    private void resize() {
        Node<K, V>[] oldBuckets = buckets;
        buckets = new Node[oldBuckets.length * 2];
        size = 0;
        for (Node<K, V> headNode : oldBuckets) {
            while (headNode != null) {
                put(headNode.key, headNode.value);
                headNode = headNode.next;
            }
        }
    }
}
