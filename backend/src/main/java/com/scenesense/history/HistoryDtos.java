package com.scenesense.history;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Request and response bodies for history (API-SPECIFICATION.md, History). */
public final class HistoryDtos {

  private HistoryDtos() {}

  /** One analysis in the history list; no facts beyond what the list shows, no image. */
  public record HistoryItem(
      String id,
      Instant createdAt,
      String sceneCategory,
      String primarySubject,
      boolean hasThumbnail,
      String noteExcerpt,
      long savedCount,
      long favouriteCount) {}

  /**
   * @param nextCursor pass as {@code cursor} for the next page; null on the last page
   * @param total analyses matching the filter
   */
  public record HistoryPage(List<HistoryItem> items, String nextCursor, long total) {}

  /** A blank or missing note clears it; the length is checked by the service. */
  public record NoteRequest(String note) {}

  public record FavouriteRequest(
      @NotNull(message = "Say whether it's a favourite.") Boolean favourite) {}

  public record FeedbackRequest(
      @NotEmpty(message = "Choose at least one outcome.") Set<FeedbackOutcome> outcomes,
      String comment) {

    /** "It worked" contradicts every problem outcome. */
    @JsonIgnore
    @AssertTrue(message = "\"It worked\" can't be combined with a problem.")
    public boolean isConsistent() {
      return outcomes == null || !outcomes.contains(FeedbackOutcome.WORKED) || outcomes.size() == 1;
    }
  }

  public record FeedbackDto(List<String> outcomes, String comment, Instant updatedAt) {}

  /**
   * A saved recommendation with its snapshot.
   *
   * @param recommendation the recommendation exactly as stored when it was saved
   */
  public record SavedRecommendationResponse(
      String id,
      String sceneAnalysisId,
      Instant createdAt,
      Instant updatedAt,
      boolean favourite,
      String intent,
      String equipmentLabel,
      String engineVersion,
      String currentEngineVersion,
      Map<String, Object> request,
      Map<String, Object> recommendation,
      FeedbackDto feedback) {

    static SavedRecommendationResponse from(SavedRecommendation s) {
      SavedRecommendation.Feedback f = s.feedback();
      return new SavedRecommendationResponse(
          s.id(),
          s.sceneAnalysisId(),
          s.createdAt(),
          s.updatedAt(),
          s.favourite(),
          s.intent(),
          s.equipmentLabel(),
          s.engineVersion(),
          com.scenesense.photography.engine.PhotographyEngine.VERSION,
          s.request(),
          s.response(),
          f == null
              ? null
              : new FeedbackDto(
                  f.outcomes().stream().sorted().map(Enum::name).toList(),
                  f.comment(),
                  f.updatedAt()));
    }
  }
}
