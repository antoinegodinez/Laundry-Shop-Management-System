package com.lsms.notifications;

/** Our own result of an EmailJS call, mapped from the HTTP response. */
public record EmailResult(Status status, Integer providerStatusCode, String reason, String message) {
    public enum Status { SENT, FAILED, NOT_REQUESTED }

    public static EmailResult notRequested() {
        return new EmailResult(Status.NOT_REQUESTED, null, null, null);
    }
}
