package cl.telemodem.jdbcservice2.infraestructure.confs;


import com.hazelcast.config.Config;
import com.hazelcast.config.JoinConfig;
import com.hazelcast.config.NetworkConfig;
import com.hazelcast.config.TcpIpConfig;
import com.hazelcast.core.HazelcastInstance;
import com.hazelcast.core.Hazelcast;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class HazelcastConfig {

    @Bean
    public HazelcastInstance hazelcastInstance() {
        Config config = new Config();
        config.setClusterName("jdbcservice2-cluster");
        NetworkConfig network = config.getNetworkConfig();
        JoinConfig join = network.getJoin();        
        TcpIpConfig tcpIpConfig = join.getTcpIpConfig();
        tcpIpConfig.setEnabled(true);
        tcpIpConfig.addMember("localhost:64999");
        
        config.getNetworkConfig().setPort(64999);
        return Hazelcast.newHazelcastInstance(config);
    }
}
