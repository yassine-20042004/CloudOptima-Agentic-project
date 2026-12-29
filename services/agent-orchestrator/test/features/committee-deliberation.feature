Feature: FinOps Committee Deliberation & Human-in-the-Loop Workflow

  Background:
    * url baseUrl

  Scenario: Actuator health is UP and default FinOps policies are seeded
    Given path '/actuator/health'
    When method get
    Then status 200
    And match response.status == 'UP'

    Given path '/api/agent/policies'
    When method get
    Then status 200
    And match response == '#[_ >= 2]'
    And match response[*].policyName contains 'prod-constitutional-guardrail'
    And match response[*].policyName contains 'dev-autonomous-cleanup'

  Scenario: Convene demo committee, append participant comment, approve, and verify audit hash chain
    # 1. Trigger demo cost-committee deliberation
    Given path '/api/agent/committee/demo'
    When method post
    Then status 201
    And match response.session.correlationId == '#string'
    And match response.session.resourceId == 'i-0gpu9918aa3300112'
    And match response.session.status == 'AWAITING_HUMAN_APPROVAL'
    And match response.session.committeeConsensus == '4/4_CONDITIONAL_AWAITING_HITL'
    And match response.discussion == '#[4]'
    And match response.discussion[0].speakerAgent == 'TELEMETRY_AGENT'
    And match response.discussion[1].speakerAgent == 'ANALYSIS_AGENT'
    And match response.discussion[2].speakerAgent == 'POLICY_GOVERNANCE_AGENT'
    And match response.discussion[3].speakerAgent == 'EXECUTION_AGENT'
    And match response.auditTrail == '#[_ >= 2]'

    * def corrId = response.session.correlationId

    # 2. Add a FinOps committee participant comment (Round 5)
    Given path '/api/agent/committee/sessions', corrId, 'comment'
    And request
      """
      {
        "author": "karate-finops-lead",
        "roleTitle": "FinOps Committee Reviewer",
        "argument": "Confirmed staging GPU cluster has <5% utilization across the last 72h.",
        "stance": "APPROVE_WITH_CONDITIONS",
        "proposedCondition": "Take pre-downsize AMI snapshot before resizing"
      }
      """
    When method post
    Then status 201
    And match response.correlationId == corrId
    And match response.roundNumber == 5
    And match response.speakerAgent == 'karate-finops-lead'
    And match response.stance == 'APPROVE_WITH_CONDITIONS'

    # 3. Approve and execute with Safeguard snapshot (Round 6)
    Given path '/api/agent/sessions', corrId, 'approve'
    And request
      """
      {
        "approver": "yassine.finops@cloudoptima.io",
        "comment": "Approved via Karate automated committee test"
      }
      """
    When method post
    Then status 200
    And match response.correlationId == corrId
    And match response.status == 'EXECUTED'
    And match response.approvedBy == 'yassine.finops@cloudoptima.io'
    And match response.snapshotBackupId == '#notnull'
    And match response.committeeConsensus == 'HUMAN_APPROVED_AND_EXECUTED'

    # 4. Double-approval must be rejected with 409 CONFLICT
    Given path '/api/agent/sessions', corrId, 'approve'
    And request { approver: 'duplicate-approver', comment: 'Should fail' }
    When method post
    Then status 409
    And match response.error == 'INVALID_SESSION_STATE'

    # 5. Fetch full committee session & discussion endpoints
    Given path '/api/agent/committee/sessions', corrId
    When method get
    Then status 200
    And match response.session.status == 'EXECUTED'
    And match response.discussion == '#[6]'
    And match response.discussion[5].speakerAgent == 'HUMAN_IN_THE_LOOP'

    Given path '/api/agent/committee/sessions', corrId, 'discussion'
    When method get
    Then status 200
    And match response == '#[6]'

    # 6. Verify immutable audit log SHA-256 hash chaining
    Given path '/api/agent/audit-logs'
    When method get
    Then status 200
    And match response == '#[_ >= 3]'
    * def logs = response
    * def chainValid =
      """
      function(entries) {
        for (var i = 1; i < entries.length; i++) {
          if (!entries[i].entryHash) return false;
          if (entries[i].previousHash !== entries[i - 1].entryHash) return false;
        }
        return true;
      }
      """
    * assert chainValid(logs) == true
