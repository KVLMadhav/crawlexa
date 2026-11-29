package com.signal;

public class Failure extends RuntimeException {
  public final String code;
  public final int status;
  public final boolean retryable;

  public Failure(String code, String message, int status, boolean retryable) {
    super(message);
    this.code = code;
    this.status = status;
    this.retryable = retryable;
  }

  public static Failure invalid(String message) {
    return new Failure("INVALID_REQUEST", message, 422, false);
  }

  public static Failure stopped() {
    return new Failure("LEASE_OR_CANCELLATION", "Audit stopped or ownership changed.", 409, false);
  }
}
