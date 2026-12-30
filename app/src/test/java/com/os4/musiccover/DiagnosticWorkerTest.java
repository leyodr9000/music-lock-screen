package com.os4.musiccover;

import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import static org.junit.Assert.*;

public class DiagnosticWorkerTest {
    @Test public void noResidentThreadAndNextEventRestartsWorker() throws Exception {
        ThreadPoolExecutor worker = (ThreadPoolExecutor) Gen.diagnosticWorker("MLS-test");
        try {
            assertEquals(0, worker.getCorePoolSize());
            assertEquals(1, worker.getMaximumPoolSize());
            assertEquals(30, worker.getKeepAliveTime(TimeUnit.SECONDS));
            assertEquals(0, worker.getPoolSize());
            worker.setKeepAliveTime(30, TimeUnit.MILLISECONDS);
            Thread first = worker.submit(Thread::currentThread).get(3, TimeUnit.SECONDS);
            first.join(3000);
            assertFalse(first.isAlive());
            Thread second = worker.submit(Thread::currentThread).get(3, TimeUnit.SECONDS);
            assertNotSame(first, second);
            assertTrue(second.isDaemon());
            assertEquals(Thread.MIN_PRIORITY, second.getPriority());
        } finally {
            worker.shutdownNow();
        }
    }
}
