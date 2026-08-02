package dev.yogitha.incidentcopilot.orders;

import dev.yogitha.incidentcopilot.chaos.ChaosState;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.web.bind.annotation.*;

/**
 * A small real business endpoint. Every request genuinely passes through
 * whatever chaos is currently injected (real Thread.sleep for latency, a real
 * thrown exception at the configured rate) — Spring Boot's Actuator/Micrometer
 * auto-instrumentation records real timings/status codes for this endpoint via
 * the {@code http.server.requests} metric, which the monitor reads.
 */
@RestController
@RequestMapping("/api/orders")
public class OrdersController {

    private static final String[] ITEMS = {"Widget", "Gadget", "Gizmo", "Doohickey"};
    private final AtomicLong nextId = new AtomicLong(1);
    private final ChaosState chaosState;

    public OrdersController(ChaosState chaosState) {
        this.chaosState = chaosState;
    }

    @GetMapping
    public List<Order> listOrders() throws InterruptedException {
        applyChaos();
        int count = ThreadLocalRandom.current().nextInt(1, 4);
        return java.util.stream.IntStream.range(0, count).mapToObj(this::randomOrder).toList();
    }

    @PostMapping
    public Order createOrder() throws InterruptedException {
        applyChaos();
        return randomOrder(0);
    }

    private Order randomOrder(int ignored) {
        var random = ThreadLocalRandom.current();
        String item = ITEMS[random.nextInt(ITEMS.length)];
        int quantity = random.nextInt(1, 5);
        return new Order(nextId.getAndIncrement(), item, quantity, quantity * random.nextDouble(5, 50));
    }

    private void applyChaos() throws InterruptedException {
        int extraLatency = chaosState.getExtraLatencyMs();
        if (extraLatency > 0) {
            Thread.sleep(extraLatency);
        }
        if (ThreadLocalRandom.current().nextDouble() < chaosState.getErrorRate()) {
            throw new OrdersServiceException("Simulated downstream dependency failure");
        }
    }
}
