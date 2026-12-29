Feature: FinOps Execution Modes, Policy Guardrails & Error Contracts

  Background:
    * url baseUrl

  Scenario: Autonomous low-risk remediation in dev executes automatically with snapshot
    Given path '/api/agent/committee/convene'
    And request
      """
      {
        "resourceId": "vol-0karate-dev-01",
        "provider": "AWS",
        "resourceType": "EBS_VOLUME",
        "team": "platform",
        "environment": "dev",
        "actualCost": 120.0,
        "expectedCost": 20.0,
        "estimatedMonthlySavings": 100.0,
        "cpuUtilization": 1.2,
        "anomalyType": "ORPHANED_VOLUME",
        "severity": "MEDIUM",
        "recommendedAction": "RESIZE_EBS_VOLUME",
        "situationDescription": "Unattached gp2 dev volume wasting $100/month",
        "executionMode": "AUTONOMOUS"
      }
      """
    When method post
    Then status 201
    And match response.session.status == 'EXECUTED'
    And match response.session.snapshotBackupId == '#notnull'
    And match response.session.committeeConsensus == '4/4_CONSENSUS_AUTONOMOUS_EXEC'
    And match response.discussion == '#[4]'

  Scenario: Destructive action in prod is vetoed by constitutional YAML policy
    Given path '/api/agent/committee/convene'
    And request
      """
      {
        "resourceId": "db-prod-karate-01",
        "provider": "AWS",
        "resourceType": "RDS_INSTANCE",
        "team": "payments",
        "environment": "prod",
        "actualCost": 2200.0,
        "expectedCost": 1400.0,
        "estimatedMonthlySavings": 800.0,
        "anomalyType": "OVERPROVISIONED_DB",
        "severity": "HIGH",
        "recommendedAction": "TERMINATE_DB_INSTANCE",
        "situationDescription": "Attempt destructive termination in production",
        "executionMode": "SUPERVISED"
      }
      """
    When method post
    Then status 201
    And match response.session.status == 'REJECTED_BY_POLICY'
    And match response.session.committeeConsensus == 'VETOED_BY_POLICY'
    And match response.discussion == '#[4]'

  Scenario: Simulation endpoint runs dry-run without executing changes
    Given path '/api/agent/simulate'
    And request
      """
      {
        "resourceId": "i-0karate-sim-01",
        "provider": "GCP",
        "resourceType": "COMPUTE_VM",
        "team": "data-eng",
        "environment": "staging",
        "anomalyType": "IDLE_VM",
        "anomalyScore": 0.91,
        "actualCost": 640.0,
        "expectedCost": 180.0,
        "estimatedMonthlySavings": 460.0,
        "recommendedAction": "RIGHTSIZE_N2_STANDARD_4",
        "severity": "HIGH"
      }
      """
    When method post
    Then status 200
    And match response.status == 'SIMULATED_DRY_RUN'
    And match response.simulationImpactSummary == '#notnull'
    And match response.committeeConsensus == '#regex .*CONSENSUS_SIMULATION'

  Scenario: Supervised proposal can be rejected by human operator
    Given path '/api/agent/propose'
    And request
      """
      {
        "resourceId": "i-0karate-reject-01",
        "provider": "AZURE",
        "resourceType": "VM",
        "team": "checkout",
        "environment": "staging",
        "recommendedAction": "RIGHTSIZE_VM",
        "actualCost": 500.0,
        "estimatedMonthlySavings": 200.0,
        "executionMode": "SUPERVISED"
      }
      """
    When method post
    Then status 201
    And match response.status == 'AWAITING_HUMAN_APPROVAL'
    * def corrId = response.correlationId

    Given path '/api/agent/sessions', corrId, 'reject'
    And request
      """
      {
        "approver": "secops@cloudoptima.io",
        "comment": "Hold until peak traffic event ends"
      }
      """
    When method post
    Then status 200
    And match response.status == 'REJECTED_BY_HUMAN'
    And match response.committeeConsensus == 'REJECTED_BY_HUMAN'
    And match response.approvedBy == 'secops@cloudoptima.io'

    Given path '/api/agent/sessions'
    When method get
    Then status 200
    And match response[*].correlationId contains corrId

  Scenario: Create, list, and delete custom FinOps YAML policy
    * def uniquePolicyName = 'karate-qa-policy-' + java.util.UUID.randomUUID()
    Given path '/api/agent/policies'
    And request
      """
      {
        "policyName": "#(uniquePolicyName)",
        "yamlRule": "maxBlastRadius: 35\nallowDestructive: false\nrequireHumanApproval: true",
        "scopeTeam": "qa-team",
        "scopeEnvironment": "qa",
        "maxBlastRadius": 35.0,
        "requireHumanApproval": true,
        "autoSnapshotEnabled": true
      }
      """
    When method post
    Then status 201
    And match response.policyName == uniquePolicyName
    * def policyId = response.id

    Given path '/api/agent/policies'
    When method get
    Then status 200
    And match response[*].policyName contains uniquePolicyName

    Given path '/api/agent/policies', policyId
    When method delete
    Then status 204

  Scenario: Missing session returns 404 and invalid committee payload returns 400
    Given path '/api/agent/committee/sessions/non-existent-karate-id'
    When method get
    Then status 404
    And match response.error == 'SESSION_NOT_FOUND'

    Given path '/api/agent/committee/convene'
    And request {}
    When method post
    Then status 400
    And match response.error == 'VALIDATION_ERROR'
