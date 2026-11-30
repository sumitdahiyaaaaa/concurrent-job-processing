
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Semaphore;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

public class JobProcessor {

    record Job(String id, int payload, int units, boolean stop) {}

    static class WorkQueue {

        final int capacity;
        final boolean semaphoreMode;

        final Semaphore empty;
        final Semaphore full;

        final ArrayDeque<Job> queue = new ArrayDeque<>();

        final ReentrantLock mutex = new ReentrantLock();
        final Condition notFull = mutex.newCondition();
        final Condition notEmpty = mutex.newCondition();

        final List<String> events = new ArrayList<>();

        int sequence = 0;
        int produced = 0;
        int dequeued = 0;
        int completed = 0;
        int maxOccupancy = 0;
        long resultSum = 0;

        WorkQueue(int capacity, boolean semaphoreMode) {
            this.capacity = capacity;
            this.semaphoreMode = semaphoreMode;

            empty = new Semaphore(capacity);
            full = new Semaphore(0);

            events.add(
                "seq,actor,event,job_id,occupancy,result"
            );
        }

        private void log(String actor, String event,
                         Job job, String result) {

            events.add(
                (++sequence) + "," +
                actor + "," +
                event + "," +
                job.id() + "," +
                queue.size() + "," +
                result
            );
        }

        void put(Job job, String actor)
                throws InterruptedException {

            if (semaphoreMode) {
                empty.acquire();
            }

            mutex.lock();

            try {
                if (!semaphoreMode) {
                    while (queue.size() == capacity) {
                        notFull.await();
                    }
                }

                queue.addLast(job);

                maxOccupancy = Math.max(
                    maxOccupancy, queue.size()
                );

                if (job.stop()) {
                    log(actor, "STOP_ENQ", job, "-");
                } else {
                    produced++;
                    log(actor, "ENQ", job, "-");
                }

                if (!semaphoreMode) {
                    notEmpty.signal();
                }

            } finally {
                mutex.unlock();
            }

            if (semaphoreMode) {
                full.release();
            }
        }

        Job get(String actor)
                throws InterruptedException {

            if (semaphoreMode) {
                full.acquire();
            }

            Job job;

            mutex.lock();

            try {
                if (!semaphoreMode) {
                    while (queue.isEmpty()) {
                        notEmpty.await();
                    }
                }

                job = queue.removeFirst();

                if (job.stop()) {
                    log(actor, "STOP_GET", job, "-");
                } else {
                    dequeued++;
                    log(actor, "DEQ", job, "-");
                }

                if (!semaphoreMode) {
                    notFull.signal();
                }

            } finally {
                mutex.unlock();
            }

            if (semaphoreMode) {
                empty.release();
            }

            return job;
        }

        void done(String actor, Job job, int result) {

            mutex.lock();

            try {
                completed++;
                resultSum += result;

                log(actor, "DONE", job,
                    Integer.toString(result));

            } finally {
                mutex.unlock();
            }
        }
    }

    static void interrupted(InterruptedException e) {

        Thread.currentThread().interrupt();

        System.err.println("ERROR: Worker interrupted");

        System.exit(1);
    }

    public static void main(String[] args) {

        try {

            if (args.length != 3 ||
                (!args[0].equals("cv") &&
                 !args[0].equals("sem"))) {

                throw new IllegalArgumentException(
                    "Usage: JobProcessor <cv|sem> <config> <events.csv>"
                );
            }

            Config config = Config.load(args[1]);

            WorkQueue queue = new WorkQueue(
                config.capacity,
                args[0].equals("sem")
            );

            Thread[] producers =
                new Thread[config.producers];

            Thread[] consumers =
                new Thread[config.consumers];

            for (int i = 0; i < producers.length; i++) {

                final int p = i;

                producers[i] = new Thread(() -> {

                    try {

                        for (int j = p + 1;
                             j <= config.jobs;
                             j += config.producers) {

                            int payload =
                                (37 * j + 11 * config.seed)
                                % 1000;

                            int units =
                                1 + ((j + config.seed) % 5);

                            Job job = new Job(
                                Integer.toString(j),
                                payload,
                                units,
                                false
                            );

                            queue.put(job, "P" + p);
                        }

                    } catch (InterruptedException e) {
                        interrupted(e);
                    }

                }, "P" + p);
            }

            for (int i = 0; i < consumers.length; i++) {

                final int c = i;

                consumers[i] = new Thread(() -> {

                    try {

                        while (true) {

                            Job job = queue.get("C" + c);

                            if (job.stop()) {
                                break;
                            }

                            if (config.delayMs > 0) {

                                Thread.sleep(
                                    (long) job.units()
                                    * config.delayMs
                                );
                            }

                            int result =
                                job.payload() * job.units()
                                + Integer.parseInt(job.id());

                            queue.done("C" + c, job, result);
                        }

                    } catch (InterruptedException e) {
                        interrupted(e);
                    }

                }, "C" + c);
            }

            long start = System.nanoTime();

            for (Thread consumer : consumers) {
                consumer.start();
            }

            for (Thread producer : producers) {
                producer.start();
            }

            for (Thread producer : producers) {
                producer.join();
            }

            for (int i = 1; i <= config.consumers; i++) {

                queue.put(
                    new Job("STOP" + i, 0, 0, true),
                    "MAIN"
                );
            }

            for (Thread consumer : consumers) {
                consumer.join();
            }

            long elapsedMs =
                (System.nanoTime() - start) / 1_000_000;

            Path output = Path.of(args[2]);

            if (output.getParent() != null) {
                Files.createDirectories(output.getParent());
            }

            Files.write(output, queue.events);

            System.out.println("jobs=" + config.jobs);
            System.out.println("produced=" + queue.produced);
            System.out.println("dequeued=" + queue.dequeued);
            System.out.println("completed=" + queue.completed);
            System.out.println("result_sum=" + queue.resultSum);
            System.out.println("max_occupancy=" + queue.maxOccupancy);
            System.out.println("elapsed_ms=" + elapsedMs);

        } catch (Exception e) {

            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }

            System.err.println("ERROR: " + e.getMessage());

            System.exit(1);
        }
    }
}
