package io.ddd4j.quarkus.qlexpress.rule;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 规则变更事件（Quarkus CDI 事件）。
 *
 * @author <a href="https://github.com/partme-ai">PartMe.AI</a>
 * @since 3.3.x
 */
public final class RuleChangedEvent {

    private static final long serialVersionUID = 0L;

    private final String ruleId;

    private final String ruleCode;

    private final Operation operation;

    private final LocalDateTime occurredAt;

    /**
     * 变更操作类型。
     */
    public enum Operation {
        /**
         * CREATED 枚举常量。
         */
        CREATED,
        /**
         * UPDATED 枚举常量。
         */
        UPDATED,
        /**
         * DELETED 枚举常量。
         */
        DELETED,
        /**
         * ENABLED 枚举常量。
         */
        ENABLED,
        /**
         * DISABLED 枚举常量。
         */
        DISABLED
    }

    /**
     * 记录当前时刻发生的规则变更。
     *
     * @param rule 发生变更的规则
     * @param operation 变更类型
     * @return 包含规则标识与编码的事件
     */
    public static RuleChangedEvent of(RuleDefinition rule, Operation operation) {
        return new RuleChangedEvent(rule.getId(), rule.getCode(), operation, LocalDateTime.now());
    }

    /**
     * 按给定的变更时间构造事件，反序列化时保留原始时间。
     *
     * @param ruleId 规则标识
     * @param ruleCode 规则编码
     * @param operation 变更类型
     * @param occurredAt 变更发生时间
     */
    @JsonCreator
    public RuleChangedEvent(@JsonProperty("ruleId") String ruleId,
                            @JsonProperty("ruleCode") String ruleCode,
                            @JsonProperty("operation") Operation operation,
                            @JsonProperty("occurredAt") LocalDateTime occurredAt) {
        this.ruleId = ruleId;
        this.ruleCode = ruleCode;
        this.operation = operation;
        this.occurredAt = occurredAt;
    }

    /**
     * 获取变更所属的规则标识。
     *
     * @return 规则标识
     */
    @JsonProperty("ruleId")
    public String ruleId() {
        return ruleId;
    }

    /**
     * 获取变更时的规则编码。
     *
     * @return 规则编码
     */
    @JsonProperty("ruleCode")
    public String ruleCode() {
        return ruleCode;
    }

    /**
     * 获取触发事件的操作。
     *
     * @return 变更类型
     */
    @JsonProperty("operation")
    public Operation operation() {
        return operation;
    }

    /**
     * 获取原始变更时间。
     *
     * @return 变更发生时间
     */
    @JsonProperty("occurredAt")
    public LocalDateTime occurredAt() {
        return occurredAt;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (Objects.isNull(obj) || getClass() != obj.getClass()) {
            return false;
        }
        RuleChangedEvent other = (RuleChangedEvent) obj;
        return Objects.equals(this.ruleId, other.ruleId) && Objects.equals(this.ruleCode, other.ruleCode) && Objects.equals(this.operation, other.operation) && Objects.equals(this.occurredAt, other.occurredAt);
    }

    @Override
    public int hashCode() {
        int result = 0;
        result = 31 * result + Objects.hashCode(ruleId);
        result = 31 * result + Objects.hashCode(ruleCode);
        result = 31 * result + Objects.hashCode(operation);
        result = 31 * result + Objects.hashCode(occurredAt);
        return result;
    }

    @Override
    public String toString() {
        return "RuleChangedEvent[ruleId=" + ruleId + ", ruleCode=" + ruleCode + ", operation=" + operation + ", occurredAt=" + occurredAt + "]";
    }
}
