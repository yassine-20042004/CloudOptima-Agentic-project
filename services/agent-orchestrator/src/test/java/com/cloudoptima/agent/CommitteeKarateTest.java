package com.cloudoptima.agent;

import com.intuit.karate.Results;
import com.intuit.karate.Runner;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;
import org.springframework.test.context.support.DirtiesContextBeforeModesTestExecutionListener;
import org.springframework.test.context.support.DirtiesContextTestExecutionListener;
import org.springframework.test.context.transaction.TransactionalTestExecutionListener;
import org.springframework.test.context.web.ServletTestExecutionListener;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Executes all Karate BDD API test suites under {@code classpath:features}.
 *
 * <p>By default, runs against an isolated embedded Spring Boot instance on a random port
 * with Kafka, RabbitMQ, and Eureka disabled so CI and local runs require zero external brokers.
 * Pass {@code -Dkarate.baseUrl=http://localhost:8084} (or {@code :8080} for the API Gateway)
 * to target a live running instance instead.
 */
@TestExecutionListeners(
        listeners = {
                ServletTestExecutionListener.class,
                DirtiesContextBeforeModesTestExecutionListener.class,
                DependencyInjectionTestExecutionListener.class,
                DirtiesContextTestExecutionListener.class,
                TransactionalTestExecutionListener.class
        },
        mergeMode = TestExecutionListeners.MergeMode.REPLACE_DEFAULTS
)
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "eureka.client.enabled=false",
                "spring.cloud.discovery.enabled=false",
                "spring.kafka.listener.auto-startup=false",
                "spring.rabbitmq.listener.simple.auto-startup=false",
                "cloudoptima.kafka.enabled=false",
                "cloudoptima.rabbitmq.enabled=false",
                "management.health.rabbit.enabled=false"
        }
)
class CommitteeKarateTest {

    @LocalServerPort
    private int port;

    @Test
    void runAllKarateApiTests() {
        System.setProperty("agent.server.port", String.valueOf(port));
        Results results = Runner.path("classpath:features")
                .outputCucumberJson(true)
                .parallel(1);
        assertEquals(0, results.getFailCount(), results.getErrorMessages());
    }
}
