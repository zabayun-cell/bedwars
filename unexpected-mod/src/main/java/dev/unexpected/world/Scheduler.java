package dev.unexpected.world;

import net.minecraft.server.MinecraftServer;
import java.util.ArrayList;
import java.util.List;

/** Tugas tertunda di thread server (memulihkan blok, lampu, dll.). */
public final class Scheduler {
    private record Task(long due, Runnable run) {
    }

    private static final List<Task> TASKS = new ArrayList<>();

    public static void after(MinecraftServer server, int ticks, Runnable run) {
        TASKS.add(new Task(server.getTickCount() + ticks, run));
    }

    public static void tick(MinecraftServer server) {
        List<Task> due = TASKS.stream().filter(t -> t.due <= server.getTickCount()).toList();
        TASKS.removeAll(due);
        due.forEach(t -> t.run.run());
    }

    /** Saat server berhenti: jalankan semua agar blok kembali utuh. */
    public static void flush() {
        List<Task> all = new ArrayList<>(TASKS);
        TASKS.clear();
        all.forEach(t -> t.run.run());
        TASKS.clear();
    }

    private Scheduler() {
    }
}
