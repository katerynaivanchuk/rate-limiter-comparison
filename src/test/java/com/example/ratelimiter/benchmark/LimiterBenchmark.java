package com.example.ratelimiter.benchmark;

import com.example.ratelimiter.algorithm.*;
import org.openjdk.jmh.annotations.*;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.RunnerException;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.OptionsBuilder;

import java.util.concurrent.TimeUnit;

@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
@Warmup(iterations = 5, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 10, time = 1)
@Fork(2)
public class LimiterBenchmark {
    @Param({"fixed-window", "sliding-window", "token-bucket"})
    String algorithm;

    @Param({"plain", "per-client-lock", "global-lock"})
    String version;

    @Param({"1","1000"})
    int clientsNum;

    private RateLimiter rateLimiter;
    private String[] names;

    @State(Scope.Thread)
    public static class ThreadState {
        long step = 0;
    }

    @Setup
    public void setup() {

        rateLimiter = LimiterFactory.createRateLimiter(algorithm, version);

        names = new String[clientsNum];
        for(int i = 0; i < clientsNum; i++) {
            names[i] = "client-" + i;
        }

    }

    @Benchmark
    @Threads(1)
    public RateLimitDecision singleThread(ThreadState state) {
        return rateLimiter.checkRequest(names[(int) (state.step++ % clientsNum)], state.step);
    }

    @Benchmark
    @Threads(8)
    public RateLimitDecision eightThreads(ThreadState state) {
        return rateLimiter.checkRequest(names[(int) (state.step++ % clientsNum)], state.step);
    }

    public static void main(String[] args) throws RunnerException {
        Options opt = new OptionsBuilder()
                .include(LimiterBenchmark.class.getSimpleName())
                .build();
        new Runner(opt).run();
    }
}
