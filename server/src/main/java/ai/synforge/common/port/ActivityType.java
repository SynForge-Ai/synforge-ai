package ai.synforge.common.port;

import com.fasterxml.jackson.annotation.JsonValue;

/** Event types of {@code contracts/events/activity.schema.json}, which also defines each payload. */
public enum ActivityType {
    STAGE_CHANGED("stage.changed"),
    STEP_SUMMARY("step.summary"),
    FILE_CHANGED("file.changed"),
    COMMAND_STARTED("command.started"),
    COMMAND_OUTPUT("command.output"),
    CHECK_COMPLETED("check.completed"),
    HANDOFF_CREATED("handoff.created"),
    FINDING_RAISED("finding.raised"),
    PERMISSION_REQUESTED("permission.requested"),
    BUDGET_WARNING("budget.warning"),
    TASK_STATE_CHANGED("task.state_changed"),
    CONTRACT_READY("contract.ready"),
    PASSPORT_ISSUED("passport.issued"),
    REVIEW_DECIDED("review.decided"),
    NOTIFICATION_CREATED("notification.created"),
    EMPLOYEE_STATUS_CHANGED("employee.status_changed");

    private final String value;

    ActivityType(String value) {
        this.value = value;
    }

    @JsonValue
    public String value() {
        return value;
    }
}
