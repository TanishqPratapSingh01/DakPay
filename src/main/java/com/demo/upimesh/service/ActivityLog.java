package com.demo.upimesh.service;

import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;

// Tiny in-memory log shown on the dashboard (newest first, max 80 lines)
@Service
public class ActivityLog {
    private final Deque<String> entries = new ConcurrentLinkedDeque<>();

    public void add(String message) {
        String line = LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")) + "  " + message;
        entries.addFirst(line);
        while (entries.size() > 80) {
            entries.removeLast();
        }
    }

    public List<String> recent() {
        return List.copyOf(entries);
    }
}
