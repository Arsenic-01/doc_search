package com.dsa.search.core.ds;

import java.util.BitSet;

public class BloomFilter {
    private final BitSet bitSet;
    private final int size;
    private final int[] hashSeeds = {31, 37, 41, 43, 47};

    public BloomFilter(int size) {
        this.size = Math.max(64, size);
        this.bitSet = new BitSet(this.size);
    }

    public void add(String word) {
        if (word == null || word.isEmpty()) return;
        for (int seed : hashSeeds) {
            bitSet.set((hash(word, seed) & 0x7fffffff) % size);
        }
    }

    public boolean mightContain(String word) {
        if (word == null || word.isEmpty()) return false;
        for (int seed : hashSeeds) {
            if (!bitSet.get((hash(word, seed) & 0x7fffffff) % size)) {
                return false; // Definitely absent
            }
        }
        return true;
    }

    private int hash(String word, int seed) {
        int hash = 0;
        for (int i = 0; i < word.length(); i++) {
            hash = (hash * seed) + word.charAt(i);
        }
        return hash;
    }

    public void clear() {
        bitSet.clear();
    }

    public int getSize() {
        return size;
    }

    public int getSetBitCount() {
        return bitSet.cardinality();
    }

    public double getFillRatio() {
        return (double) bitSet.cardinality() / size;
    }
}
