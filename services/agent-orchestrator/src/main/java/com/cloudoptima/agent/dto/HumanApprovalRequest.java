package com.cloudoptima.agent.dto;

import jakarta.validation.constraints.NotBlank;

public class HumanApprovalRequest {
    @NotBlank
    private String approver;
    private String comment;

    public HumanApprovalRequest() {}

    public static Builder builder() { return new Builder(); }

    public String getApprover() { return approver; }
    public void setApprover(String approver) { this.approver = approver; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }

    public static final class Builder {
        private final HumanApprovalRequest instance = new HumanApprovalRequest();

        public Builder approver(String approver) { instance.setApprover(approver); return this; }
        public Builder comment(String comment) { instance.setComment(comment); return this; }
        public HumanApprovalRequest build() { return instance; }
    }
}
