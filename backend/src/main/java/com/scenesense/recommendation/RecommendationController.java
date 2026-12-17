package com.scenesense.recommendation;

import com.scenesense.photography.equipment.GenericEquipment;
import com.scenesense.photography.intent.IntentCatalog;
import com.scenesense.recommendation.CatalogResponses.GenericProfileDto;
import com.scenesense.recommendation.CatalogResponses.IntentDto;
import jakarta.validation.Valid;
import java.util.Comparator;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Camera settings recommendations, and the catalogue data the web app's pickers need. */
@RestController
@RequestMapping("/api/v1")
public class RecommendationController {

  private final RecommendationService service;
  private final List<IntentDto> intents;
  private final List<GenericProfileDto> genericProfiles;

  public RecommendationController(
      RecommendationService service, IntentCatalog intentCatalog, GenericEquipment generic) {
    this.service = service;
    this.intents =
        intentCatalog.all().stream()
            .map(IntentDto::from)
            .sorted(
                Comparator.comparing((IntentDto i) -> !i.isDefault()).thenComparing(IntentDto::id))
            .toList();
    this.genericProfiles = generic.profiles().stream().map(GenericProfileDto::from).toList();
  }

  /** Settings for the user's camera, calculated from one of their scene analyses. */
  @PostMapping("/recommendations")
  public RecommendationResponse create(
      @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateRecommendationRequest request) {
    return service.recommend(jwt.getSubject(), request);
  }

  /** The configured creative intents, default first. */
  @GetMapping("/intents")
  public List<IntentDto> intents() {
    return intents;
  }

  @GetMapping("/equipment/generic-profiles")
  public List<GenericProfileDto> genericProfiles() {
    return genericProfiles;
  }
}
