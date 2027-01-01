package com.careerform.quality.exception;

/** 검토 API가 요청을 받지 않는 까닭. 컨트롤러가 까닭에 맞는 HTTP 상태로 옮긴다. */
public final class ReviewException extends RuntimeException {

    private final Reason reason;

    public ReviewException(Reason reason) {
        super("Review request rejected: " + reason);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }

    public enum Reason {
        /** 정책 사본을 아직 한 번도 올리지 못했다. */
        NOT_LOADED(503),
        /** 검토를 기다리는 장이 없다. */
        NO_SHEET(404),
        /** 장을 연 뒤 내용이 달라졌다. 다시 열어야 한다. */
        SHEET_CHANGED(409),
        /** 장에 없는 칸이거나 체크할 수 없는 칸을 빼 달라고 했다. */
        UNKNOWN_FIELD(400),
        /** 삭제가 정책이나 관측을 보관하지 못했다. 다시 보내면 남은 쪽을 보관한다. */
        NOT_ARCHIVED(503);

        private final int status;

        Reason(int status) {
            this.status = status;
        }

        public int status() {
            return status;
        }
    }
}
