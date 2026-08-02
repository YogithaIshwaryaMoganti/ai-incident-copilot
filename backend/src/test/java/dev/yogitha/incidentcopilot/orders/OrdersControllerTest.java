package dev.yogitha.incidentcopilot.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.yogitha.incidentcopilot.chaos.ChaosState;
import java.util.List;
import org.junit.jupiter.api.Test;

class OrdersControllerTest {

    @Test
    void listOrdersSucceedsWithNoChaos() throws InterruptedException {
        OrdersController controller = new OrdersController(new ChaosState());
        List<Order> orders = controller.listOrders();
        assertThat(orders).isNotEmpty();
    }

    @Test
    void errorRateOneAlwaysThrows() {
        ChaosState chaos = new ChaosState();
        chaos.setErrorRate(1.0);
        OrdersController controller = new OrdersController(chaos);
        assertThatThrownBy(controller::listOrders).isInstanceOf(OrdersServiceException.class);
    }

    @Test
    void latencyChaosActuallyDelaysResponse() throws InterruptedException {
        ChaosState chaos = new ChaosState();
        chaos.setExtraLatencyMs(50);
        OrdersController controller = new OrdersController(chaos);

        long start = System.nanoTime();
        controller.listOrders();
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;

        assertThat(elapsedMs).isGreaterThanOrEqualTo(50);
    }
}
