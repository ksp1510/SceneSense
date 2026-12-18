package com.scenesense.photography.catalogue;

import java.time.LocalDate;

/**
 * A manufacturer document a catalogue value was taken from (PHASE-4-PLAN D5). Values and the URL
 * are stored, never the document's text.
 *
 * @param documentVersion the manual's edition or the firmware it describes, when stated
 * @param region the regional site the page came from, when specifications differ by region
 * @param retrievedOn when the page was fetched
 */
public record SourceRef(
    String url, String title, String documentVersion, String region, LocalDate retrievedOn) {

  public SourceRef {
    Check.require(
        url != null && url.startsWith("https://") && url.length() > "https://".length(),
        "a source needs an https URL");
    Check.require(Check.present(title), "a source needs a title");
    Check.require(retrievedOn != null, "a source needs the date it was retrieved");
  }
}
