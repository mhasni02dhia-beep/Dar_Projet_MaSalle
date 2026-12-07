package com.masalle.server;

import com.masalle.model.Room;
import com.masalle.server.service.exception.ConflictException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Test de concurrence : plusieurs threads tentent de reserver exactement le
 * meme creneau. SQLite (BEGIN IMMEDIATE + trigger) doit en accepter un seul.
 */
class BookingConcurrencyTest {

    @Test
    void onlyOneConcurrentBookingWins(@TempDir Path tempDir) throws Exception {
        TestServices services = TestServices.create(tempDir);
        Room room = services.roomService().createRoom(TestServices.roomRequest("Salle concurrence", 50));

        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            for (int round = 1; round <= 3; round++) {
                String start = String.format("2030-05-%02dT09:00", round);
                String end = String.format("2030-05-%02dT10:00", round);

                CountDownLatch ready = new CountDownLatch(4);
                CountDownLatch go = new CountDownLatch(1);
                List<Future<Boolean>> futures = new ArrayList<>();
                for (int i = 0; i < 4; i++) {
                    final int attempt = i + 1;
                    futures.add(pool.submit(() -> {
                        ready.countDown();
                        go.await(10, TimeUnit.SECONDS);
                        try {
                            services.bookingService().createBooking(TestServices.bookingRequest(
                                    room.getId(), "Tentative " + attempt, start, end, 20));
                            return true;
                        } catch (ConflictException ex) {
                            return false;
                        }
                    }));
                }

                assertTrue(ready.await(5, TimeUnit.SECONDS), "Les threads doivent etre prets");
                go.countDown();

                int successes = 0;
                for (Future<Boolean> future : futures) {
                    if (Boolean.TRUE.equals(future.get(30, TimeUnit.SECONDS))) {
                        successes++;
                    }
                }
                assertEquals(1, successes,
                        "Un seul thread doit obtenir le creneau du round " + round);
            }

            long bookingsForRoom = services.bookingService()
                    .getBookingsForRoom(room.getId()).stream()
                    .filter(b -> b.getStatus() == com.masalle.model.BookingStatus.CONFIRMED)
                    .count();
            assertEquals(3, bookingsForRoom,
                    "Trois rounds concurrents doivent laisser exactement trois reservations");
        } finally {
            pool.shutdownNow();
        }
    }
}
