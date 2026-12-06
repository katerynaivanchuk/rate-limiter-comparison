package com.example.ratelimiter.benchmark;

import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.RunnerException;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.OptionsBuilder;

public class ClientCountExperiment {

    public static void main(String[] args) throws RunnerException {
       /* Options opt = new OptionsBuilder()
                .include(LimiterBenchmark.class.getSimpleName() + ".singleThread")
                .param("algorithm", "fixed-window")
                .param("version", "per-client-lock", "global-lock")
                .param("clientsNum", "1", "10", "100", "1000", "10000")
                .warmupIterations(3)
                .measurementIterations(5)
                .forks(1)
                .build();
        new Runner(opt).run(); */
        for (int threads : new int[]{1, 2, 4, 8}) {
            Options opt = new OptionsBuilder()
                    .include(LimiterBenchmark.class.getSimpleName() + ".singleThread")
                    .param("algorithm", "fixed-window")
                    .param("version", "plain", "per-client-lock")
                    .param("clientsNum", "1")
                    .threads(threads)
                    .warmupIterations(3)
                    .measurementIterations(5)
                    .forks(1)
                    .build();
            new Runner(opt).run();
        }
    }
}