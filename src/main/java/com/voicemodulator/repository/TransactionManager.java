package com.voicemodulator.repository;

import java.util.function.Supplier;

/**
 * Transaction boundary used by the service layer, so services don't depend on
 * JDBC types. All repository calls made inside the callback commit or roll back together.
 */
public interface TransactionManager {

    <R> R inTransaction(Supplier<R> work);

    default void runInTransaction(Runnable work) {
        inTransaction(() -> {
            work.run();
            return null;
        });
    }
}
