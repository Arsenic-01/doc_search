package com.dsa.search.core.ds;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Disjoint Set Union (Union-Find) with path compression and union by rank.
 * Used to cluster repeated / semantically equivalent PYQs across exam years.
 */
public class DisjointSetUnion {
    private final int[] parent;
    private final int[] rank;
    private int componentCount;
    private int unionOperations = 0;

    public DisjointSetUnion(int n) {
        this.parent = new int[n];
        this.rank = new int[n];
        this.componentCount = n;
        for (int i = 0; i < n; i++) {
            parent[i] = i;
            rank[i] = 0;
        }
    }

    public int find(int x) {
        if (parent[x] != x) {
            parent[x] = find(parent[x]); // Path compression
        }
        return parent[x];
    }

    public boolean union(int a, int b) {
        int rootA = find(a);
        int rootB = find(b);
        if (rootA == rootB) {
            return false;
        }
        if (rank[rootA] < rank[rootB]) {
            parent[rootA] = rootB;
        } else if (rank[rootA] > rank[rootB]) {
            parent[rootB] = rootA;
        } else {
            parent[rootB] = rootA;
            rank[rootA]++;
        }
        componentCount--;
        unionOperations++;
        return true;
    }

    public Map<Integer, List<Integer>> getClusters() {
        Map<Integer, List<Integer>> clusters = new LinkedHashMap<>();
        for (int i = 0; i < parent.length; i++) {
            int root = find(i);
            clusters.computeIfAbsent(root, k -> new ArrayList<>()).add(i);
        }
        return clusters;
    }

    public int getComponentCount() {
        return componentCount;
    }

    public int getUnionOperations() {
        return unionOperations;
    }
}
