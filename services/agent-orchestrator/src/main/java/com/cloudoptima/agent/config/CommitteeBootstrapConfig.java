package com.cloudoptima.agent.config;

import com.cloudoptima.agent.model.FinOpsPolicy;
import com.cloudoptima.agent.repository.FinOpsPolicyRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CommitteeBootstrapConfig {

    private static final Logger log = LoggerFactory.getLogger(CommitteeBootstrapConfig.class);

    @Bean
    public CommandLineRunner seedDefaultFinOpsPolicies(FinOpsPolicyRepository policyRepository) {
        return args -> {
            if (policyRepository.count() == 0) {
                policyRepository.save(FinOpsPolicy.builder()
                        .policyName("prod-constitutional-guardrail")
                        .scopeTeam("*")
                        .scopeEnvironment("prod")
                        .maxBlastRadius(80.0)
                        .requireHumanApproval(true)
                        .autoSnapshotEnabled(true)
                        .yamlRule("allowDestructive: false\nrequireHumanApproval: true\nmaxBlastRadius: 80")
                        .active(true)
                        .build());

                policyRepository.save(FinOpsPolicy.builder()
                        .policyName("dev-autonomous-cleanup")
                        .scopeTeam("*")
                        .scopeEnvironment("dev")
                        .maxBlastRadius(90.0)
                        .requireHumanApproval(false)
                        .autoSnapshotEnabled(true)
                        .yamlRule("allowDestructive: true\nrequireHumanApproval: false\nmaxBlastRadius: 90")
                        .active(true)
                        .build());

                log.info("Seeded default FinOps constitutional policies for the Agentic Committee.");
            }
        };
    }
}
