package cl.telemodem.jdbcservice2.domain.core;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import cl.telemodem.jdbcservice2.domain.model.QueryContextDTO;
import lombok.extern.log4j.Log4j2;

@Aspect
@Component
@Log4j2
public class MetricsAspect {

    @Around("execution(* cl.telemodem.jdbcservice2..*(..))")
    public Object logExecutionTimeAndMemory(ProceedingJoinPoint pjp) throws Throwable {
        QueryContextDTO ctx = QueryContextConfiguration.getQuery();

        if (ctx == null || !ctx.isCollectStatistics()) {
            return pjp.proceed();
        }

        long startTime = System.nanoTime();
        long beforeUsedMem = getUsedMemory();

        Object result = pjp.proceed();

        long elapsedTimeMs = (System.nanoTime() - startTime) / 1_000_000;
        long memoryUsed = getUsedMemory() - beforeUsedMem;

        log.info("SQL [{}] -> Method {}.{} executed in {} ms, memory delta: {} KB",
                ctx.getQuery(),
                pjp.getSignature().getDeclaringTypeName(),
                pjp.getSignature().getName(),
                elapsedTimeMs,
                memoryUsed / 1024);

        return result;
    }

    private long getUsedMemory() {
        Runtime runtime = Runtime.getRuntime();
        return runtime.totalMemory() - runtime.freeMemory();
    }
}
