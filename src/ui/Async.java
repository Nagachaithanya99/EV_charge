package ui;

import javafx.concurrent.Task;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Runs blocking work (JDBC, file I/O) on a background thread pool using JavaFX Tasks so the
 * UI thread never freezes. Callbacks are delivered back on the JavaFX Application Thread.
 */
public final class Async {

    /** A unit of work that may throw checked exceptions (SQLException, custom exceptions...). */
    @FunctionalInterface
    public interface Work<T> {
        T call() throws Exception;
    }

    private static final ExecutorService POOL = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "db-worker");
        t.setDaemon(true);                 // never keeps the JVM alive after the window closes
        return t;
    });

    private Async() { }

    public static <T> void run(Work<T> work, Consumer<T> onSuccess, Consumer<Throwable> onError) {
        Task<T> task = new Task<>() {
            @Override protected T call() throws Exception { return work.call(); }
        };
        task.setOnSucceeded(e -> { if (onSuccess != null) onSuccess.accept(task.getValue()); });
        task.setOnFailed(e -> {
            Throwable t = task.getException();
            if (onError != null) onError.accept(t); else Fx.showThrowable(t);
        });
        POOL.submit(task);
    }

    /** Overload: failures are shown with the default error dialog. */
    public static <T> void run(Work<T> work, Consumer<T> onSuccess) {
        run(work, onSuccess, null);
    }
}
