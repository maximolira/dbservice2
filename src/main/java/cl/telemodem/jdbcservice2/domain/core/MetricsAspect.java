package cl.telemodem.jdbcservice2.domain.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import lombok.Getter;
import lombok.extern.log4j.Log4j2;

@Aspect
@Component
@Log4j2
public class MetricsAspect {
	
	@Getter
	private List<Map<String,Object>> statistics = new ArrayList<>();
	
    @Around("execution(* cl.telemodem.jdbcservice2..*(..))")
    public Object logExecutionTimeAndMemory(ProceedingJoinPoint pjp) throws Throwable {
        QueryContextDTO ctx = QueryContextConfiguration.getQuery();
        if (ctx == null || !ctx.isCollectStatistics()) {
            return pjp.proceed();
        }
        Long startTime = System.nanoTime();
        long beforeUsedMem = getUsedMemory();
        Object result = pjp.proceed();
        Long elapsedTimeMs = (System.nanoTime() - startTime) / 1_000_000;
        Long memoryUsed = getUsedMemory() - beforeUsedMem;
        log.info("SQL [{}] -> Method {}.{} executed in {} ms, memory delta: {} KB",
                ctx.getQuery(),
                pjp.getSignature().getDeclaringTypeName(),
                pjp.getSignature().getName(),
                elapsedTimeMs,
                memoryUsed / 1024);
        Map<String,Object> map = new HashMap<>();
        map.put("QUERY_ID", ctx.getQueryId());
        map.put("CREATED_AT", startTime.toString());
        map.put("TYPE", pjp.getSignature().getDeclaringTypeName());
        map.put("METHOD", pjp.getSignature().getName());
        map.put("ELAPSED_MS", elapsedTimeMs.intValue());
        map.put("MEMORY_B", memoryUsed.intValue());
        this.statistics.add(map);
        return result;
    }

    public long getUsedMemory() {
        Runtime runtime = Runtime.getRuntime();
        return runtime.totalMemory() - runtime.freeMemory();
    }
}
