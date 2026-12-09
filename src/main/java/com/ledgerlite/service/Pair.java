package com.ledgerlite.service;

/**
 * Generic immutable key-value pair demonstrating multi-parameter Generics (Unit 3).
 * Owned by Member 2 (JDBC, Generics, Collections, I/O & Threads).
 */
public record Pair<K, V>(K key, V value) {

    public static <K, V> Pair<K, V> of(K key, V value) {
        return new Pair<>(key, value);
    }
}
