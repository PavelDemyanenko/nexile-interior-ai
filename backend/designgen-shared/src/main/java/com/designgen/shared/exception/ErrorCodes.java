package com.designgen.shared.exception;

public final class ErrorCodes {

  // Domain errors (1000-1999)
  public static final String PRESET_NOT_FOUND = "PRESET_1001";
  public static final String TASK_NOT_FOUND = "TASK_1002";
  public static final String PRODUCT_NOT_FOUND = "PRODUCT_1003";
  public static final String ORDER_NOT_FOUND = "ORDER_1004";
  public static final String USER_NOT_FOUND = "USER_1005";
  public static final String ACCOUNT_REQUIRED = "USER_1006";

  // Validation errors (2000-2999)
  public static final String INVALID_INPUT = "VALID_2001";
  public static final String INVALID_IMAGE = "VALID_2002";
  public static final String INVALID_PRESET = "VALID_2003";
  public static final String MISSING_REQUIRED_FIELD = "VALID_2004";

  // Processing errors (3000-3999)
  public static final String IMAGE_PROCESSING_FAILED = "PROC_3001";
  public static final String LLM_ERROR = "PROC_3002";
  public static final String SEGMENTATION_FAILED = "PROC_3003";
  public static final String INPAINTING_FAILED = "PROC_3004";
  public static final String GENERATION_FAILED = "PROC_3005";
  public static final String QUOTA_EXCEEDED = "PROC_3006";
  public static final String RESOLUTION_NOT_ALLOWED = "PROC_3007";
  public static final String INSUFFICIENT_CREDITS = "PROC_3008";
  public static final String FEATURE_DISABLED = "PROC_3009";
  public static final String MANUAL_GENERATION_ALREADY_USED = "PROC_3010";
  public static final String MANUAL_TASK_ALREADY_RESOLVED = "PROC_3011";
  /** Daily cap on free manual generations (or the per-device limit) reached. */
  public static final String FREE_GENERATION_LIMIT_REACHED = "PROC_3012";

  // Infrastructure errors (4000-4999)
  public static final String DATABASE_ERROR = "INFRA_4001";
  public static final String QUEUE_ERROR = "INFRA_4002";
  public static final String STORAGE_ERROR = "INFRA_4003";
  public static final String CACHE_ERROR = "INFRA_4004";

  // Security errors (5000-5999)
  public static final String AUTHENTICATION_FAILED = "SEC_5001";
  public static final String AUTHORIZATION_FAILED = "SEC_5002";
  public static final String INVALID_TOKEN = "SEC_5003";
  public static final String RATE_LIMITED = "SEC_5004";

  private ErrorCodes() {
    // Private constructor to prevent instantiation
  }
}
