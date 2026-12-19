package cl.telemodem.jdbcservice2.domain.mpp;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.util.Arrays;
import java.util.List;

@Component
public class ConfigClusterRouter implements ClusterRouter {

    private final List<String> members;

    public ConfigClusterRouter(@Value("${cluster.members}") String membersProp) {
        this.members = Arrays.asList(membersProp.split(","));
    }

    @Override
    public String resolveTargetNode(String mvccRowId) {
        if (members.isEmpty()) {
            throw new IllegalStateException("No cluster members configured");
        }
        int hash = mvccRowId.hashCode();
        int index = (hash & 0x7fffffff) % members.size();
        return members.get(index); // ej: dev2-484ed21a...
    }

    public List<String> getMembers() {
        return members;
    }
}
