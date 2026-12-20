package com.scenesense.knowledge;

import com.scenesense.knowledge.KnowledgeDtos.GuideDto;
import com.scenesense.knowledge.KnowledgeDtos.SearchResult;
import com.scenesense.knowledge.KnowledgeDtos.SourceDto;
import com.scenesense.knowledge.KnowledgeDtos.TopicDto;
import com.scenesense.photography.intent.CreativeIntent;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The Learning Centre API (PHASE-6-PLAN §4). Signed in, like the rest of the API. */
@RestController
@RequestMapping("/api/v1/knowledge")
public class KnowledgeController {

  private final KnowledgeService service;

  public KnowledgeController(KnowledgeService service) {
    this.service = service;
  }

  @GetMapping("/topics")
  public List<TopicDto> topics() {
    return service.topics();
  }

  @GetMapping("/guides/{slug}")
  public GuideDto guide(@PathVariable String slug) {
    return service.guide(slug);
  }

  @GetMapping("/search")
  public SearchResult search(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String topic) {
    return service.search(jwt.getSubject(), q, topic);
  }

  @GetMapping("/related")
  public KnowledgeDtos.RelatedResult related(
      @AuthenticationPrincipal Jwt jwt,
      @RequestParam String sceneAnalysisId,
      @RequestParam(required = false) CreativeIntent intent) {
    return service.related(jwt.getSubject(), sceneAnalysisId, intent);
  }

  /** A POST, so the question stays out of URLs and access logs. */
  @PostMapping("/ask")
  public KnowledgeDtos.AnswerResult ask(
      @AuthenticationPrincipal Jwt jwt, @RequestBody KnowledgeDtos.AskRequest request) {
    return service.ask(jwt.getSubject(), request.question());
  }

  @GetMapping("/sources/{id}")
  public SourceDto source(@PathVariable String id) {
    return service.source(id);
  }
}
