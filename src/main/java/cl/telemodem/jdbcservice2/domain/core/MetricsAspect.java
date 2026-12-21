package cl.telemodem.jdbcservice2.domain.core;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import lombok.Getter;
import lombok.extern.log4j.Log4j2;

@Aspect
@Component
@Log4j2
public class MetricsAspect {
	
	@Getter
	private List<Map<String,Object>> statistics = new CopyOnWriteArrayList<>();
	
    @Around("execution(* cl.telemodem.jdbcservice2..*(..))")
    public Object logExecutionTimeAndMemory(ProceedingJoinPoint pjp) throws Throwable {
        return executeWithMetrics(() -> {
						try {
							return pjp.proceed();
						} catch (Throwable e) {
							// TODO Auto-generated catch block
							e.printStackTrace();
						}
						return null;
					}, 
                    pjp.getSignature().getDeclaringTypeName(), 
                    pjp.getSignature().getName());
    }

    /** Versión central, puede tirar Throwable (para AOP) */
    private Object executeWithMetrics(Callable<Object> action, String typeName, String methodName) throws Throwable {
        QueryContextDTO ctx = QueryContextConfiguration.getQuery();
        if (ctx == null || !ctx.getCollectStatistics()) {
            return action.call();
        }
        long startTimeNs = System.nanoTime();
        long createdAtMs = System.currentTimeMillis();
        String createdAtIso = Instant.ofEpochMilli(createdAtMs).toString();
        long beforeUsedMem = getUsedMemory();
        Object result = action.call();
        long elapsedNs = System.nanoTime() - startTimeNs;
        long memoryUsed = getUsedMemory() - beforeUsedMem;
        Map<String,Object> map = new HashMap<>();
        map.put("QUERY_ID", ctx.getQueryId());
        map.put("CREATED_AT", createdAtIso);
        map.put("CREATED_AT_MS", createdAtMs);
        map.put("TYPE", typeName);
        map.put("METHOD", methodName);
        map.put("ELAPSED_NS", elapsedNs);
        map.put("MEMORY_B", memoryUsed);
        this.statistics.add(map);
        return result;
    }

    /** Versión manual que atrapa Throwable y lo envuelve en RuntimeException */
    @SuppressWarnings("unchecked")
	public <T> T runWithMetrics(Supplier<T> action, String typeName, String methodName) {
        try {
            return (T) executeWithMetrics(() -> action.get(), typeName, methodName);
        } catch (Throwable e) {
            throw new RuntimeException("Error ejecutando con métricas", e);
        }
    }

    public void runWithMetrics(Runnable action, String typeName, String methodName) {
        runWithMetrics(() -> {
            action.run();
            return null;
        }, typeName, methodName);
    }

    public long getUsedMemory() {
        Runtime runtime = Runtime.getRuntime();
        return runtime.totalMemory() - runtime.freeMemory();
    }


    @Scheduled(fixedDelay = 60000) // cada 60s después de terminar la tarea anterior
    public void clearStatistics() {
    	log.debug("Flushing statistics...");
    	long cutoffMs = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(1);
        statistics.removeIf(map -> {
            Object createdAtMs = map.get("CREATED_AT_MS");
            if (createdAtMs instanceof Long ts) {
                return ts < cutoffMs;
            }
            Object createdAt = map.get("CREATED_AT");
            if (createdAt != null) {
                try {
                    return Instant.parse(createdAt.toString()).toEpochMilli() < cutoffMs;
                } catch (Exception e) {
                    return false;
                }
            }
            return false;
        });
        log.debug("End flushing statistics...");
    }
}
