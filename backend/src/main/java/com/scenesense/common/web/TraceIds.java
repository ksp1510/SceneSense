package com.scenesense.common.web;

import org.slf4j.MDC;

/** Access to the current request's correlation id. */
public final class TraceIds {

  public static final String MDC_KEY = "traceId";
  public static final String HEADER = "X-Request-Id";

  private TraceIds() {}

  public static String current() {
    return MDC.get(MDC_KEY);
  }
}
