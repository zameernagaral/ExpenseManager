package com.ledgerlite.repository;

import com.ledgerlite.exception.DatabaseOperationException;

import java.util.List;
import java.util.Optional;

/**
 * Generic CRUD repository interface demonstrating Java Generics (Unit 3).
 * Owned by Member 2 (JDBC, Generics, Collections, I/O & Threads).
 */
public interface GenericRepository<T, ID> {

    T save(T entity) throws DatabaseOperationException;

    Optional<T> findById(ID id) throws DatabaseOperationException;

    List<T> findAll() throws DatabaseOperationException;

    boolean update(T entity) throws DatabaseOperationException;

    boolean deleteById(ID id) throws DatabaseOperationException;
}
