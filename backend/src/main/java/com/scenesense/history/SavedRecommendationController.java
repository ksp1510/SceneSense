package com.scenesense.history;

import com.scenesense.history.HistoryDtos.FavouriteRequest;
import com.scenesense.history.HistoryDtos.FeedbackRequest;
import com.scenesense.history.HistoryDtos.SavedRecommendationResponse;
import com.scenesense.recommendation.CreateRecommendationRequest;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Recommendations the user chose to keep (PHASE-7-PLAN H2, H3, H8). */
@RestController
@RequestMapping("/api/v1/saved-recommendations")
public class SavedRecommendationController {

  private final HistoryService history;

  public SavedRecommendationController(HistoryService history) {
    this.history = history;
  }

  /** Takes the same body as {@code POST /recommendations}; the server runs the engine itself. */
  @PostMapping
  public ResponseEntity<SavedRecommendationResponse> save(
      @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateRecommendationRequest body) {
    SavedRecommendation saved = history.save(jwt.getSubject(), body);
    return ResponseEntity.created(URI.create("/api/v1/saved-recommendations/" + saved.id()))
        .body(SavedRecommendationResponse.from(saved));
  }

  @GetMapping("/{id}")
  public SavedRecommendationResponse get(
      @AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
    return SavedRecommendationResponse.from(history.get(jwt.getSubject(), id));
  }

  @PutMapping("/{id}/favourite")
  public SavedRecommendationResponse favourite(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable String id,
      @Valid @RequestBody FavouriteRequest body) {
    return SavedRecommendationResponse.from(
        history.setFavourite(jwt.getSubject(), id, body.favourite()));
  }

  @PutMapping("/{id}/feedback")
  public SavedRecommendationResponse feedback(
      @AuthenticationPrincipal Jwt jwt,
      @PathVariable String id,
      @Valid @RequestBody FeedbackRequest body) {
    return SavedRecommendationResponse.from(history.setFeedback(jwt.getSubject(), id, body));
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
    history.deleteSaved(jwt.getSubject(), id);
    return ResponseEntity.noContent().build();
  }
}
