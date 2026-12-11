package com.ai.kb.shared.infrastructure;

import com.ai.kb.shared.domain.BusinessConstants;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class MdcTaskDecoratorTest {

    @Test
    void copiesMdcIntoWorkerAndRestoresWorkerContext() throws Exception {
        MdcTaskDecorator decorator = new MdcTaskDecorator();
        MDC.put(BusinessConstants.MDC_TRACE_ID, "trace-abc");
        AtomicReference<String> seen = new AtomicReference<>();

        Runnable task = decorator.decorate(() -> seen.set(MDC.get(BusinessConstants.MDC_TRACE_ID)));
        Thread worker = new Thread(() -> {
            MDC.put(BusinessConstants.MDC_TRACE_ID, "worker-original");
            task.run();
            assertEquals("worker-original", MDC.get(BusinessConstants.MDC_TRACE_ID));
        });
        worker.start();
        worker.join();

        assertEquals("trace-abc", seen.get());
        assertEquals("trace-abc", MDC.get(BusinessConstants.MDC_TRACE_ID));
        MDC.clear();
    }

    @Test
    void clearsMdcWhenCallerHasNoContext() throws Exception {
        MdcTaskDecorator decorator = new MdcTaskDecorator();
        MDC.clear();
        AtomicReference<String> seen = new AtomicReference<>("unset");

        Thread worker = new Thread(decorator.decorate(() -> seen.set(MDC.get(BusinessConstants.MDC_TRACE_ID))));
        worker.start();
        worker.join();

        assertNull(seen.get());
    }
}
