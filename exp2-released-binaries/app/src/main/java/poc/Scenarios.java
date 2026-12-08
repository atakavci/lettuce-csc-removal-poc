package poc;

import java.util.ArrayList;
import java.util.List;

/** Registry of all scenarios, in execution order. */
public final class Scenarios {

    /** One named usage of Spring Data Redis with Lettuce. */
    public record Scenario(String id, String description, Check.Body body) {
    }

    public static final List<Scenario> ALL = new ArrayList<>();

    public static void add(String id, String description, Check.Body body) {
        ALL.add(new Scenario(id, description, body));
    }

    static void registerAll() {
        ConnectionScenarios.register();
        OperationScenarios.register();
        MessagingScenarios.register();
        ReactiveScenarios.register();
        TopologyScenarios.register();
        ClusterScenarios.register();
        SpringScenarios.register();
    }

    private Scenarios() {
    }

}
