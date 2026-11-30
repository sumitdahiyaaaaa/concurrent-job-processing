
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class TraceChecker {

    static String location = "EOF";

    static void require(boolean condition, String reason) {
        if (!condition) {
            throw new IllegalArgumentException(reason);
        }
    }

    static int number(String value) {
        require(value.matches("[0-9]+"),
                "Invalid integer: " + value);
        return Integer.parseInt(value);
    }

    static int actorIndex(String actor, String prefix, int limit) {
        require(actor.matches(prefix + "(0|[1-9][0-9]*)"),
                "Invalid actor: " + actor);

        int index = number(actor.substring(prefix.length()));

        require(index < limit, "Actor out of range");

        return index;
    }

    static int expectedResult(int job, int seed) {
        int payload = (37 * job + 11 * seed) % 1000;
        int units = 1 + ((job + seed) % 5);

        return payload * units + job;
    }

    public static void main(String[] args) {

        try {

            require(args.length == 2,
                    "Usage: TraceChecker <config> <csv>");

            Config config = Config.load(args[0]);

            List<String> lines =
                Files.readAllLines(Path.of(args[1]));

            require(!lines.isEmpty(), "Empty trace");

            location = "header";

            require(
                lines.get(0).equals(
                    "seq,actor,event,job_id,occupancy,result"
                ),
                "Invalid CSV header"
            );

            ArrayDeque<String> queue = new ArrayDeque<>();

            Set<Integer> enqueued = new HashSet<>();
            Set<Integer> dequeued = new HashSet<>();
            Set<Integer> completed = new HashSet<>();

            Set<String> stopEnqueued = new HashSet<>();
            Set<String> stopRemoved = new HashSet<>();
            Set<String> stoppedConsumers = new HashSet<>();

            Map<String, Integer> activeJobs = new HashMap<>();

            long resultSum = 0;
            int maxOccupancy = 0;

            for (int i = 1; i < lines.size(); i++) {

                location = "event " + i;

                String[] fields = lines.get(i).split(",", -1);

                require(fields.length == 6,
                        "Expected six CSV fields");

                int seq = number(fields[0]);
                String actor = fields[1];
                String event = fields[2];
                String id = fields[3];
                int occupancy = number(fields[4]);
                String result = fields[5];

                require(seq == i,
                        "Nonconsecutive sequence number");

                require(!stoppedConsumers.contains(actor),
                        "Event after consumer stopped");

                require(occupancy <= config.capacity,
                        "Occupancy exceeds capacity");

                if (!event.equals("DONE")) {
                    require(result.equals("-"),
                            "Unexpected result field");
                }

                int job = 0;

                if (event.equals("ENQ") ||
                    event.equals("DEQ") ||
                    event.equals("DONE")) {

                    job = number(id);

                    require(job >= 1 && job <= config.jobs,
                            "Job ID out of range");

                    require(id.equals(Integer.toString(job)),
                            "Invalid job ID format");
                }

                switch (event) {

                    case "ENQ": {

                        int producer = actorIndex(
                            actor, "P", config.producers
                        );

                        require(
                            (job - 1) % config.producers
                            == producer,
                            "Incorrect producer ownership"
                        );

                        require(stopEnqueued.isEmpty(),
                                "Real job enqueued after STOP");

                        require(enqueued.add(job),
                                "Duplicate ENQ");

                        queue.addLast(id);

                        break;
                    }

                    case "DEQ": {

                        actorIndex(
                            actor, "C", config.consumers
                        );

                        require(!activeJobs.containsKey(actor),
                                "Consumer already processing a job");

                        require(!queue.isEmpty(),
                                "DEQ from empty queue");

                        require(queue.peekFirst().equals(id),
                                "FIFO violation");

                        require(enqueued.contains(job),
                                "Job was not enqueued");

                        require(dequeued.add(job),
                                "Duplicate DEQ");

                        queue.removeFirst();

                        activeJobs.put(actor, job);

                        break;
                    }

                    case "DONE": {

                        actorIndex(
                            actor, "C", config.consumers
                        );

                        require(activeJobs.containsKey(actor),
                                "Consumer has no active job");

                        require(activeJobs.get(actor) == job,
                                "DONE does not match active job");

                        require(dequeued.contains(job),
                                "Job was not dequeued");

                        require(completed.add(job),
                                "Duplicate DONE");

                        int actual = number(result);

                        int expected = expectedResult(
                            job, config.seed
                        );

                        require(actual == expected,
                                "Incorrect result for job " + job);

                        resultSum += actual;

                        activeJobs.remove(actor);

                        break;
                    }

                    case "STOP_ENQ": {

                        require(actor.equals("MAIN"),
                                "Only MAIN can enqueue STOP");

                        require(enqueued.size() == config.jobs,
                                "STOP before all real jobs enqueued");

                        require(id.matches("STOP[1-9][0-9]*"),
                                "Invalid STOP ID");

                        int stop = number(id.substring(4));

                        require(stop <= config.consumers,
                                "STOP ID out of range");

                        require(stopEnqueued.add(id),
                                "Duplicate STOP_ENQ");

                        queue.addLast(id);

                        break;
                    }

                    case "STOP_GET": {

                        actorIndex(
                            actor, "C", config.consumers
                        );

                        require(!activeJobs.containsKey(actor),
                                "Consumer stopped with unfinished job");

                        require(stopEnqueued.contains(id),
                                "Unknown STOP ID");

                        require(!queue.isEmpty(),
                                "STOP_GET from empty queue");

                        require(queue.peekFirst().equals(id),
                                "STOP FIFO violation");

                        require(stopRemoved.add(id),
                                "Duplicate STOP_GET");

                        require(stoppedConsumers.add(actor),
                                "Consumer stopped twice");

                        queue.removeFirst();

                        break;
                    }

                    default:
                        throw new IllegalArgumentException(
                            "Unknown event: " + event
                        );
                }

                require(queue.size() <= config.capacity,
                        "Queue capacity exceeded");

                require(queue.size() == occupancy,
                        "Recorded occupancy does not match queue");

                maxOccupancy = Math.max(
                    maxOccupancy, queue.size()
                );
            }

            location = "EOF";

            require(queue.isEmpty(),
                    "Queue not empty");

            require(activeJobs.isEmpty(),
                    "Unfinished consumer jobs");

            require(enqueued.size() == config.jobs,
                    "Missing ENQ events");

            require(dequeued.size() == config.jobs,
                    "Missing DEQ events");

            require(completed.size() == config.jobs,
                    "Missing DONE events");

            require(stopEnqueued.size() == config.consumers,
                    "Missing STOP_ENQ events");

            require(stopRemoved.size() == config.consumers,
                    "Missing STOP_GET events");

            require(stoppedConsumers.size() == config.consumers,
                    "Not all consumers stopped");

            int expectedEvents =
                3 * config.jobs + 2 * config.consumers;

            require(lines.size() - 1 == expectedEvents,
                    "Incorrect total event count");

            long expectedSum = 0;

            for (int j = 1; j <= config.jobs; j++) {
                expectedSum += expectedResult(j, config.seed);
            }

            require(resultSum == expectedSum,
                    "Incorrect total result sum");

            System.out.println("PASS");
            System.out.println("jobs=" + config.jobs);
            System.out.println("produced=" + enqueued.size());
            System.out.println("dequeued=" + dequeued.size());
            System.out.println("completed=" + completed.size());
            System.out.println("result_sum=" + resultSum);
            System.out.println("max_occupancy=" + maxOccupancy);
            System.out.println("consumers_stopped=" +
                               stoppedConsumers.size());
            System.out.println("events=" + expectedEvents);

        } catch (Exception e) {

            System.out.println(
                "FAIL " + location + ": " + e.getMessage()
            );

            System.exit(1);
        }
    }
}
