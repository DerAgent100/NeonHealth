package android.os;

import java.util.concurrent.*;
import java.util.Map;

public final class Handler {
    private static final ScheduledExecutorService queue = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "NeonHealth-Band");
        thread.setDaemon(true);
        return thread;
    });
    private final Map<Runnable,Future<?>> tasks = new ConcurrentHashMap<>();
    public Handler(Looper looper) {}
    public void post(Runnable r) { queue.execute(r); }
    public synchronized void postDelayed(Runnable r, long delay) {
        removeCallbacks(r);
        tasks.put(r, queue.schedule(() -> {
            synchronized (this) { tasks.remove(r); }
            r.run();
        }, delay, TimeUnit.MILLISECONDS));
    }
    public synchronized void removeCallbacks(Runnable r) {
        Future<?> task = tasks.remove(r);
        if (task != null) task.cancel(false);
    }
}
