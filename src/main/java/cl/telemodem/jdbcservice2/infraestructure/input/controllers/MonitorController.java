package cl.telemodem.jdbcservice2.infraestructure.input.controllers;

import java.util.HashMap;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MonitorController {

    @GetMapping("/memory-usage")
    public Map<String, Object> getMemoryUsage() {
        Runtime runtime = Runtime.getRuntime();
        long totalMemory = runtime.totalMemory();     // memoria total asignada a la JVM
        long freeMemory = runtime.freeMemory();       // memoria libre dentro de la JVM
        long usedMemory = totalMemory - freeMemory;   // memoria usada
        long maxMemory = runtime.maxMemory();         // memoria máxima que la JVM puede usar
        Map<String, Object> memoryStats = new HashMap<>();
        memoryStats.put("usedMemoryMB", usedMemory / (1024 * 1024));
        memoryStats.put("freeMemoryMB", freeMemory / (1024 * 1024));
        memoryStats.put("totalMemoryMB", totalMemory / (1024 * 1024));
        memoryStats.put("maxMemoryMB", maxMemory / (1024 * 1024));
        return memoryStats;
    }
}