package com.loopai.model;

import java.time.OffsetDateTime;

public record LearningSession(long id, String userId, String userName, long topicId,
                              String topicName, String title, OffsetDateTime startedAt, Status status) {
    public enum Status {
        IN_PROGRESS("in_progress", "진행 중"), COMPLETED("completed", "완료"), STOPPED("stopped", "중단");
        private final String code;
        private final String label;
        Status(String code, String label) { this.code=code; this.label=label; }
        public String code() { return code; }
        public String toString() { return label; }
        public static Status fromCode(String code) {
            for(Status status:values()) if(status.code.equals(code)) return status;
            throw new IllegalArgumentException("알 수 없는 학습 상태입니다.");
        }
    }
}
