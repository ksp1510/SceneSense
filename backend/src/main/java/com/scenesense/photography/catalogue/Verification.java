package com.scenesense.photography.catalogue;

import java.time.LocalDate;

/**
 * Whether a person has checked an entry against its sources (PHASE-4-PLAN D1, D4).
 *
 * @param verifiedBy who checked every field against its cited source; required when verified
 * @param retired no longer offered, but still resolves for saved equipment
 */
public record Verification(
    Status status, String verifiedBy, LocalDate verifiedOn, boolean retired, String notes) {

  public enum Status {
    /** Drafted from a fetched manufacturer source; nobody has checked it yet. */
    UNVERIFIED,
    /** Every field checked against its cited source. */
    VERIFIED
  }

  public Verification {
    Check.require(status != null, "verification status is required");
    if (status == Status.VERIFIED) {
      Check.require(
          Check.present(verifiedBy) && verifiedOn != null,
          "a verified entry needs verifiedBy and verifiedOn");
    } else {
      Check.require(
          verifiedBy == null && verifiedOn == null,
          "an unverified entry can't have verifiedBy or verifiedOn");
    }
  }

  public boolean verified() {
    return status == Status.VERIFIED;
  }

  /** Offered to users: verified, or unverified where those are switched on; never retired. */
  public boolean offered(boolean showUnverified) {
    return !retired && visible(showUnverified);
  }

  /** Can be looked up by id: offered or retired, but unverified only where switched on. */
  public boolean visible(boolean showUnverified) {
    return verified() || showUnverified;
  }
}
