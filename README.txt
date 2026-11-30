cd ~/Desktop/Project2

cat > README.txt <<'EOF'
CSC 4320 - OPERATING SYSTEMS
PROJECT 2: CONCURRENT JOB PROCESSING

Student: Sumit Dahiya
Personal Seed: 7

1. DEVELOPMENT ENVIRONMENT

Operating System: macOS 15.8.3
Architecture: x86_64
Java Version: OpenJDK 21.0.13.1
Editor: Visual Studio Code

2. PROJECT STRUCTURE

src/       Java implementation files
checker/   Independent trace checker
config/    Configuration and invalid input files
traces/    Execution traces and test results
evidence/  Design, debugging and execution evidence

3. BUILD INSTRUCTIONS

Run the following commands from the project directory:

mkdir -p build
javac -d build src/*.java checker/*.java

No external libraries are required.

4. SMOKE TEST AND RACE EXPERIMENT

java -cp build SmokeTest
java -cp build RaceExperiment

The forced race produces a final counter of 1.
The repaired race produces a final counter of 2.

5. CONDITION VARIABLE MODE

java -cp build JobProcessor cv config/public.txt /tmp/cv.csv

6. SEMAPHORE MODE

java -cp build JobProcessor sem config/public.txt /tmp/sem.csv

7. TRACE VERIFICATION

java -cp build TraceChecker config/public.txt /tmp/cv.csv

java -cp build TraceChecker config/public.txt /tmp/sem.csv

Both public tests should report PASS with:

jobs=6
produced=6
dequeued=6
completed=6
result_sum=3852
max_occupancy=2
consumers_stopped=2
events=22

8. ADDITIONAL TESTS

Configuration files are available for tiny buffers,
zero jobs, fewer jobs than consumers, personal
configuration and stress testing.

To run the personal configuration:

java -cp build JobProcessor cv config/personal.txt /tmp/personal.csv

java -cp build TraceChecker config/personal.txt /tmp/personal.csv

To test invalid configuration handling:

java -cp build JobProcessor cv config/invalid/zero_capacity.txt /tmp/invalid.csv

To test corrupted trace detection:

java -cp build TraceChecker config/public.txt traces/corrupted/duplicate_enq/events.csv

java -cp build TraceChecker config/public.txt traces/corrupted/wrong_result/events.csv

9. TEST RESULTS

20 valid executions passed trace verification.
8 invalid configuration tests were correctly rejected.
2 corrupted traces were correctly rejected.

Saved execution results are located in:

traces/cv/
traces/sem/
traces/invalid/
traces/corrupted/

10. INTERRUPTION POLICY

If a worker is interrupted, the program restores
the interrupted status, prints an error message
and terminates with a nonzero exit status.

11. LIMITATIONS

Thread scheduling may produce different valid
event sequences and execution times between runs.

FIFO ordering applies to job removal rather than
job completion.

Execution traces are stored in memory before
being written to the output CSV file.

Successful testing provides evidence of correctness
but does not prove correctness for every possible
thread interleaving.
EOF

cat README.txt

git add README.txt
git commit -m "Add project README"