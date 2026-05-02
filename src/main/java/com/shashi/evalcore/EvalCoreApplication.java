package com.shashi.evalcore;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Entry point for EvalCore — a campus hiring evaluation backend.
 * Async enabled to support non-blocking log dispatch.
 *
 * Author: Kota Shashidhar Reddy | Roll: RA2311003020804
 */
@SpringBootApplication
@EnableAsync
public class EvalCoreApplication {

    public static void main(String[] args) {
        SpringApplication.run(EvalCoreApplication.class, args);
    }
}
