package com.scenesense.history;

import com.scenesense.analysis.SceneAnalysis;
import com.scenesense.analysis.SceneAnalysisResponse;
import com.scenesense.history.HistoryDtos.HistoryPage;
import com.scenesense.history.HistoryDtos.NoteRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The user's analyses as history (PHASE-7-PLAN §4). Creating one stays in the analysis API. */
@RestController
@RequestMapping("/api/v1/scene-analyses")
public class HistoryController {

  private final HistoryService history;

  public HistoryController(HistoryService history) {
    this.history = history;
  }

  @GetMapping
  public HistoryPage list(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam(required = false) String cursor,
      @RequestParam(required = false) Integer limit,
      @RequestParam(defaultValue = "false") boolean favourites) {
    return history.list(jwt.getSubject(), cursor, limit, favourites);
  }

  @GetMapping("/{id}")
  public SceneAnalysisResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
    return history.detail(jwt.getSubject(), id);
  }

  @PutMapping("/{id}/note")
  public SceneAnalysisResponse note(
      @AuthenticationPrincipal Jwt jwt, @PathVariable String id, @RequestBody NoteRequest body) {
    return history.setNote(jwt.getSubject(), id, body.note());
  }

  /** Owner only, so never cached by shared caches. */
  @GetMapping("/{id}/thumbnail")
  public ResponseEntity<byte[]> thumbnail(
      @AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
    SceneAnalysis.Thumbnail t = history.thumbnail(jwt.getSubject(), id);
    return ResponseEntity.ok()
        .contentType(MediaType.IMAGE_JPEG)
        .cacheControl(CacheControl.noCache().cachePrivate())
        .body(t.data());
  }

  @DeleteMapping("/{id}/thumbnail")
  public ResponseEntity<Void> deleteThumbnail(
      @AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
    history.deleteThumbnail(jwt.getSubject(), id);
    return ResponseEntity.noContent().build();
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
    history.deleteAnalysis(jwt.getSubject(), id);
    return ResponseEntity.noContent().build();
  }

  @DeleteMapping
  public ResponseEntity<Void> deleteAll(
      @AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String confirm) {
    history.deleteAll(jwt.getSubject(), confirm);
    return ResponseEntity.noContent().build();
  }
}
