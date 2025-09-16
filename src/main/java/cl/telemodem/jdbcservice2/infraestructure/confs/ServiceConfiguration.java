package cl.telemodem.jdbcservice2.infraestructure.confs;

import java.util.Arrays;
import java.util.List;

import org.kie.api.KieServices;
import org.kie.api.builder.KieFileSystem;
import org.kie.api.builder.KieBuilder;
import org.kie.api.builder.KieRepository;
import org.kie.api.runtime.KieContainer;
import org.kie.api.runtime.KieSession;
import org.kie.internal.io.ResourceFactory;
import org.kie.api.builder.ReleaseId;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.converter.ByteArrayMessageConverter;
import org.springframework.messaging.converter.MessageConverter;

@Configuration
public class ServiceConfiguration {
	@Autowired
	private ApplicationEventPublisher eventPublisher;
    private final KieServices kieServices = KieServices.Factory.get();
    @Bean
	public ApplicationEventPublisher eventPublisher() {
		return eventPublisher;
	}
    private KieFileSystem getKieFileSystem() {
        KieFileSystem kieFileSystem = kieServices.newKieFileSystem();
        List<String> rules = Arrays.asList(
        		"rules/wal-evaluators.drl",
        		"rules/query-evaluators.drl"
                
        );
        for (String rule : rules) {
            kieFileSystem.write(ResourceFactory.newClassPathResource(rule));
        }
        return kieFileSystem;
    }

    @Bean
    public KieContainer kieContainer() {
        KieFileSystem kfs = getKieFileSystem();
        KieBuilder kieBuilder = kieServices.newKieBuilder(kfs);
        kieBuilder.buildAll();

        KieRepository kieRepository = kieServices.getRepository();
        ReleaseId releaseId = kieRepository.getDefaultReleaseId();
        return kieServices.newKieContainer(releaseId);
    }

    @Bean
    public KieSession kieSession() {
        return kieContainer().newKieSession();
    }
    
    @Bean
    public MessageConverter messageConverter() {
        return new ByteArrayMessageConverter();
    }
}
