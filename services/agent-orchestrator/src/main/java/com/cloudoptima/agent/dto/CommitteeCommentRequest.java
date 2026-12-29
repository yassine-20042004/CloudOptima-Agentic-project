package com.cloudoptima.agent.dto;

import com.cloudoptima.agent.model.VoteType;
import jakarta.validation.constraints.NotBlank;

public class CommitteeCommentRequest {
    @NotBlank
    private String author;
    private String roleTitle;
    @NotBlank
    private String argument;
    private VoteType stance;
    private String proposedCondition;

    public CommitteeCommentRequest() {}

    public static Builder builder() { return new Builder(); }

    public String getAuthor() { return author; }
    public void setAuthor(String author) { this.author = author; }
    public String getRoleTitle() { return roleTitle; }
    public void setRoleTitle(String roleTitle) { this.roleTitle = roleTitle; }
    public String getArgument() { return argument; }
    public void setArgument(String argument) { this.argument = argument; }
    public VoteType getStance() { return stance; }
    public void setStance(VoteType stance) { this.stance = stance; }
    public String getProposedCondition() { return proposedCondition; }
    public void setProposedCondition(String proposedCondition) { this.proposedCondition = proposedCondition; }

    public static final class Builder {
        private final CommitteeCommentRequest instance = new CommitteeCommentRequest();

        public Builder author(String author) { instance.setAuthor(author); return this; }
        public Builder roleTitle(String roleTitle) { instance.setRoleTitle(roleTitle); return this; }
        public Builder argument(String argument) { instance.setArgument(argument); return this; }
        public Builder stance(VoteType stance) { instance.setStance(stance); return this; }
        public Builder proposedCondition(String proposedCondition) { instance.setProposedCondition(proposedCondition); return this; }
        public CommitteeCommentRequest build() { return instance; }
    }
}
