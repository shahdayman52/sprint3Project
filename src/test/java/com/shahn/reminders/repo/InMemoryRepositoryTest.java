package com.shahn.reminders.repo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.shahn.reminders.domain.Customer;

class InMemoryRepositoryTest {

    private final Customer mostafa = new Customer("C-01", "Mostafa", "0100", false);
    private final Customer aya = new Customer("C-02", "Aya", "0101", false);
    private final Repository<Customer, String> customers = new InMemoryRepository<>(Customer::customerId);

    @Test
    void findsASavedItemById() {
        customers.save(mostafa);
        assertEquals(Optional.of(mostafa), customers.findById("C-01"));
    }

    @Test
    void unknownIdGivesEmpty() {
        assertEquals(Optional.empty(), customers.findById("C-99"));
    }

    @Test
    void keepsTheOrderItemsWereSaved() {
        customers.save(aya);
        customers.save(mostafa);
        assertEquals(List.of(aya, mostafa), customers.findAll());
    }

    @Test
    void sameIdReplacesTheFirstItem() {
        Customer renamed = new Customer("C-01", "Mostafa Adel", "0100", false);
        customers.save(mostafa);
        customers.save(renamed);
        assertEquals(1, customers.size());
        assertEquals(Optional.of(renamed), customers.findById("C-01"));
    }

    @Test
    void callerCannotChangeTheList() {
        customers.save(mostafa);
        assertThrows(UnsupportedOperationException.class, () -> customers.findAll().add(aya));
    }
}