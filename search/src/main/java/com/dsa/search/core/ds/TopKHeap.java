package com.dsa.search.core.ds;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;

public class TopKHeap<T> {
    private final Object[] heap;
    private int size;
    private final int k;
    private final ToDoubleFunction<T> scoreExtractor;

    public TopKHeap(int k, ToDoubleFunction<T> scoreExtractor) {
        this.k = Math.max(1, k);
        this.heap = new Object[this.k];
        this.size = 0;
        this.scoreExtractor = scoreExtractor;
    }

    public void add(T item) {
        double score = scoreExtractor.applyAsDouble(item);
        if (size < k) {
            heap[size] = item;
            heapifyUp(size);
            size++;
        } else if (score > scoreOf(0)) {
            heap[0] = item;
            heapifyDown(0);
        }
    }

    @SuppressWarnings("unchecked")
    private T itemAt(int index) {
        return (T) heap[index];
    }

    private double scoreOf(int index) {
        return scoreExtractor.applyAsDouble(itemAt(index));
    }

    private void heapifyUp(int index) {
        int parent = (index - 1) / 2;
        while (index > 0 && scoreOf(index) < scoreOf(parent)) {
            swap(index, parent);
            index = parent;
            parent = (index - 1) / 2;
        }
    }

    private void heapifyDown(int index) {
        int smallest = index;
        int left = 2 * index + 1;
        int right = 2 * index + 2;

        if (left < size && scoreOf(left) < scoreOf(smallest)) smallest = left;
        if (right < size && scoreOf(right) < scoreOf(smallest)) smallest = right;

        if (smallest != index) {
            swap(index, smallest);
            heapifyDown(smallest);
        }
    }

    private void swap(int i, int j) {
        Object temp = heap[i];
        heap[i] = heap[j];
        heap[j] = temp;
    }

    public List<T> getSortedResults() {
        List<T> results = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            results.add(itemAt(i));
        }
        results.sort((a, b) -> Double.compare(scoreExtractor.applyAsDouble(b), scoreExtractor.applyAsDouble(a)));
        return results;
    }
}
