package cl.telemodem.jdbcservice2.domain.core;

import java.util.ArrayList;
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
        if (ctx == null || !ctx.isCollectStatistics()) {
            return action.call();
        }
        Long startTime = System.nanoTime();
        long beforeUsedMem = getUsedMemory();
        Object result = action.call();
        Long elapsedTimeMs = (System.nanoTime() - startTime);
        Long memoryUsed = getUsedMemory() - beforeUsedMem;
        Map<String,Object> map = new HashMap<>();
        map.put("QUERY_ID", ctx.getQueryId());
        map.put("CREATED_AT", startTime.toString());
        map.put("TYPE", typeName);
        map.put("METHOD", methodName);
        map.put("ELAPSED_NS", elapsedTimeMs.intValue());
        map.put("MEMORY_B", memoryUsed.intValue());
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
    	log.info("Flushing statistics...");
    	long cutoff = System.nanoTime() - TimeUnit.MINUTES.toNanos(1);
        statistics.removeIf(map -> {
            Object createdAt = map.get("CREATED_AT");
            if (createdAt instanceof Long ts) {
                return ts < cutoff;
            }
            try {
                long ts = Long.parseLong(createdAt.toString());
                return ts < cutoff;
            } catch (Exception e) {
                return false;
            }
        });
        log.info("End flushing statistics...");
    }
}
