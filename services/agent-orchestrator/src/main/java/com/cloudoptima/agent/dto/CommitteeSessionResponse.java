package com.cloudoptima.agent.dto;

import com.cloudoptima.agent.model.AgentDecisionSession;
import com.cloudoptima.agent.model.CommitteeDiscussionMessage;
import com.cloudoptima.agent.model.ImmutableAuditLog;

import java.util.List;

public class CommitteeSessionResponse {
    private AgentDecisionSession session;
    private List<CommitteeDiscussionMessage> discussion;
    private List<ImmutableAuditLog> auditTrail;

    public CommitteeSessionResponse() {}

    public static Builder builder() { return new Builder(); }

    public AgentDecisionSession getSession() { return session; }
    public void setSession(AgentDecisionSession session) { this.session = session; }
    public List<CommitteeDiscussionMessage> getDiscussion() { return discussion; }
    public void setDiscussion(List<CommitteeDiscussionMessage> discussion) { this.discussion = discussion; }
    public List<ImmutableAuditLog> getAuditTrail() { return auditTrail; }
    public void setAuditTrail(List<ImmutableAuditLog> auditTrail) { this.auditTrail = auditTrail; }

    public static final class Builder {
        private final CommitteeSessionResponse instance = new CommitteeSessionResponse();

        public Builder session(AgentDecisionSession session) { instance.setSession(session); return this; }
        public Builder discussion(List<CommitteeDiscussionMessage> discussion) { instance.setDiscussion(discussion); return this; }
        public Builder auditTrail(List<ImmutableAuditLog> auditTrail) { instance.setAuditTrail(auditTrail); return this; }
        public CommitteeSessionResponse build() { return instance; }
    }
}
