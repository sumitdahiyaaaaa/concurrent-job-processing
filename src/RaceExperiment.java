
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.locks.ReentrantLock;

public class RaceExperiment {

    private static int sequence = 0;

    static synchronized void log(String message) {
        System.out.println(++sequence + ". " + message);
    }

    public static void main(String[] args) throws Exception {
        forcedRace();
        repairedRace();
    }

    static void forcedRace() throws Exception {
        AtomicInteger counter = new AtomicInteger(0);
        CyclicBarrier barrier = new CyclicBarrier(2);

        System.out.println("=== Forced Race ===");

        Runnable task = () -> {
            String name = Thread.currentThread().getName();

            int local = counter.get();
            log(name + " READ counter=" + local);

            local = local + 1;
            log(name + " PRIVATE value=" + local);

            try {
                barrier.await();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }

            counter.set(local);
            log(name + " WRITE counter=" + local);
        };

        Thread worker1 = new Thread(task, "Worker 1");
        Thread worker2 = new Thread(task, "Worker 2");

        worker1.start();
        worker2.start();

        worker1.join();
        worker2.join();

        log("Forced final counter: " + counter.get());
    }

    static void repairedRace() throws Exception {
        AtomicInteger counter = new AtomicInteger(0);
        ReentrantLock mutex = new ReentrantLock();

        sequence = 0;

        System.out.println("\n=== Repaired Race ===");

        Runnable task = () -> {
            String name = Thread.currentThread().getName();

            mutex.lock();

            try {
                int local = counter.get();
                log(name + " READ counter=" + local);

                local = local + 1;
                log(name + " PRIVATE value=" + local);

                counter.set(local);
                log(name + " WRITE counter=" + local);
            } finally {
                mutex.unlock();
            }
        };

        Thread worker1 = new Thread(task, "Worker 1");
        Thread worker2 = new Thread(task, "Worker 2");

        worker1.start();
        worker2.start();

        worker1.join();
        worker2.join();

        log("Repaired final counter: " + counter.get());
    }
}
