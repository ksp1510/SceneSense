package com.scenesense.analysis;

import java.net.URI;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/scene-analyses")
public class SceneAnalysisController {

  private final SceneAnalysisService service;

  public SceneAnalysisController(SceneAnalysisService service) {
    this.service = service;
  }

  /**
   * Analyses one captured frame. Synchronous: the response arrives when the model has answered,
   * typically within seconds, bounded by the configured OpenAI read timeout.
   */
  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<SceneAnalysisResponse> create(
      @AuthenticationPrincipal Jwt jwt,
      @RequestPart(name = "image", required = false) MultipartFile image,
      @RequestParam(name = "additionalContext", required = false) String additionalContext) {
    SceneAnalysis analysis = service.create(jwt.getSubject(), image, additionalContext);
    return ResponseEntity.created(URI.create("/api/v1/scene-analyses/" + analysis.id()))
        .body(SceneAnalysisResponse.from(analysis));
  }

  @GetMapping("/{id}")
  public SceneAnalysisResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
    return SceneAnalysisResponse.from(service.get(jwt.getSubject(), id));
  }
}
